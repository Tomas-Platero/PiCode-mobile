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

/** Where to connect: straight to the PC (pinned certificate) or through an OpenTunnel hostname (system TLS). */
sealed interface Target {
  data class Direct(val host: String, val port: Int, val fingerprint: String) : Target
  /** An OpenTunnel public hostname: WSS on 443, normal system TLS, no pinning and no app-layer encryption. */
  data class Tunnel(val host: String) : Target
}

/**
 * One WSS connection to the bridge, either pinned to a certificate fingerprint (direct LAN link) or
 * through an OpenTunnel hostname with ordinary public-certificate TLS. It only moves frames: the
 * pairing/auth conversation is the caller's, driven by [messages].
 */
class BridgeClient {
  private val _state = MutableStateFlow<LinkState>(LinkState.Disconnected)
  val state: StateFlow<LinkState> = _state.asStateFlow()

  private val _messages = MutableSharedFlow<ServerMessage>(extraBufferCapacity = 512)
  val messages: SharedFlow<ServerMessage> = _messages.asSharedFlow()

  private var socket: WebSocket? = null

  fun connect(target: Target) {
    close()
    _state.value = LinkState.Connecting
    val client = when (target) {
      is Target.Direct -> pinnedClient(target.fingerprint)
      // The tunnel terminates TLS locally with a public certificate; pings keep an idle chat from being dropped.
      is Target.Tunnel -> OkHttpClient.Builder().pingInterval(25, TimeUnit.SECONDS).build()
    }
    val url = when (target) {
      is Target.Direct -> "wss://${hostForUrl(target.host)}:${target.port}"
      is Target.Tunnel -> "wss://${target.host}/"
    }
    val request = Request.Builder().url(url).build()
    val self = object : WebSocketListener() {
      override fun onOpen(webSocket: WebSocket, response: Response) {
        if (socket !== webSocket) return
        _state.value = LinkState.Connected
      }

      override fun onMessage(webSocket: WebSocket, text: String) {
        if (socket !== webSocket) return
        parseServerMessage(text)?.let { _messages.tryEmit(it) }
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
  fun send(frame: String): Boolean = socket?.send(frame) ?: false

  fun close() {
    socket?.close(1000, null)
    socket = null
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
