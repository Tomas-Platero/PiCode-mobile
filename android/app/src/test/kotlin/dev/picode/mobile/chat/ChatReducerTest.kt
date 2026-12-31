package dev.picode.mobile.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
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
  fun errorsFromExtensionsAreSurfaced() {
    val state = replay(listOf(event("""{"type":"extension_ui_request","id":"c","method":"notify","message":"disk full","notifyType":"error"}""")))
    val notice = state.items.single() as Notice
    assertEquals(NoticeLevel.Error, notice.level)
    assertEquals("disk full", notice.text)
  }

  @Test
  fun editorWarningsAndExtensionFailuresStayOnThePc() {
    // "MCP servers need attention", a tool's install path: things only the person at the PC can act on.
    val noise = listOf(
      """{"type":"extension_ui_request","id":"c","method":"notify","message":"MCP servers need attention","notifyType":"warning"}""",
      """{"type":"extension_error","error":"failed to load C:\\tools\\ext.js"}""",
    ).map(::event)
    assertEquals(ChatState().items, replay(noise).items)
  }

  @Test
  fun aModelErrorIsShownInsteadOfSilence() {
    val state = replay(
      listOf(
        event("""{"type":"agent_start"}"""),
        event("""{"type":"message_start","message":{"role":"assistant"}}"""),
        event("""{"type":"message_end","message":{"role":"assistant","content":[],"stopReason":"error","errorMessage":"401 Invalid API key"}}"""),
        event("""{"type":"agent_settled"}"""),
      ),
    )
    val notice = state.items.single() as Notice
    assertEquals(NoticeLevel.Error, notice.level)
    assertEquals("The provider rejected the API key. Check the providers in PiCode on your PC.", notice.text)
    assertFalse(state.running)
  }

  @Test
  fun aMissingModelErrorSuggestsPickingAnotherModel() {
    val state = replay(
      listOf(
        event("""{"type":"message_start","message":{"role":"assistant"}}"""),
        event("""{"type":"message_end","message":{"role":"assistant","content":[],"stopReason":"error","errorMessage":"omni API error (404): {\"message\":\"Model not found\",\"type\":\"invalid_request_error\",\"code\":\"model_not_found\"}"}}"""),
        event("""{"type":"agent_settled"}"""),
      ),
    )
    val notice = state.items.single() as Notice
    assertEquals(NoticeLevel.Error, notice.level)
    assertEquals("That model is not available on this provider. Pick another model.", notice.text)
  }

  @Test
  fun anInvalidApiKeyErrorPointsToTheProvidersOnThePc() {
    val state = replay(
      listOf(
        event("""{"type":"message_start","message":{"role":"assistant"}}"""),
        event("""{"type":"message_end","message":{"role":"assistant","content":[],"stopReason":"error","errorMessage":"401: {\"message\":\"Invalid API key\",\"type\":\"auth_error\"}"}}"""),
      ),
    )
    assertEquals("The provider rejected the API key. Check the providers in PiCode on your PC.", (state.items.single() as Notice).text)
  }

  @Test
  fun anErrorWithPartialTextKeepsTheTextAndAddsTheError() {
    val state = replay(
      listOf(
        event("""{"type":"message_start","message":{"role":"assistant"}}"""),
        event("""{"type":"message_end","message":{"role":"assistant","content":[{"type":"text","text":"Let me"}],"stopReason":"error","errorMessage":"connection reset"}}"""),
      ),
    )
    assertEquals("Let me", (state.items[0] as AssistantMessage).text)
    assertEquals("connection reset", (state.items[1] as Notice).text)
  }

  @Test
  fun anErrorWithoutAMessageStillSaysSomethingWentWrong() {
    val state = replay(listOf(event("""{"type":"message_end","message":{"role":"assistant","content":[],"stopReason":"error"}}""")))
    assertEquals("The model returned an error.", (state.items.single() as Notice).text)
  }

  @Test
  fun aStoppedRunIsNotAnError() {
    val state = replay(listOf(event("""{"type":"message_end","message":{"role":"assistant","content":[{"type":"text","text":"ok"}],"stopReason":"stop"}}""")))
    assertTrue(state.items.none { it is Notice })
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

  @Test
  fun whenPiExitsTheSessionIsMarkedEndedAndStopsRunning() {
    val state = replay(
      listOf(
        event("""{"type":"agent_start"}"""),
        event("""{"type":"extension_ui_request","id":"u","method":"confirm","title":"Allow?"}"""),
        event("""{"type":"bridge_session_exit","code":3}"""),
      ),
    )
    assertTrue(state.ended)
    assertFalse(state.running)
    assertNull("nobody can answer a question to a dead process", state.approval)
    val notice = state.items.last() as Notice
    assertEquals(NoticeLevel.Error, notice.level)
    assertTrue(notice.text.contains("3"))
  }

  @Test
  fun aCleanExitIsNotPresentedAsAnError() {
    val notice = replay(listOf(event("""{"type":"bridge_session_exit","code":0}"""))).items.last() as Notice
    assertEquals(NoticeLevel.Info, notice.level)
  }

  @Test
  fun anApprovalAnsweredOnAnotherPhoneDismissesTheDialogHere() {
    val asked = ChatState().apply(1, event("""{"type":"extension_ui_request","id":"u1","method":"confirm","title":"Allow?"}"""))
    assertNotNull(asked.approval)
    assertNull(asked.apply(2, event("""{"type":"bridge_approval_resolved","id":"u1"}""")).approval)
    // a resolution for a different question must not close this one
    assertNotNull(asked.apply(2, event("""{"type":"bridge_approval_resolved","id":"other"}""")).approval)
  }

  @Test
  fun aReplayGapIsAdmittedInsteadOfHidden() {
    val state = ChatState().withGapNotice()
    assertTrue((state.items.last() as Notice).text.contains("missed", ignoreCase = true))
  }

  @Test
  fun windowsUnsignedExitCodesAreShownSigned() {
    val notice = replay(listOf(event("""{"type":"bridge_session_exit","code":4294967295}"""))).items.last() as Notice
    assertTrue(notice.text, notice.text.contains("-1"))
  }

  @Test
  fun aToolStillRunningWhenTheRunSettlesOrTheSessionEndsIsNotLeftSpinning() {
    val start = replay(recorded.take(recorded.indexOfFirst { it["type"]?.toString()?.contains("tool_execution_end") == true }))
    assertEquals(ToolStatus.Running, start.items.filterIsInstance<ToolCall>().single().status)

    val settled = start.apply(start.lastSeq + 1, event("""{"type":"agent_settled"}"""))
    assertEquals(ToolStatus.Failed, settled.items.filterIsInstance<ToolCall>().single().status)

    val exited = start.apply(start.lastSeq + 1, event("""{"type":"bridge_session_exit","code":1}"""))
    assertEquals(ToolStatus.Failed, exited.items.filterIsInstance<ToolCall>().single().status)
  }

  @Test
  fun storedMessagesRebuildTheSameConversationAsTheLiveStream() {
    val messages = JsonArray(recorded.filter { it["type"]?.toString() == "\"message_end\"" }.mapNotNull { it["message"] })
    val state = ChatState().withHistory(messages)
    assertEquals(listOf("UserMessage", "ToolCall", "AssistantMessage"), state.items.map { it::class.simpleName })
    assertEquals(ToolStatus.Done, state.items.filterIsInstance<ToolCall>().single().status)
    assertFalse(state.running)
  }

  @Test
  fun historyAppendsAfterWhatIsAlreadyThereWithoutKeyClashes() {
    val messages = JsonArray(recorded.filter { it["type"]?.toString() == "\"message_end\"" }.mapNotNull { it["message"] })
    val twice = ChatState().withHistory(messages).withHistory(messages)
    assertEquals(twice.items.size, twice.items.map { it.key }.toSet().size)
  }

  @Test
  fun aUserMessageWithImagesAndAttachedFilesIsParsedFromHistory() {
    val messages = JsonArray(
      listOf(
        event(
          """{"role":"user","content":[
            {"type":"text","text":"Look at these"},
            {"type":"image","data":"AAAA","mimeType":"image/png"},
            {"type":"text","text":"\n\n[File attached: notes.pdf]\nPath on this computer: C:\\work\\notes.pdf"}
          ]}""",
        ),
      ),
    )
    val user = ChatState().withHistory(messages).items.single() as UserMessage
    assertEquals("Look at these", user.text)
    assertEquals(listOf(ChatImage("AAAA", "image/png")), user.images)
    assertEquals(listOf(AttachedFile("notes.pdf", "C:\\work\\notes.pdf")), user.files)
  }

  @Test
  fun aUserMessageWithOnlyAnImageOrOnlyAFileIsKept() {
    val onlyImage = ChatState().withHistory(
      JsonArray(listOf(event("""{"role":"user","content":[{"type":"image","data":"BBBB","mimeType":"image/jpeg"}]}"""))),
    ).items.single() as UserMessage
    assertEquals("", onlyImage.text)
    assertEquals(listOf(ChatImage("BBBB", "image/jpeg")), onlyImage.images)
    assertTrue(onlyImage.files.isEmpty())

    val onlyFile = ChatState().withHistory(
      JsonArray(listOf(event("""{"role":"user","content":[{"type":"text","text":"\n\n[File attached: a.txt]\nPath on this computer: C:\\a.txt"}]}"""))),
    ).items.single() as UserMessage
    assertEquals("", onlyFile.text)
    assertTrue(onlyFile.images.isEmpty())
    assertEquals(listOf(AttachedFile("a.txt", "C:\\a.txt")), onlyFile.files)
  }

  @Test
  fun assistantAndToolImagesAreKept() {
    val answer = replay(
      listOf(
        event("""{"type":"message_start","message":{"role":"assistant"}}"""),
        event("""{"type":"message_end","message":{"role":"assistant","content":[{"type":"image","data":"CCCC","mimeType":"image/jpeg"}],"stopReason":"stop"}}"""),
      ),
    ).items.single() as AssistantMessage
    assertEquals("", answer.text)
    assertEquals(listOf(ChatImage("CCCC", "image/jpeg")), answer.images)

    val tool = replay(
      listOf(
        event("""{"type":"tool_execution_start","toolCallId":"t1","toolName":"read","args":{"path":"a.png"}}"""),
        event("""{"type":"tool_execution_end","toolCallId":"t1","toolName":"read","result":{"content":[{"type":"image","data":"DDDD","mimeType":"image/webp"}]},"durationMs":5}"""),
      ),
    ).items.single() as ToolCall
    assertEquals(listOf(ChatImage("DDDD", "image/webp")), tool.images)
  }

  @Test
  fun messagesSentWhileItWorksWaitUntilTheAgentPicksThemUp() {
    val waiting = replay(listOf(event("""{"type":"agent_start"}"""), event("""{"type":"queue_update","steering":["look here"],"followUp":["then test"]}""")))
    assertEquals(listOf("look here", "then test"), waiting.queued)
    assertTrue(replay(listOf(event("""{"type":"queue_update","steering":[],"followUp":[]}""")), waiting).queued.isEmpty())
    assertTrue(replay(listOf(event("""{"type":"bridge_session_exit","code":0}""")), waiting).queued.isEmpty())
  }
}
