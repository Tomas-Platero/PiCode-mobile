package dev.picode.mobile.demo

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.ToolCall
import dev.picode.mobile.chat.ToolStatus
import dev.picode.mobile.chat.UserMessage
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.approvalResolved
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoScriptTest {
  private val raw = javaClass.classLoader!!.getResourceAsStream("pi-read-tool-run.jsonl")!!.bufferedReader().readText()
  private val script = demoScript(parseDemoEvents(raw))

  @Test
  fun everyRecordedLineBecomesAnEvent() {
    assertEquals(raw.lines().count { it.isNotBlank() }, parseDemoEvents(raw).size)
  }

  @Test
  fun exactlyOneQuestionIsAskedAndItComesBeforeTheFirstToolRuns() {
    val asks = script.withIndex().filter { it.value is DemoStep.AskUser }
    assertEquals(1, asks.size)
    val firstTool = script.indexOfFirst { it is DemoStep.Emit && it.event.toString().contains("tool_execution_start") }
    assertTrue(asks.single().index < firstTool)
  }

  @Test
  fun playingTheWholeScriptAndApprovingEndsWithTheToolDoneAndTheRunSettled() {
    var state = ChatState()
    var seq = 0L
    for (step in script) {
      when (step) {
        is DemoStep.Emit -> state = state.apply(++seq, step.event)
        is DemoStep.AskUser -> {
          state = state.apply(++seq, step.event)
          assertNotNull("the question is shown while waiting", state.approval)
          state = state.approvalResolved(state.approval!!.id)
        }
      }
    }
    assertFalse(state.running)
    assertNull(state.approval)
    assertTrue(state.items.first { it is ToolCall }.let { (it as ToolCall).status == ToolStatus.Done })
    assertTrue(state.items.any { it is UserMessage })
  }

  @Test
  fun theDemoReadsNothingFromARealMachineInItsText() {
    assertFalse(raw.contains("tapla", ignoreCase = true))
  }

  @Test
  fun delaysAreShortSoTheDemoDoesNotDrag() {
    val total = script.filterIsInstance<DemoStep.Emit>().sumOf { it.delayMs }
    assertTrue("demo should take under 20 s, took $total ms", total < 20_000)
  }
}
