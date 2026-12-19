package dev.picode.mobile.notifications

import dev.picode.mobile.UiState
import dev.picode.mobile.protocol.SessionInfo

/** Something worth waking the phone for while the person is not looking at the app. */
sealed interface SessionAlert {
  data class SessionFinished(val sessionId: String, val sessionName: String) : SessionAlert
  data class ApprovalNeeded(val sessionId: String?, val approvalId: String, val title: String) : SessionAlert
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
  val beforeApproval = previous.chat.approval?.id
  val approval = next.chat.approval
  if (approval != null && approval.id != beforeApproval) {
    alerts += SessionAlert.ApprovalNeeded(next.currentSession, approval.id, approval.title)
  }
  return alerts
}

/** A presentable name for a session: its title, or the folder it works in. */
fun sessionLabel(session: SessionInfo): String {
  val name = session.name?.trim().orEmpty()
  if (name.isNotEmpty()) return name
  val cwd = session.cwd.trimEnd('\\', '/')
  return cwd.substringAfterLast('\\').substringAfterLast('/').ifEmpty { cwd.ifEmpty { "Session" } }
}
