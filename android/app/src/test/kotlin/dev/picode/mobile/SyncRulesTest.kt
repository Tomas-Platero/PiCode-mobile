package dev.picode.mobile

import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.chat.AttachmentKind
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.ScheduledState
import dev.picode.mobile.chat.withHistory
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.ArtifactFile
import dev.picode.mobile.protocol.FolderEntry
import dev.picode.mobile.protocol.FolderListing
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.tasks.TaskDetailState
import dev.picode.mobile.tasks.TaskKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncRulesTest {
  private fun session(id: String, running: Boolean = false, exited: Boolean = false, activity: Long = 0, owner: SessionOwner? = null, planMode: Boolean = false) =
    SessionInfo(id, "/p/$id", null, 1, 0, exited, running, activity, owner, planMode)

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

  @Test
  fun tasksAnswersOnlyFillTheOpenConversation() {
    val running = listOf(dev.picode.mobile.tasks.PiTask("a", dev.picode.mobile.tasks.TaskKind.Job, dev.picode.mobile.tasks.TaskState.Running, "Tarea", "sleep 30", startedAt = 10))
    val finished = listOf(dev.picode.mobile.tasks.PiTask("b", dev.picode.mobile.tasks.TaskKind.Agent, dev.picode.mobile.tasks.TaskState.Done, "Revisor", ""))
    val open = inChat("s1")
    val state = open.applyServer(ServerMessage.Tasks("s1", running, finished))
    assertTrue(state.chat.tasks.loaded)
    assertEquals(running, state.chat.tasks.running)
    assertEquals(finished, state.chat.tasks.finished)
    // A board from another conversation never leaks into this one.
    val other = open.applyServer(ServerMessage.Tasks("s2", running, emptyList()))
    assertFalse(other.chat.tasks.loaded)
    assertTrue(other.chat.tasks.running.isEmpty())
  }

  @Test
  fun taskDetailUpdatesOnlyTheTaskItsSheetOpened() {
    val opened = inChat("s1")
    val base = opened.copy(chat = opened.chat.copy(taskDetail = TaskDetailState("job-1", "Build", TaskKind.Job)))
    val answered = base.applyServer(ServerMessage.TaskDetail("s1", "job-1", true, "line\n"))
    assertEquals("line\n", answered.chat.taskDetail?.content)
    assertFalse(answered.chat.taskDetail?.loading ?: true)
    // Another task or another conversation never touches the open sheet.
    assertEquals("", base.applyServer(ServerMessage.TaskDetail("s1", "job-2", true, "nope")).chat.taskDetail?.content)
    assertEquals("", base.applyServer(ServerMessage.TaskDetail("s2", "job-1", true, "nope")).chat.taskDetail?.content)
    val gone = base.applyServer(ServerMessage.TaskDetail("s1", "job-1", false, ""))
    assertFalse(gone.chat.taskDetail?.available ?: true)
    val closed = base.copy(chat = base.chat.copy(taskDetail = null))
    assertNull(closed.applyServer(ServerMessage.TaskDetail("s1", "job-1", true, "x")).chat.taskDetail)
  }

  @Test
  fun folderAndHistoryAnswersLandInTheState() {
    val listing = FolderListing("C:/work", null, listOf(FolderEntry("C:/work/a", "a")))
    assertEquals(listing, UiState().applyServer(ServerMessage.Folders(listing)).folders)
    val items = listOf(HistoryItem("abc-12345", "C:/work", "Fix it", 5))
    assertEquals(items, UiState().applyServer(ServerMessage.History(items)).history)
  }

  @Test
  fun aResumedSessionShowsLoadingUntilItsHistoryArrivesOrItEnds() {
    val created = UiState(resumeRequested = true).applyServer(ServerMessage.SessionCreated(session("s1")))
    assertTrue(created.chat.loadingHistory)
    assertFalse(created.resumeRequested)

    val reply = Json.parseToJsonElement("""{"type":"response","success":true,"data":{"messages":[]}}""").jsonObject
    assertFalse(created.applyServer(ServerMessage.Response("s1", "history:s1", reply)).chat.loadingHistory)

    val exit = Json.parseToJsonElement("""{"type":"bridge_session_exit","code":1}""").jsonObject
    assertFalse(created.applyServer(ServerMessage.Event("s1", 1, exit)).chat.loadingHistory)

    assertFalse(UiState().applyServer(ServerMessage.SessionCreated(session("s2"))).chat.loadingHistory)
  }

  private val stored = """{"messages":[{"role":"user","content":[{"type":"text","text":"old"}]},{"role":"assistant","content":[{"type":"text","text":"answer"}]}]}"""

  @Test
  fun reopeningASessionReplacesTheReplayedTailWithTheFullHistory() {
    val tail = ChatState().withHistory(
      Json.parseToJsonElement("""[{"role":"assistant","content":[{"type":"text","text":"answer"}]}]""").let { it as kotlinx.serialization.json.JsonArray },
    ).copy(lastSeq = 7)
    val open = UiState(currentSession = "s1", chat = tail.copy(loadingHistory = true))
    val after = open.applyServer(reply("history:s1", stored))
    assertEquals(2, after.chat.items.size)
    assertEquals(7L, after.chat.lastSeq)
    assertFalse(after.chat.loadingHistory)
  }

  @Test
  fun aRunInProgressIsNotReplacedByTheStoredHistory() {
    val live = ChatState(running = true, loadingHistory = true, lastSeq = 3)
    val after = UiState(currentSession = "s1", chat = live).applyServer(reply("history:s1", stored))
    assertEquals(live.copy(loadingHistory = false), after.chat)
  }

  @Test
  fun aFailedHistoryRequestStopsTheLoadingState() {
    val open = UiState(currentSession = "s1", chat = ChatState(loadingHistory = true))
    assertFalse(open.applyServer(reply("history:s1", "null", success = false)).chat.loadingHistory)
  }

  @Test
  fun startingASessionClosesTheFolderPicker() {
    val picking = UiState(pickingFolder = true)
    assertFalse(picking.applyServer(ServerMessage.SessionCreated(session("s1"))).pickingFolder)
  }

  @Test
  fun aHistoryAnswerForTheOpenSessionRebuildsItsChatButOtherAnswersDoNot() {
    val reply = Json.parseToJsonElement(
      """{"type":"response","id":"history:s1","command":"get_messages","success":true,"data":{"messages":[{"role":"user","content":[{"type":"text","text":"hello"}]}]}}""",
    ).jsonObject
    val open = UiState(currentSession = "s1")
    assertEquals(1, open.applyServer(ServerMessage.Response("s1", "history:s1", reply)).chat.items.size)
    assertEquals(0, UiState(currentSession = "other").applyServer(ServerMessage.Response("s1", "history:s1", reply)).chat.items.size)
    assertEquals(0, open.applyServer(ServerMessage.Response("s1", "c1", reply)).chat.items.size)
  }

  private fun reply(id: String, data: String, success: Boolean = true) =
    ServerMessage.Response("s1", id, Json.parseToJsonElement("""{"type":"response","success":$success,"data":$data}""").jsonObject)

  @Test
  fun controlAnswersOfTheOpenSessionFillTheControls() {
    val open = UiState(currentSession = "s1")
    val withState = open.applyServer(reply("state:s1", """{"model":{"id":"m","name":"M","provider":"p"},"thinkingLevel":"high"}"""))
    assertEquals("m", withState.controls.model?.id)
    assertEquals("high", withState.controls.thinkingLevel)
    assertEquals(listOf("off", "low"), open.applyServer(reply("levels:s1", """{"levels":["off","low"]}""")).controls.levels)
    assertEquals(1, open.applyServer(reply("models:s1", """{"models":[{"id":"m","provider":"p"}]}""")).controls.models.size)
    assertEquals("n", open.applyServer(reply("model:s1", """{"id":"n","name":"N","provider":"p"}""")).controls.model?.id)
  }

  @Test
  fun controlAnswersForAnotherSessionOrThatFailedAreIgnored() {
    val data = """{"model":{"id":"m","name":"M","provider":"p"}}"""
    assertNull(UiState(currentSession = "other").applyServer(reply("state:s1", data)).controls.model)
    assertNull(UiState(currentSession = "s1").applyServer(reply("state:s1", data, success = false)).controls.model)
  }

  @Test
  fun aNewSessionStartsWithoutTheOldSessionsControls() {
    val before = UiState(controls = Controls(model = ModelOption("p", "m", "M", false), thinkingLevel = "low"))
    assertNull(before.applyServer(ServerMessage.SessionCreated(session("s2"))).controls.model)
  }

  @Test
  fun theCommandListOfTheOpenSessionIsKept() {
    val after = UiState(currentSession = "s1").applyServer(reply("commands:s1", """{"commands":[{"name":"nan","description":"Credits"}]}"""))
    assertEquals(listOf("nan"), after.controls.commands.map { it.name })
  }

  @Test
  fun openingProvidersOnThePcTellsThePersonWhatHappened() {
    val opened = UiState().applyServer(ServerMessage.HostActionResult("open_providers", handled = true))
    assertEquals(ProviderHint.OpenedOnPc, opened.providerHint)
    val notHandled = UiState().applyServer(ServerMessage.HostActionResult("open_providers", handled = false))
    assertEquals(ProviderHint.DoItOnPc, notHandled.providerHint)
  }

  @Test
  fun theProviderHintGoesAwayWhenAnotherSessionOpens() {
    val hinted = UiState(providerHint = ProviderHint.OpenedOnPc)
    assertNull(hinted.applyServer(ServerMessage.SessionCreated(session("s2"))).providerHint)
  }

  @Test
  fun theProviderHintGoesAwayOnItsOwnWhenTheModelAppears() {
    val hinted = inChat("s1").copy(
      controls = Controls(model = ModelOption("unknown", "unknown", "unknown", false)),
      providerHint = ProviderHint.OpenedOnPc,
    )
    val connected = hinted.applyServer(reply("state:s1", """{"model":{"id":"m","name":"M","provider":"nan"},"thinkingLevel":"low"}"""))
    assertNull(connected.providerHint)
    assertFalse(connected.controls.noProvider)
  }

  @Test
  fun theProviderHintStaysWhileThePcStillHasNoProvider() {
    val hinted = inChat("s1").copy(providerHint = ProviderHint.DoItOnPc)
    val still = hinted.applyServer(reply("state:s1", """{"model":{"id":"unknown","name":"unknown","provider":"unknown"},"thinkingLevel":"off"}"""))
    assertEquals(ProviderHint.DoItOnPc, still.providerHint)
    assertTrue(still.controls.noProvider)
  }

  @Test
  fun editorOwnedSessionsKeepTheOwnerThatShowsTheListBadge() {
    val listed = UiState().applyServer(
      ServerMessage.Sessions(listOf(session("a", owner = SessionOwner.Editor), session("b", owner = SessionOwner.Phone))),
    )
    assertEquals(SessionOwner.Editor, listed.sessions.first { it.sessionId == "a" }.owner)
    assertEquals(SessionOwner.Phone, listed.sessions.first { it.sessionId == "b" }.owner)
  }

  @Test
  fun anOlderBridgeWithoutOwnerLeavesTheSessionUnmarked() {
    val older = UiState(sessions = listOf(session("a")), currentSession = "a")
    assertNull(older.sessions.single().owner)
    assertEquals(older, older.applyServer(ServerMessage.Attached("a", 10, 1, gap = false)))
  }

  @Test
  fun attachOwnerMarksTheConversationWithoutLosingOtherSessions() {
    val listed = UiState(sessions = listOf(session("a"), session("b")), currentSession = "a")
    val editor = listed.applyServer(ServerMessage.Attached("a", 10, 1, gap = false, owner = SessionOwner.Editor))
    assertEquals(SessionOwner.Editor, editor.sessions.first { it.sessionId == "a" }.owner)
    assertNull(editor.sessions.first { it.sessionId == "b" }.owner)

    val phone = editor.applyServer(ServerMessage.Attached("a", 11, 1, gap = false, owner = SessionOwner.Phone))
    assertEquals(SessionOwner.Phone, phone.sessions.first { it.sessionId == "a" }.owner)

    // An older answer without owner does not erase what the list already said.
    val kept = editor.applyServer(ServerMessage.Attached("a", 12, 1, gap = false))
    assertEquals(SessionOwner.Editor, kept.sessions.first { it.sessionId == "a" }.owner)
  }

  @Test
  fun sessionListAndUpdatesKeepTheOwnerUpToDateForTheBadge() {
    val listed = UiState().applyServer(ServerMessage.Sessions(listOf(session("a", owner = SessionOwner.Editor))))
    val switched = listed.applyServer(ServerMessage.SessionUpdated(session("a", owner = SessionOwner.Phone)))
    assertEquals(SessionOwner.Editor, listed.sessions.single().owner)
    assertEquals(SessionOwner.Phone, switched.sessions.single().owner)
  }

  @Test
  fun aNewEditorOwnedSessionOpensWithItsOwnerKeptAndWritable() {
    val state = UiState(resumeRequested = true).applyServer(ServerMessage.SessionCreated(session("s1", owner = SessionOwner.Editor)))
    assertEquals("s1", state.currentSession)
    assertTrue(state.chat.loadingHistory)
    assertEquals(SessionOwner.Editor, state.sessions.single { it.sessionId == "s1" }.owner)
    assertFalse(state.chat.ended)
  }

  @Test
  fun aStateAnswerOfAnotherChatNeverClearsTheHint() {
    val hinted = inChat("s1").copy(providerHint = ProviderHint.OpenedOnPc)
    val other = hinted.applyServer(reply("state:s2", """{"model":{"id":"m","name":"M","provider":"nan"}}""").let { ServerMessage.Response("s2", "state:s2", it.response) })
    assertEquals(ProviderHint.OpenedOnPc, other.providerHint)
  }

  private fun failedResponse(id: String, error: String, sessionId: String = "s1") =
    ServerMessage.Response(
      sessionId,
      id,
      Json.parseToJsonElement("""{"type":"response","success":false,"error":"$error"}""").jsonObject,
    )

  @Test
  fun aFailedModelChangeSurfacesAFriendlyErrorInsteadOfSilence() {
    val open = inChat("s1")
    val failed = open.applyServer(failedResponse("model:s1", "Model not found: omni/nan-providers/claude-haiku-5-5-medium"))
    assertEquals("That model is not available on this provider. Pick another model.", failed.error)
  }

  @Test
  fun planModeTravelsInSessionsAndUpdatesFromTheResponse() {
    val listed = UiState().applyServer(ServerMessage.Sessions(listOf(session("s1", planMode = true))))
    assertTrue(listed.sessions.single().planMode)
    val updated = listed.applyServer(ServerMessage.SessionUpdated(session("s1", planMode = false)))
    assertFalse(updated.sessions.single().planMode)

    val open = inChat("s1").copy(sessions = listOf(session("s1")))
    val on = open.applyServer(reply("plan:s1", """{"on":true}"""))
    assertTrue(on.sessions.single().planMode)
    val failed = open.applyServer(failedResponse("plan:s1", "not allowed"))
    assertFalse(failed.sessions.single().planMode)
    assertEquals("Not allowed.", failed.error)
  }

  @Test
  fun enhanceReplacesTheDraftOnlyWhenTheAnswerHasText() {
    val pending = inChat("s1").copy(enhancePending = true)
    val improved = pending.applyServer(reply("enhance:s1", """{"text":"Better wording"}"""))
    assertFalse(improved.enhancePending)
    assertEquals("Better wording", improved.enhancedDraft)

    val unchanged = pending.applyServer(reply("enhance:s1", """{"text":""}"""))
    assertFalse(unchanged.enhancePending)
    assertNull(unchanged.enhancedDraft)

    val failed = pending.applyServer(failedResponse("enhance:s1", "boom"))
    assertFalse(failed.enhancePending)
    assertEquals("Boom.", failed.error)

    val otherSession = pending.applyServer(reply("enhance:s2", """{"text":"x"}""").let { ServerMessage.Response("s2", "enhance:s2", it.response) })
    assertTrue(otherSession.enhancePending)
    assertNull(otherSession.enhancedDraft)
  }

  @Test
  fun scheduledListAddAndCancelUpdateTheState() {
    val open = inChat("s1")
    val listed = open.applyServer(
      reply("schedule:list:s1", """{"items":[{"id":"b","message":"later","at":2000},{"id":"a","message":"soon","at":1000}]}"""),
    )
    assertEquals(listOf("a", "b"), listed.scheduled.items.map { it.id })

    val added = listed.copy(scheduled = listed.scheduled.copy(adding = true))
      .applyServer(reply("schedule:add:s1", """{"item":{"id":"c","message":"third","at":1500}}"""))
    assertEquals(listOf("a", "c", "b"), added.scheduled.items.map { it.id })
    assertEquals("c", added.scheduled.justAdded?.id)
    assertFalse(added.scheduled.adding)

    val cancelling = added.copy(scheduled = added.scheduled.copy(cancelling = "b", justAdded = null))
    val cancelled = cancelling.applyServer(reply("schedule:cancel:s1", """{"cancelled":true}"""))
    assertEquals(listOf("a", "c"), cancelled.scheduled.items.map { it.id })
    assertNull(cancelled.scheduled.cancelling)

    val refused = cancelling.applyServer(reply("schedule:cancel:s1", """{"cancelled":false}"""))
    assertEquals(3, refused.scheduled.items.size)
    assertNull(refused.scheduled.cancelling)

    val listFailed = open.copy(scheduled = ScheduledState(loading = true)).applyServer(failedResponse("schedule:list:s1", "offline"))
    assertFalse(listFailed.scheduled.loading)
    assertEquals("Offline.", listFailed.scheduled.error)

    val addFailed = open.copy(scheduled = ScheduledState(adding = true)).applyServer(failedResponse("schedule:add:s1", "busy"))
    assertFalse(addFailed.scheduled.adding)
    assertEquals("Busy.", addFailed.scheduled.error)
  }

  @Test
  fun workspacesFillTheNewSessionChooserAndStartingOneClosesIt() {
    val workspace = dev.picode.mobile.protocol.MobileWorkspace("w1", "Área", "workspace", listOf("C:\\a", "C:\\b"), "C:\\a", true)
    val browsing = UiState(showNewSession = true, workspacesLoaded = false)
    val listed = browsing.applyServer(ServerMessage.Workspaces("w1", listOf(workspace)))
    assertTrue(listed.workspacesLoaded)
    assertEquals(listOf(workspace), listed.workspaces)
    val started = listed.applyServer(ServerMessage.SessionCreated(session("s1")))
    assertFalse(started.showNewSession)
    assertFalse(started.workspacesLoaded)
  }

  @Test
  fun switchingOrClosingTheChatClearsItsAttachmentsEnhanceScheduleAndVoice() {
    val pendingAttachment = PendingAttachment("k", AttachmentKind.File, "a.txt", "text/plain", "AAAA", 3)
    val open = inChat("s1").copy(
      attachments = listOf(pendingAttachment),
      enhancePending = true,
      enhancedDraft = "improved",
      scheduled = ScheduledState(loading = true),
      voiceListening = true,
      voiceTranscribing = true,
      voiceRequestId = "transcribe:final:1",
      voiceTranscript = "late",
      voiceTranscriptFinal = true,
      voiceNotice = "Voice input could not listen. Try again.",
    )
    val switched = open.applyServer(ServerMessage.SessionCreated(session("s2")))
    assertTrue(switched.attachments.isEmpty())
    assertFalse(switched.enhancePending)
    assertNull(switched.enhancedDraft)
    assertFalse(switched.scheduled.loading)
    assertFalse(switched.voiceListening)
    assertFalse(switched.voiceTranscribing)
    assertNull(switched.voiceRequestId)
    assertNull(switched.voiceTranscript)
    assertFalse(switched.voiceTranscriptFinal)
    assertNull(switched.voiceNotice)

    val closed = open.applyServer(ServerMessage.SessionClosed("s1"))
    assertTrue(closed.attachments.isEmpty())
    assertFalse(closed.enhancePending)
    assertNull(closed.enhancedDraft)
    assertFalse(closed.voiceListening)
  }

  @Test
  fun voiceInterimAndFinalTranscriptsOnlyApplyToTheRequestInFlight() {
    val recording = UiState(currentSession = "s1", voiceRequestId = "transcribe:interim:1")
    val ignored = recording.applyServer(ServerMessage.Transcript("transcribe:interim:0", "late", "es"))
    assertEquals("transcribe:interim:1", ignored.voiceRequestId)
    assertNull(ignored.voiceTranscript)

    val sketch = recording.applyServer(ServerMessage.Transcript("transcribe:interim:1", "¿Qué", "es"))
    assertFalse(sketch.voiceTranscribing)
    assertNull(sketch.voiceRequestId)
    assertEquals("¿Qué", sketch.voiceTranscript)
    assertFalse(sketch.voiceTranscriptFinal)

    val interimFailure = recording.applyServer(ServerMessage.Error("transcribe:interim:1", "busy"))
    assertNull(interimFailure.voiceRequestId)
    assertNull(interimFailure.voiceNotice)
    assertNull(interimFailure.error)

    val finishing = UiState(currentSession = "s1", voiceTranscribing = true, voiceRequestId = "transcribe:final:2")
    val done = finishing.applyServer(ServerMessage.Transcript("transcribe:final:2", "¿Qué tal?", "es"))
    assertFalse(done.voiceTranscribing)
    assertNull(done.voiceRequestId)
    assertEquals("¿Qué tal?", done.voiceTranscript)
    assertTrue(done.voiceTranscriptFinal)
    assertNull(done.error)

    val failed = finishing.applyServer(ServerMessage.Error("transcribe:final:2", "transcription failed"))
    assertFalse(failed.voiceTranscribing)
    assertNull(failed.voiceRequestId)
    assertEquals("transcription failed", failed.voiceNotice)
    assertNull(failed.error)
  }

  @Test
  fun settingsFromPiCodeStopVoiceWhenTurnedOffAndStayAvailable() {
    val active = UiState(
      voiceListening = true,
      voiceTranscribing = true,
      voiceRequestId = "transcribe:final:1",
      voiceTranscript = "hola",
      voiceNotice = "Voice input could not listen. Try again.",
    )
    val off = active.applyServer(
      ServerMessage.MobileSettings(
        dev.picode.mobile.protocol.MobileSettings(
          defaultModel = "omni/deepseek/deepseek-v4-flash",
          defaultThinking = "high",
          defaultPlan = true,
          voiceEnabled = false,
          voiceLanguage = "es",
          voiceInterim = false,
        ),
      ),
    )
    assertFalse(off.voiceAllowed)
    assertFalse(off.voiceListening)
    assertFalse(off.voiceTranscribing)
    assertNull(off.voiceRequestId)
    assertNull(off.voiceTranscript)
    assertNull(off.voiceNotice)
    assertEquals("omni/deepseek/deepseek-v4-flash", off.mobileSettings?.defaultModel)
    assertTrue(off.mobileSettings?.defaultPlan == true)

    val on = UiState(voiceListening = true).applyServer(
      ServerMessage.MobileSettings(dev.picode.mobile.protocol.MobileSettings(defaultModel = "omni/x")),
    )
    assertTrue(on.voiceAllowed)
    assertTrue(on.voiceListening)
    assertEquals("omni/x", on.mobileSettings?.defaultModel)
  }

  @Test
  fun aFileFetchedForSharingKeepsShareModeUntilTheSheetOpens() {
    val file = ArtifactFile("0123456789abcdef01234567", "a.png", "image/png", 3, byteArrayOf(1, 2, 3))
    val ui = UiState(artifacts = ArtifactsState(opening = file.id, mode = OpenMode.Share))
      .applyServer(ServerMessage.ArtifactOpened(file))
    assertEquals(file, ui.artifacts.opened)
    assertEquals(OpenMode.Share, ui.artifacts.mode)
    assertNull(ui.artifacts.opening)
    assertFalse(ui.artifacts.showViewer)
  }

  @Test
  fun theLinkCountsAsLostFromAFailureUntilThePcAcceptsThePhoneAgain() {
    val fresh = UiState().withLink(LinkState.Connecting)
    assertFalse(fresh.linkLost)
    val failed = fresh.withLink(LinkState.Failed("timeout"))
    assertTrue(failed.linkLost)
    // Trying again must not make the screen jump back and forth.
    assertTrue(failed.withLink(LinkState.Connecting).linkLost)
    assertTrue(failed.withLink(LinkState.Connected).linkLost)
    assertFalse(failed.withLink(LinkState.Connected).applyServer(ServerMessage.Authed("d")).linkLost)
  }

  @Test
  fun reconnectingClearsTheErrorsThatOnlySaidThereWasNoConnection() {
    val offline = UiState(error = "Not connected.", artifacts = ArtifactsState(error = "x")).applyServer(ServerMessage.Authed("d"))
    assertNull(offline.error)
    assertNull(offline.artifacts.error)
    // Inside a chat it explains why the prompt came back, and other errors are never touched.
    assertEquals("Not connected.", inChat("a").copy(error = "Not connected.").applyServer(ServerMessage.Authed("d")).error)
    assertEquals("Other", UiState(error = "Other").applyServer(ServerMessage.Authed("d")).error)
  }

  private fun answer(id: String, body: String, session: String = "a") =
    ServerMessage.Response(session, id, Json.parseToJsonElement(body).jsonObject)

  @Test
  fun aRenameTheAgentRefusesPutsTheOldNameBack() {
    val state = inChat("a").copy(sessions = listOf(session("a").copy(name = "old"))).renamed("a", "new")
    assertEquals("new", state.sessions.single().name)
    val listed = state.applyServer(ServerMessage.Sessions(listOf(session("a").copy(name = "old"))))
    assertEquals("new", listed.sessions.single().name)
    val refused = listed.applyServer(answer("rename:a", """{"success":false,"error":"No."}"""))
    assertEquals("old", refused.sessions.single().name)
    assertEquals("No.", refused.error)
    assertTrue(refused.renames.isEmpty())
  }

  @Test
  fun aSecondRenameStillKnowsTheNameThePcHas() {
    val state = inChat("a").copy(sessions = listOf(session("a").copy(name = "old"))).renamed("a", "one").renamed("a", "two")
    assertEquals("two", state.applyServer(ServerMessage.SessionUpdated(session("a").copy(name = "old"))).sessions.single().name)
  }

  @Test
  fun theStateAnswerSaysWhichStoredConversationAChatIsEvenWhenItIsNotOpen() {
    val state = inChat("a").applyServer(answer("state:b", """{"success":true,"data":{"sessionId":"file-b"}}""", session = "b"))
    assertEquals(mapOf("b" to "file-b"), state.transcripts)
    assertNull(state.controls.model)
  }

  @Test
  fun aReopenedConversationIsLinkedToTheOneItCameFrom() {
    val state = UiState(authed = true, resumeRequested = true, resumeId = "file").applyServer(ServerMessage.SessionCreated(session("new")))
    assertEquals(mapOf("new" to "file"), state.transcripts)
    assertNull(state.resumeId)
  }

  @Test
  fun aChatThePcHoldsCanBeRenamedOnlyWhenItsPiCodeAnswersForIt() {
    val held = UiState(sessions = listOf(session("a", owner = SessionOwner.Editor)), currentSession = "a", authed = true)
    assertFalse(held.canRenameOpenChat())
    assertFalse(held.applyServer(answer("stats:a", """{"success":false,"error":"no"}""")).canRenameOpenChat())
    assertTrue(held.applyServer(answer("stats:a", """{"success":true,"data":{"cost":0}}""")).canRenameOpenChat())
    assertTrue(inChat("a").canRenameOpenChat())
    assertFalse(UiState().canRenameOpenChat())
  }

  @Test
  fun statsAreAskedAgainWhenATurnEndsAlsoInAChatThePcHolds() {
    fun event(json: String) = ServerMessage.Event("a", 1, Json.parseToJsonElement(json).jsonObject)
    val answered = event("""{"type":"message_end","message":{"role":"assistant","stopReason":"stop"}}""")
    val held = UiState(sessions = listOf(session("a", owner = SessionOwner.Editor)), currentSession = "a", authed = true)
    assertTrue(held.endsTurnOnPc(answered))
    assertFalse(held.endsTurnOnPc(event("""{"type":"message_end","message":{"role":"assistant","stopReason":"toolUse"}}""")))
    assertFalse(held.endsTurnOnPc(event("""{"type":"message_end","message":{"role":"user"}}""")))
    assertFalse(inChat("a").endsTurnOnPc(answered))
    assertFalse(held.copy(currentSession = "b").endsTurnOnPc(answered))
  }

  @Test
  fun statsFillTheMeterAndAFailureLeavesItHidden() {
    val stats = """{"success":true,"data":{"contextUsage":{"tokens":1,"contextWindow":10,"percent":10}}}"""
    val state = inChat("a").applyServer(answer("stats:a", stats))
    assertEquals(10, state.stats?.percent)
    assertNull(state.clearSessionExtras().stats)
    val failed = inChat("a").applyServer(answer("stats:a", """{"success":false,"error":"x"}"""))
    assertNull(failed.stats)
    assertNull(failed.error)
  }

  @Test
  fun takenBackMessagesReturnToTheComposerAfterWhatWasTyped() {
    val waiting = inChat("a").copy(chat = ChatState(running = true, queued = listOf("one", "two")), takeBackOnto = "typed")
    val state = waiting.applyServer(answer("unqueue:a", """{"success":true,"data":{"steering":["one"],"followUp":["two"]}}"""))
    assertEquals("typed\n\none\n\ntwo", state.enhancedDraft)
    assertTrue(state.chat.queued.isEmpty())
  }

  @Test
  fun aMessageRefusedWhileTheAgentWorksSaysWhy() {
    assertEquals("Busy.", inChat("a").applyServer(answer("steer:a", """{"success":false,"error":"Busy."}""")).error)
  }
}
