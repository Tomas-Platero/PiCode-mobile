package dev.picode.mobile.sessions

import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionListTest {
  private fun live(id: String, name: String? = null, exited: Boolean = false) = SessionInfo(id, "/p", name, 1, 0, exited)

  private fun stored(id: String) = HistoryItem(id, "/p", "Title $id", 1)

  @Test
  fun aNewNameShowsWhileThePcStillSendsTheOldOne() {
    val renames = mapOf("a" to Rename(from = "old", to = "new"))
    assertEquals(listOf("new", "other"), listOf(live("a", "old"), live("b", "other")).withRenames(renames).map { it.name })
    assertEquals(renames, renames.stillNeeded(listOf(live("a", "old"))))
    assertEquals(renames, renames.stillNeeded(listOf(live("b"))))
  }

  @Test
  fun thePcHasTheLastWordOnceItsNameChanges() {
    val renames = mapOf("a" to Rename(from = "old", to = "new"))
    assertEquals("later", listOf(live("a", "later")).withRenames(renames).single().name)
    assertTrue(renames.stillNeeded(listOf(live("a", "later"))).isEmpty())
  }

  @Test
  fun aPinFollowsAConversationFromItsRunningChatToItsStoredOne() {
    val transcripts = mapOf("live" to "file")
    val pins = togglePin(emptySet(), "live", emptyMap())
    val kept = pins.withTranscripts(transcripts)
    assertTrue(isPinned("live", kept, transcripts))
    assertTrue(isPinned("file", kept, emptyMap()))
  }

  @Test
  fun unpinningEitherSideUnpinsBoth() {
    val transcripts = mapOf("live" to "file")
    assertTrue(togglePin(setOf("live", "file"), "file", transcripts).isEmpty())
    assertTrue(togglePin(setOf("live", "file", "x"), "live", transcripts) == setOf("x"))
  }

  @Test
  fun pinnedChatsComeFirstAndARunningChatIsNotListedTwice() {
    val sections = sessionSections(
      sessions = listOf(live("a"), live("b"), live("gone", exited = true)),
      history = listOf(stored("fa"), stored("h1"), stored("h2"), stored("fg")),
      pins = setOf("b", "h2"),
      transcripts = mapOf("a" to "fa", "gone" to "fg"),
    )
    assertEquals(listOf("b"), sections.pinnedSessions.map { it.sessionId })
    assertEquals(listOf("h2"), sections.pinnedHistory.map { it.id })
    assertEquals(listOf("a", "gone"), sections.sessions.map { it.sessionId })
    // the ended chat can still be reopened from the stored list
    assertEquals(listOf("h1", "fg"), sections.history.map { it.id })
    assertFalse(sections.pinnedEmpty)
  }
}
