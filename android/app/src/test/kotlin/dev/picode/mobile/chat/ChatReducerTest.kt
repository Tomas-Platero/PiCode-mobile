package dev.picode.mobile.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatReducerTest {
  /** A real pi 1.10.0 run: user asks to read a file -> `read` tool call -> final answer. */
  private val recorded: List<JsonObject> =
    javaClass.getResourceAsStream("/pi-read-tool-run.jsonl")!!.bufferedReader().readLines()
      .filter { it.isNotBlank() }
      .map { Json.parseToJsonElement(it).jsonObject }

  private fun replay(events: List<JsonObject>, from: ChatState = ChatState()): ChatState =
    events.foldIndexed(from) { index, state, event -> state.apply(from.lastSeq + index + 1, event) }

  private fun event(json: String) = Json.parseToJsonElement(json).jsonObject

  @Test
  fun recordedRunProducesUserToolAndAnswerInOrder() {
    val state = replay(recorded)

    val kinds = state.items.map { it::class.simpleName }
    assertEquals(listOf("UserMessage", "ToolCall", "AssistantMessage"), kinds)

    val user = state.items[0] as UserMessage
    assertTrue(user.text.startsWith("Use the read tool to read notes.txt"))

    val tool = state.items[1] as ToolCall
    assertEquals("read", tool.name)
    assertEquals("notes.txt", tool.args)
    assertEquals(ToolStatus.Done, tool.status)
    assertEquals("hello from fixture\n", tool.output)
    assertNotNull(tool.durationMs)

    val answer = state.items[2] as AssistantMessage
    assertEquals("notes.txt says \"hello from fixture\".", answer.text)
    assertFalse(answer.streaming)

    assertFalse("agent_settled ends the run", state.running)
  }

  @Test
  fun theSystemPromptAndEditorChromeNeverShowUp() {
    val state = replay(recorded)
    assertTrue(state.items.none { it is Notice })
    assertTrue(state.items.none { it is UserMessage && it.text.isEmpty() })
    assertNull(state.approval)
  }

  @Test
  fun textStreamsInBeforeTheMessageEnds() {
    // Cut the recording right after the first visible text delta of the final answer.
    val cut = recorded.indexOfFirst {
      it["assistantMessageEvent"]?.jsonObject?.get("type")?.toString() == "\"text_delta\""
    }
    val state = replay(recorded.take(cut + 1))
    val streaming = state.items.last() as AssistantMessage
    assertTrue(streaming.streaming)
    assertEquals("notes", streaming.text)
    assertTrue("run is still in progress", state.running)
  }

  @Test
  fun aToolCallShowsAsRunningUntilItsResultArrives() {
    val end = recorded.indexOfFirst { it["type"].toString() == "\"tool_execution_end\"" }
    val state = replay(recorded.take(end)) // up to, not including, the result
    val tool = state.items.filterIsInstance<ToolCall>().single()
    assertEquals(ToolStatus.Running, tool.status)
    assertNull(tool.output)
  }

  @Test
  fun replayedEventsAreIgnored() {
    val once = replay(recorded)
    val twice = recorded.foldIndexed(once) { index, state, event -> state.apply(index + 1L, event) }
    assertEquals(once, twice)
  }

  @Test
  fun aConfirmRequestBecomesAnApprovalAndClearsWhenAnswered() {
    val state =
      ChatState()
        .apply(1, event("""{"type":"extension_ui_request","id":"u1","method":"confirm","title":"Allow dangerous command?","message":"rm -rf build","timeout":30000}"""))
    val approval = state.approval!!
    assertEquals("u1", approval.id)
    assertEquals("confirm", approval.method)
    assertEquals("Allow dangerous command?", approval.title)
    assertEquals("rm -rf build", approval.message)
    assertEquals(30000L, approval.timeoutMs)

    assertNull(state.approvalResolved("u1").approval)
    assertEquals("a stale id must not clear a newer question", state, state.approvalResolved("other"))
  }

  @Test
  fun aSelectRequestKeepsItsOptions() {
    val state =
      ChatState().apply(1, event("""{"type":"extension_ui_request","id":"u2","method":"select","title":"Pick","options":["Allow","Block"]}"""))
    assertEquals(listOf("Allow", "Block"), state.approval!!.options)
  }

  @Test
  fun statusWidgetAndInfoNoticesAreNotConversation() {
    val noise = listOf(
      """{"type":"extension_ui_request","id":"a","method":"setStatus","statusKey":"k","statusText":"on"}""",
      """{"type":"extension_ui_request","id":"b","method":"setWidget","widgetKey":"w"}""",
      """{"type":"extension_ui_request","id":"c","method":"notify","message":"ready","notifyType":"info"}""",
    ).map(::event)
    assertEquals(ChatState().items, replay(noise).items)
  }

  @Test
  fun warningsAndErrorsFromExtensionsAreSurfaced() {
    val state = replay(listOf(event("""{"type":"extension_ui_request","id":"c","method":"notify","message":"disk almost full","notifyType":"warning"}""")))
    val notice = state.items.single() as Notice
    assertEquals(NoticeLevel.Warning, notice.level)
    assertEquals("disk almost full", notice.text)
  }

  @Test
  fun aToolErrorMarksTheCallFailed() {
    val state = replay(
      listOf(
        event("""{"type":"tool_execution_start","toolCallId":"t1","toolName":"bash","args":{"command":"false"}}"""),
        event("""{"type":"tool_execution_end","toolCallId":"t1","toolName":"bash","result":{"content":[{"type":"text","text":"exit 1"}]},"isError":true,"durationMs":12}"""),
      ),
    )
    val tool = state.items.single() as ToolCall
    assertEquals(ToolStatus.Failed, tool.status)
    assertEquals("false", tool.args)
    assertEquals("exit 1", tool.output)
    assertEquals(12L, tool.durationMs)
  }

  @Test
  fun unknownEventsAreIgnoredButStillAdvanceTheSequence() {
    val state = ChatState().apply(5, event("""{"type":"something_from_a_newer_pi"}"""))
    assertEquals(5L, state.lastSeq)
    assertTrue(state.items.isEmpty())
  }
}
