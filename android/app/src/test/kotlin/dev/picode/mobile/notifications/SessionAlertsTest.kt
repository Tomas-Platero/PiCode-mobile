package dev.picode.mobile.notifications

import dev.picode.mobile.UiState
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.protocol.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionAlertsTest {
  private fun session(id: String, running: Boolean, exited: Boolean = false, name: String? = null, cwd: String = "D:\\demo-app") =
    SessionInfo(
      sessionId = id,
      cwd = cwd,
      name = name,
      createdAt = 1,
      lastSeq = 1,
      exited = exited,
      running = running,
      lastActivity = 1,
    )

  private fun approval(id: String) = Approval(id, "confirm", "Run the command?", null, emptyList(), null)

  @Test
  fun nothingIsSentWhenNotificationsAreOffOrTheAppIsVisible() {
    val before = UiState(sessions = listOf(session("a", running = true)))
    val after = before.copy(sessions = listOf(session("a", running = false)))
    assertTrue(pendingSessionAlerts(before, after, enabled = false, inForeground = false).isEmpty())
    assertTrue(pendingSessionAlerts(before, after, enabled = true, inForeground = true).isEmpty())
  }

  @Test
  fun aSessionThatStopsWorkingInTheBackgroundNotifiesWithItsNameOrFolder() {
    val before = UiState(sessions = listOf(session("a", running = true, name = "Fix the build"), session("b", running = true)))
    val after = before.copy(
      sessions = listOf(session("a", running = false, name = "Fix the build"), session("b", running = false)),
    )
    val alerts = pendingSessionAlerts(before, after, enabled = true, inForeground = false)
    assertEquals(
      listOf(
        SessionAlert.SessionFinished("a", "Fix the build"),
        SessionAlert.SessionFinished("b", "demo-app"),
      ),
      alerts,
    )
  }

  @Test
  fun exitedClosedOrStillRunningSessionsDoNotNotify() {
    val before = UiState(sessions = listOf(session("a", running = true), session("b", running = true)))
    val after = before.copy(sessions = listOf(session("a", running = false, exited = true), session("b", running = true)))
    assertTrue(pendingSessionAlerts(before, after, enabled = true, inForeground = false).isEmpty())
  }

  @Test
  fun aNewApprovalInTheBackgroundNotifiesOnlyOnce() {
    val before = UiState(currentSession = "a", chat = ChatState())
    val asked = before.copy(chat = ChatState(approval = approval("req-1")))
    assertEquals(
      listOf(SessionAlert.ApprovalNeeded("a", "req-1", "Run the command?")),
      pendingSessionAlerts(before, asked, enabled = true, inForeground = false),
    )
    val repeated = asked.copy(chat = asked.chat.copy(approval = approval("req-1")))
    assertTrue(pendingSessionAlerts(asked, repeated, enabled = true, inForeground = false).isEmpty())
  }
}
