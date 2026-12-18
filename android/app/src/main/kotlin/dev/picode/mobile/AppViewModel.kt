package dev.picode.mobile

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.approvalResolved
import dev.picode.mobile.data.CredentialStore
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.net.BridgeClient
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.PairingPayload
import dev.picode.mobile.protocol.PairingUri
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

data class UiState(
  val bridge: PairedBridge? = null,
  val showPair: Boolean = false,
  /** True while a pairing attempt is in flight. */
  val pairing: Boolean = false,
  val link: LinkState = LinkState.Disconnected,
  val authed: Boolean = false,
  val sessions: List<SessionInfo> = emptyList(),
  val currentSession: String? = null,
  val chat: ChatState = ChatState(),
  /** A message for the user; cleared by [AppViewModel.dismissError]. */
  val error: String? = null,
)

/** Owns the bridge connection and everything the screens show. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val store = CredentialStore(app)
  private val client = BridgeClient()
  private val _ui = MutableStateFlow(UiState())
  val ui: StateFlow<UiState> = _ui.asStateFlow()

  /** Set only while pairing; null when we reconnect with a stored token. */
  private var pendingPair: PairingPayload? = null
  private var reconnect: Job? = null
  private var attempt = 0

  init {
    viewModelScope.launch { client.messages.collect(::onMessage) }
    viewModelScope.launch { client.state.collect(::onLink) }
    store.load()?.let { saved ->
      _ui.update { it.copy(bridge = saved) }
      connect(saved.host, saved.port, saved.fingerprint)
    }
  }

  // ---- pairing ----

  fun showPair(show: Boolean) = _ui.update { it.copy(showPair = show, error = null) }

  fun pair(rawUri: String) {
    val payload = PairingUri.parse(rawUri)
    if (payload == null) {
      _ui.update { it.copy(error = "That is not a PiCode pairing link.") }
      return
    }
    pendingPair = payload
    _ui.update { it.copy(pairing = true, error = null) }
    connect(payload.host, payload.port, payload.fingerprint)
  }

  fun unpair() {
    reconnect?.cancel()
    client.close()
    store.clear()
    pendingPair = null
    _ui.value = UiState()
  }

  // ---- sessions and chat ----

  fun newSession() { client.send(ClientMessages.createSession()) }

  fun openSession(id: String) {
    _ui.update { it.copy(currentSession = id, chat = ChatState()) }
    client.send(ClientMessages.attach(id, since = 0))
  }

  fun closeChat() {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.detach(id))
    _ui.update { it.copy(currentSession = null, chat = ChatState()) }
    client.send(ClientMessages.listSessions())
  }

  fun sendPrompt(text: String) {
    val id = _ui.value.currentSession ?: return
    if (text.isBlank()) return
    if (!client.send(ClientMessages.prompt(id, text.trim()))) _ui.update { it.copy(error = "Not connected.") }
  }

  fun abort() {
    _ui.value.currentSession?.let { client.send(ClientMessages.abort(it)) }
  }

  fun answerApproval(requestId: String, confirmed: Boolean? = null, value: String? = null, cancelled: Boolean? = null) {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.uiResponse(id, requestId, confirmed, value?.let(::JsonPrimitive), cancelled))
    _ui.update { it.copy(chat = it.chat.approvalResolved(requestId)) }
  }

  fun dismissError() = _ui.update { it.copy(error = null) }

  // ---- connection ----

  private fun connect(host: String, port: Int, fingerprint: String) {
    reconnect?.cancel()
    client.connect(host, port, fingerprint)
  }

  private fun onLink(link: LinkState) {
    _ui.update { it.copy(link = link, authed = if (link is LinkState.Connected) it.authed else false) }
    when (link) {
      is LinkState.Connected -> attempt = 0
      is LinkState.Failed -> {
        pendingPair = null
        _ui.update { it.copy(pairing = false) }
        if (link.authRejected) {
          store.clear()
          _ui.update { it.copy(bridge = null, error = link.reason) }
        } else {
          _ui.update { it.copy(error = if (it.bridge == null) "Could not reach the PC: ${link.reason}" else null) }
          scheduleReconnect()
        }
      }
      else -> Unit
    }
  }

  private fun scheduleReconnect() {
    val saved = _ui.value.bridge ?: return
    reconnect?.cancel()
    attempt++
    reconnect = viewModelScope.launch {
      delay((attempt * 2000L).coerceAtMost(15_000L))
      client.connect(saved.host, saved.port, saved.fingerprint)
    }
  }

  private fun onMessage(message: ServerMessage) {
    when (message) {
      is ServerMessage.Hello -> {
        val pending = pendingPair
        val saved = _ui.value.bridge
        if (pending != null) client.send(ClientMessages.pair(pending.code, Build.MODEL ?: "Android"))
        else if (saved != null) client.send(ClientMessages.auth(saved.deviceId, saved.token))
      }
      is ServerMessage.Paired -> {
        val pending = pendingPair ?: return
        val bridge = PairedBridge(pending.host, pending.port, pending.fingerprint, message.deviceId, message.token)
        store.save(bridge)
        pendingPair = null
        _ui.update { it.copy(bridge = bridge, pairing = false, showPair = false, authed = true, error = null) }
        client.send(ClientMessages.listSessions())
      }
      is ServerMessage.Authed -> {
        _ui.update { it.copy(authed = true) }
        client.send(ClientMessages.listSessions())
        // After a dropped link, resume the open chat from the last event we applied.
        _ui.value.currentSession?.let { client.send(ClientMessages.attach(it, since = _ui.value.chat.lastSeq)) }
      }
      is ServerMessage.Sessions -> _ui.update { it.copy(sessions = message.sessions) }
      is ServerMessage.SessionCreated ->
        _ui.update { it.copy(sessions = it.sessions + message.session, currentSession = message.session.sessionId, chat = ChatState()) }
      is ServerMessage.Event ->
        _ui.update {
          if (message.sessionId == it.currentSession) it.copy(chat = it.chat.apply(message.seq, message.event)) else it
        }
      is ServerMessage.SessionClosed ->
        _ui.update {
          it.copy(
            sessions = it.sessions.filterNot { s -> s.sessionId == message.sessionId },
            currentSession = it.currentSession?.takeIf { id -> id != message.sessionId },
          )
        }
      is ServerMessage.Error -> _ui.update { it.copy(error = message.message, pairing = false) }
      is ServerMessage.Attached, is ServerMessage.Response, is ServerMessage.Unknown -> Unit
    }
  }

  override fun onCleared() {
    client.close()
  }
}
