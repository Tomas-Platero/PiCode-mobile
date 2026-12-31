package dev.picode.mobile.notifications

import dev.picode.mobile.questions
import dev.picode.mobile.UiState
import dev.picode.mobile.protocol.SessionInfo

/** Something worth waking the phone for while the person is not looking at the app. */
sealed interface SessionAlert {
  data class SessionFinished(val sessionId: String, val sessionName: String) : SessionAlert
  data class ApprovalNeeded(val sessionId: String?, val approvalId: String, val title: String, val sessionName: String = "") : SessionAlert
}

/**
 * Pure rule: given the state before and after a bridge message, says which system notifications
 * are due. Only while the app is in the background and notifications are on.
 */
fun pendingSessionAlerts(previous: UiState, next: UiState, enabled: Boolean, inForeground: Boolean): List<SessionAlert> {
  if (!enabled || inForeground) return emptyList()
  val alerts = mutableListOf<SessionAlert>()
  val before = previous.sessions.associateBy { it.sessionId }
  for (session in next.sessions) {
    val old = before[session.sessionId] ?: continue
    if (old.running && !old.exited && !session.running && !session.exited) {
      alerts += SessionAlert.SessionFinished(session.sessionId, sessionLabel(session))
    }
  }
  val asked = previous.questions()
  for ((id, approval) in next.questions()) {
    if (asked[id]?.id == approval.id) continue
    val session = next.sessions.firstOrNull { it.sessionId == id }
    alerts += SessionAlert.ApprovalNeeded(id, approval.id, approval.title, session?.let(::sessionLabel).orEmpty())
  }
  return alerts
}

/** Chats whose question is no longer open, so its notification has nothing left to ask. */
fun answeredElsewhere(previous: UiState, next: UiState): List<String> {
  val open = next.questions()
  return previous.questions().filter { (id, approval) -> open[id]?.id != approval.id }.keys.toList()
}

/** How many working chats deserve holding the connection open while the app is out of sight; 0 lets it go. */
fun UiState.sessionsToHold(alerts: Boolean, inForeground: Boolean): Int =
  if (!alerts || inForeground || bridgeStopped) 0 else sessions.count { it.running && !it.exited }

/** A presentable name for a session: its title, or the folder it works in. */
fun sessionLabel(session: SessionInfo): String {
  val name = session.name?.trim().orEmpty()
  if (name.isNotEmpty()) return name
  val cwd = session.cwd.trimEnd('\\', '/')
  return cwd.substringAfterLast('\\').substringAfterLast('/').ifEmpty { cwd.ifEmpty { "Session" } }
}
