package dev.picode.mobile.net

import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.parseServerMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

sealed interface LinkState {
  data object Disconnected : LinkState
  data object Connecting : LinkState
  data object Connected : LinkState
  /** [authRejected]: the bridge refused our credentials, so retrying cannot help. */
  data class Failed(val reason: String, val authRejected: Boolean = false) : LinkState
}

/** Where to connect: straight to the PC (pinned certificate) or through the relay (end-to-end encrypted). */
sealed interface Target {
  data class Direct(val host: String, val port: Int, val fingerprint: String) : Target
  /** [key] is the 32-byte end-to-end key from the pairing QR; the relay never sees it. */
  class Relay(val host: String, val room: String, val key: ByteArray) : Target {
    override fun toString() = "Relay(host=$host, room=$room, key=<redacted>)"
  }
}

/**
 * One WSS connection to the bridge, either pinned to a certificate fingerprint or through the relay with
 * every frame encrypted end to end ([RelayLink]). It only moves frames: the pairing/auth conversation is the
 * caller's, driven by [messages].
 */
class BridgeClient {
  private val _state = MutableStateFlow<LinkState>(LinkState.Disconnected)
  val state: StateFlow<LinkState> = _state.asStateFlow()

  private val _messages = MutableSharedFlow<ServerMessage>(extraBufferCapacity = 512)
  val messages: SharedFlow<ServerMessage> = _messages.asSharedFlow()

  private var socket: WebSocket? = null
  private var relayLink: RelayLink? = null

  fun connect(target: Target) {
    close()
    _state.value = LinkState.Connecting
    val relay = (target as? Target.Relay)?.let { RelayLink(it.key, it.room) }
    relayLink = relay
    val client = when (target) {
      is Target.Direct -> pinnedClient(target.fingerprint)
      // The relay presents an ordinary public certificate; the pings keep an idle chat from being dropped.
      is Target.Relay -> OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).build()
    }
    val url = when (target) {
      is Target.Direct -> "wss://${hostForUrl(target.host)}:${target.port}"
      is Target.Relay -> "wss://${target.host}/v1/phone/${target.room}"
    }
    val request = Request.Builder().url(url).build()
    val self = object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        if (socket !== webSocket) return
        if (relay == null) _state.value = LinkState.Connected else webSocket.send(relay.hello()) // Connected once the PC answers
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        if (socket !== webSocket) return
        if (relay == null) {
          parseServerMessage(text)?.let { _messages.tryEmit(it) }
          return
        }
        when (val incoming = relay.receive(text)) {
          RelayLink.Incoming.Ready -> _state.value = LinkState.Connected
          is RelayLink.Incoming.Plain -> parseServerMessage(incoming.text)?.let { _messages.tryEmit(it) }
          RelayLink.Incoming.Pending -> Unit
          is RelayLink.Incoming.Failed -> {
            socket = null
            webSocket.close(1008, null)
            _state.value = LinkState.Failed("The secure channel to your PC broke (${incoming.reason}). Reconnecting.")
          }
        }
      }

      override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
        webSocket.close(1000, null)
      }

      override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
        if (socket !== webSocket) return
        _state.value = if (code == 1000) LinkState.Disconnected else LinkState.Failed(closeReason(code, reason), authRejected = code == 4401 || code == 4403)
      }

      override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
        if (socket !== webSocket) return
        _state.value = LinkState.Failed(
          when (response?.code) {
            503 -> "Your PC is not reachable. Open PiCode on it and check Remote Mobile is on."
            429 -> "Too many phones are connected to this PC."
            else -> t.message ?: t::class.java.simpleName
          },
        )
      }
    }
    socket = client.newWebSocket(request, self)
  }

  /** Returns false when there is no open connection (the frame was not sent). */
  fun send(frame: String): Boolean {
    val open = socket ?: return false
    val link = relayLink ?: return open.send(frame)
    val sealed = try { link.seal(frame) } catch (_: IllegalArgumentException) { null } // too big for the relay: not sent
    return sealed != null && sealed.all(open::send)
  }

  fun close() {
    socket?.close(1000, null)
    socket = null
    relayLink = null
    if (_state.value is LinkState.Connected || _state.value is LinkState.Connecting) _state.value = LinkState.Disconnected
  }

  private fun hostForUrl(host: String) = if (host.contains(':') && !host.startsWith("[")) "[$host]" else host

  private fun closeReason(code: Int, reason: String) =
    when (code) {
      4401 -> "Not authorised. Pair this phone again."
      4403 -> "This device was revoked on the PC."
      else -> reason.ifBlank { "Connection closed ($code)" }
    }
}
