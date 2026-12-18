package dev.picode.mobile.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class PiMoodTest {
  private val idle = ChatState()
  private fun assistant(text: String = "", thinking: String = "", streaming: Boolean = true) = AssistantMessage("m1", text, thinking, streaming)
  private fun tool(status: ToolStatus) = ToolCall("t1", "c1", "read", "a.txt", status, null, null)

  @Test
  fun quietAndConnectedIsIdle() = assertEquals(PiMood.Idle, moodFor(idle, connected = true))

  @Test
  fun lostLinkMakesPiSleepButAnEndedSessionWinsOverIt() {
    assertEquals(PiMood.Sleeping, moodFor(idle, connected = false))
    assertEquals(PiMood.Ended, moodFor(idle.copy(ended = true), connected = false))
  }

  @Test
  fun aPendingQuestionNeedsTheUserEvenWhileRunning() {
    val approval = Approval("a", "confirm", "Run it?", null, emptyList(), null)
    assertEquals(PiMood.NeedsYou, moodFor(idle.copy(running = true, approval = approval), connected = true))
  }

  @Test
  fun aRunningToolIsWorkingAndPlainRunningIsThinking() {
    assertEquals(PiMood.Working, moodFor(idle.copy(running = true, items = listOf(tool(ToolStatus.Running))), connected = true))
    assertEquals(PiMood.Thinking, moodFor(idle.copy(running = true, items = listOf(assistant(thinking = "hmm"))), connected = true))
    assertEquals(PiMood.Thinking, moodFor(idle.copy(running = true), connected = true))
  }

  @Test
  fun typingTheAnswerCountsAsWorkingNotThinking() {
    assertEquals(PiMood.Working, moodFor(idle.copy(running = true, items = listOf(assistant(text = "Here is"))), connected = true))
  }

  @Test
  fun aFailedLastToolShowsErrorOnceTheRunIsOver() {
    assertEquals(PiMood.Error, moodFor(idle.copy(items = listOf(tool(ToolStatus.Failed))), connected = true))
    assertEquals(PiMood.Thinking, moodFor(idle.copy(running = true, items = listOf(tool(ToolStatus.Failed))), connected = true))
  }

  @Test
  fun celebrationOnlyAppliesToAQuietHealthyChat() {
    assertEquals(PiMood.Success, moodFor(idle, connected = true, celebrate = true))
    assertEquals(PiMood.Error, moodFor(idle.copy(items = listOf(tool(ToolStatus.Failed))), connected = true, celebrate = true))
    assertEquals(PiMood.Sleeping, moodFor(idle, connected = false, celebrate = true))
  }

  @Test
  fun loadingAStoredConversationLooksLikeThinking() =
    assertEquals(PiMood.Thinking, moodFor(idle.copy(loadingHistory = true), connected = true))

  @Test
  fun everyMoodHasAReadableLabelForAccessibility() {
    PiMood.entries.forEach { assert(it.label.isNotBlank()) }
  }
}
