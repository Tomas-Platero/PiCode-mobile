package dev.picode.mobile.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.picode.mobile.RECENT_EVENTS
import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.data.CredentialStore
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.data.PreferencesStore
import dev.picode.mobile.net.BridgeClient
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.sessionsToWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/** The widgets' refresh button, and the alarm that retires a state nobody has confirmed. */
class WidgetReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val app = context.applicationContext
    when (intent.action) {
      ACTION_TICK -> Widgets.tick(app)
      ACTION_REFRESH -> refresh(app)
    }
  }

  private fun refresh(app: Context) {
    if (Widgets.live) return Widgets.tick(app) // the open app already hears everything
    if (Widgets.phase == Widgets.Phase.Updating) return
    val bridge = CredentialStore(app).load() ?: return Widgets.redraw(app)
    val preferences = PreferencesStore(app)
    Widgets.updating(app)
    val pending = goAsync()
    CoroutineScope(Dispatchers.Main).launch {
      try {
        val state = askPc(bridge, UiState(bridge = bridge, pins = preferences.pins))
        // The app may have been opened meanwhile, and it knows more.
        if (Widgets.live) Widgets.tick(app)
        else Widgets.updated(app, state?.copy(appLock = preferences.appLock)?.widgetSnapshot(preferences.lastSession, Widgets.snapshot(app), System.currentTimeMillis()))
      } finally {
        pending.finish()
      }
    }
  }

  companion object {
    const val ACTION_TICK = "dev.picode.mobile.WIDGET_TICK"
    const val ACTION_REFRESH = "dev.picode.mobile.WIDGET_REFRESH"
  }
}

/** Connects, reads the list of chats and leaves. Null when the PC does not answer in time. */
private suspend fun askPc(bridge: PairedBridge, start: UiState): UiState? {
  val target = bridge.target() ?: return null
  val client = BridgeClient()
  var state = start
  var sessions = false
  var history = false
  try {
    val answered = withTimeoutOrNull(ANSWER_MS) {
      coroutineScope {
        val lists = async {
          client.messages.onSubscription { client.connect(target) }.first { message ->
            state = state.applyServer(message)
            when (message) {
              is ServerMessage.Hello -> client.send(ClientMessages.auth(bridge.deviceId, bridge.token))
              is ServerMessage.Authed -> {
                client.send(ClientMessages.listSessions())
                client.send(ClientMessages.listHistory())
              }
              is ServerMessage.Sessions -> sessions = true
              is ServerMessage.History -> history = true
              else -> Unit
            }
            sessions && history
          }
          true
        }
        val failed = async {
          client.state.first { it is LinkState.Failed }
          false
        }
        select { lists.onAwait { it }; failed.onAwait { it } }.also { coroutineContext.cancelChildren() }
      }
    }
    if (answered != true) return null
    // The list does not say who is waiting for an answer: that is in the last events of the working chats.
    val working = state.sessionsToWatch()
    if (working.isNotEmpty()) {
      withTimeoutOrNull(QUESTIONS_MS) {
        client.messages.onSubscription {
          for (session in state.sessions) if (session.sessionId in working) {
            client.send(ClientMessages.attach(session.sessionId, since = (session.lastSeq - RECENT_EVENTS).coerceAtLeast(0)))
          }
        }.collect { state = state.applyServer(it) }
      }
    }
    return state
  } finally {
    client.close()
  }
}

/** Android gives a broadcast ten seconds in the worst case. */
private const val ANSWER_MS = 7_500L
private const val QUESTIONS_MS = 1_200L
