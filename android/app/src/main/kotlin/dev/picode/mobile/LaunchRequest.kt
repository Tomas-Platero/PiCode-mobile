package dev.picode.mobile

import android.appwidget.AppWidgetManager
import dev.picode.mobile.nav.Section
import dev.picode.mobile.protocol.HistoryItem

/** What the person asked for from outside the app: a notification, a shortcut, a widget or the quick settings tile. */
sealed interface LaunchRequest {
  /** It needs nothing from the PC, so it does not wait for the connection. */
  val worksOffline: Boolean get() = this == WidgetLook

  /** [stored] is the conversation the chat writes, to reopen it when the chat itself is gone. */
  data class OpenSession(val id: String, val stored: String? = null) : LaunchRequest

  data object NewSession : LaunchRequest

  /** "Edit widget" on the home screen: the page of Settings with their colours. */
  data object WidgetLook : LaunchRequest

  data class Show(val section: Section) : LaunchRequest

  companion object {
    const val ACTION_OPEN = "dev.picode.mobile.OPEN"
    const val ACTION_NEW = "dev.picode.mobile.NEW_SESSION"
    const val ACTION_SESSIONS = "dev.picode.mobile.SESSIONS"
    const val ACTION_ARTIFACTS = "dev.picode.mobile.ARTIFACTS"
    const val ACTION_PERFORMANCE = "dev.picode.mobile.PERFORMANCE"
    const val ACTION_MEMORY = "dev.picode.mobile.MEMORY"
    const val EXTRA_SESSION = "session"
    const val EXTRA_STORED = "stored"

    fun of(action: String?, sessionId: String?, stored: String? = null): LaunchRequest? = when (action) {
      ACTION_OPEN -> sessionId?.takeIf { it.isNotBlank() }?.let { OpenSession(it, stored?.takeIf(String::isNotBlank)) }
      ACTION_NEW -> NewSession
      AppWidgetManager.ACTION_APPWIDGET_CONFIGURE -> WidgetLook
      ACTION_SESSIONS -> Show(Section.Sessions)
      ACTION_ARTIFACTS -> Show(Section.Artifacts)
      ACTION_PERFORMANCE -> Show(Section.Performance)
      ACTION_MEMORY -> Show(Section.Memory)
      else -> null
    }
  }
}

/** Where a request to open a chat ends. */
sealed interface ChatTarget {
  data class Live(val id: String) : ChatTarget

  data class Stored(val item: HistoryItem) : ChatTarget
}

/** The running chat, else the one that now writes the same conversation, else the stored conversation; null when none is left. */
fun UiState.targetOf(request: LaunchRequest.OpenSession): ChatTarget? {
  val live = sessions.filterNot { it.exited }.map { it.sessionId }
  if (request.id in live) return ChatTarget.Live(request.id)
  request.stored?.let { stored ->
    live.firstOrNull { transcripts[it] == stored }?.let { return ChatTarget.Live(it) }
    history.firstOrNull { it.id == stored }?.let { return ChatTarget.Stored(it) }
  }
  // An ended chat can still be read.
  return if (sessions.any { it.sessionId == request.id }) ChatTarget.Live(request.id) else null
}
