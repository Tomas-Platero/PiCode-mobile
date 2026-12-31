package dev.picode.mobile.notifications

import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.sessionsToWatch
import dev.picode.mobile.waitingSessions
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundTest {
  private fun session(id: String, running: Boolean = true, exited: Boolean = false, owner: SessionOwner? = null) =
    SessionInfo(id, "/p/$id", null, 1, 0, exited, running, 1, owner)

  private val state = UiState(sessions = listOf(session("open"), session("other")), currentSession = "open", authed = true)

  private fun event(id: String, seq: Long, json: String) = ServerMessage.Event(id, seq, Json.parseToJsonElement(json).jsonObject)

  private val question = """{"type":"extension_ui_request","id":"q1","method":"confirm","title":"Run it?"}"""

  @Test
  fun aQuestionInAnotherChatIsNoticedWithoutTouchingTheOpenOne() {
    val asked = state.applyServer(event("other", 5, question))
    assertEquals(setOf("other"), asked.waitingSessions())
    assertEquals(ChatState(), asked.chat)
    assertEquals(
      listOf(SessionAlert.ApprovalNeeded("other", "q1", "Run it?", "other")),
      pendingSessionAlerts(state, asked, enabled = true, inForeground = false),
    )
    assertTrue(pendingSessionAlerts(asked, asked, enabled = true, inForeground = false).isEmpty())
  }

  @Test
  fun theQuestionStopsWaitingWhenItIsAnsweredOrTheRunEnds() {
    val asked = state.applyServer(event("other", 5, question))
    assertTrue(asked.applyServer(event("other", 6, """{"type":"bridge_approval_resolved","id":"q1"}""")).waitingSessions().isEmpty())
    assertTrue(asked.applyServer(ServerMessage.SessionUpdated(session("other", running = false))).waitingSessions().isEmpty())
    assertTrue(asked.applyServer(ServerMessage.SessionClosed("other")).waitingSessions().isEmpty())
    assertTrue(asked.applyServer(ServerMessage.Sessions(listOf(session("open")))).waitingSessions().isEmpty())
    assertEquals(listOf("other"), answeredElsewhere(asked, state))
  }

  @Test
  fun theOpenChatCountsAsWaitingToo() {
    assertEquals(setOf("open"), state.applyServer(event("open", 1, question)).waitingSessions())
  }

  @Test
  fun onlyRunningChatsOfThePhoneThatAreNotOpenAreFollowed() {
    val sessions = listOf(session("open"), session("a"), session("idle", running = false), session("gone", exited = true), session("pc", owner = SessionOwner.Editor))
    assertEquals(setOf("a"), state.copy(sessions = sessions).sessionsToWatch())
  }

  @Test
  fun theConnectionIsHeldOnlyInTheBackgroundWhileSomethingWorks() {
    assertEquals(2, state.sessionsToHold(alerts = true, inForeground = false))
    assertEquals(0, state.sessionsToHold(alerts = true, inForeground = true))
    assertEquals(0, state.sessionsToHold(alerts = false, inForeground = false))
    assertEquals(0, state.copy(sessions = listOf(session("a", running = false))).sessionsToHold(alerts = true, inForeground = false))
  }
}
