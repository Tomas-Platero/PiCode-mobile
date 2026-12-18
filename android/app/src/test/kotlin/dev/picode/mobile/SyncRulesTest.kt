package dev.picode.mobile

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRulesTest {
  private fun session(id: String, running: Boolean = false, exited: Boolean = false, activity: Long = 0) =
    SessionInfo(id, "/p/$id", null, 1, 0, exited, running, activity)

  private fun inChat(id: String) = UiState(sessions = listOf(session(id)), currentSession = id, authed = true)

  @Test
  fun aSessionUpdateReplacesTheListedSessionOrAddsANewOne() {
    val state = UiState(sessions = listOf(session("a"), session("b")))
    val updated = state.applyServer(ServerMessage.SessionUpdated(session("a", running = true, activity = 5)))
    assertTrue(updated.sessions.first { it.sessionId == "a" }.running)
    assertEquals(2, updated.sessions.size)
    // a session started from another phone appears without a manual refresh
    assertEquals(3, updated.applyServer(ServerMessage.SessionUpdated(session("c"))).sessions.size)
  }

  @Test
  fun aSessionClosedElsewhereRemovesItAndLeavesItsChat() {
    val state = inChat("a").applyServer(ServerMessage.SessionClosed("a"))
    assertTrue(state.sessions.isEmpty())
    assertNull(state.currentSession)
    assertNotNull(state.error)
  }

  @Test
  fun closingAnotherSessionDoesNotTouchTheOpenChat() {
    val state = UiState(sessions = listOf(session("a"), session("b")), currentSession = "a")
      .applyServer(ServerMessage.SessionClosed("b"))
    assertEquals("a", state.currentSession)
    assertNull(state.error)
  }

  @Test
  fun anUnknownSessionErrorMeansTheBridgeRestartedSoTheChatIsLeft() {
    val state = inChat("a").applyServer(ServerMessage.Error(null, "unknown session"))
    assertNull(state.currentSession)
    assertTrue(state.sessions.none { it.sessionId == "a" })
    assertTrue(state.error!!.contains("no longer", ignoreCase = true))
  }

  @Test
  fun otherErrorsJustSurface() {
    val state = inChat("a").applyServer(ServerMessage.Error(null, "folder is not in the allowlist"))
    assertEquals("a", state.currentSession)
    assertEquals("folder is not in the allowlist", state.error)
  }

  @Test
  fun aReplayGapKeepsWhatWeHaveAndSaysSo() {
    val before = inChat("a")
    val after = before.applyServer(ServerMessage.Attached("a", lastSeq = 9000, oldestSeq = 4000, gap = true))
    assertEquals(before.chat.items.size + 1, after.chat.items.size)
  }

  @Test
  fun anAttachWithoutAGapChangesNothing() {
    val before = inChat("a")
    assertEquals(before, before.applyServer(ServerMessage.Attached("a", 10, 1, gap = false)))
  }

  @Test
  fun aDeliberateBridgeShutdownIsRememberedUntilWeReconnect() {
    val stopped = inChat("a").applyServer(ServerMessage.ServerClosing)
    assertTrue(stopped.bridgeStopped)
    assertFalse(stopped.applyServer(ServerMessage.Authed("d")).bridgeStopped)
  }

  @Test
  fun eventsForOtherSessionsAreNotAppliedToTheOpenChat() {
    val state = inChat("a")
    val other = state.applyServer(ServerMessage.Event("b", 1, JsonObject(emptyMap())))
    assertEquals(ChatState(), other.chat)
  }
}
