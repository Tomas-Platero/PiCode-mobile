package dev.picode.mobile

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.withHistory
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.protocol.FolderEntry
import dev.picode.mobile.protocol.FolderListing
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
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
  private fun session(id: String, running: Boolean = false, exited: Boolean = false, activity: Long = 0, owner: SessionOwner? = null) =
    SessionInfo(id, "/p/$id", null, 1, 0, exited, running, activity, owner)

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
  fun aConversationHeldByTheEditorIsReadOnlyOnThePhone() {
    val editor = inChat("a").copy(sessions = listOf(session("a", owner = SessionOwner.Editor)))
    assertTrue(editor.chatIsReadOnly())
    val phone = inChat("a").copy(sessions = listOf(session("a", owner = SessionOwner.Phone)))
    assertFalse(phone.chatIsReadOnly())
  }

  @Test
  fun anOlderBridgeWithoutOwnerLeavesTheChatWritable() {
    val older = UiState(sessions = listOf(session("a")), currentSession = "a")
    assertNull(older.sessions.single().owner)
    assertFalse(older.chatIsReadOnly())
    assertEquals(older, older.applyServer(ServerMessage.Attached("a", 10, 1, gap = false)))
  }

  @Test
  fun attachOwnerMarksTheConversationWithoutLosingOtherSessions() {
    val listed = UiState(sessions = listOf(session("a"), session("b")), currentSession = "a")
    val editor = listed.applyServer(ServerMessage.Attached("a", 10, 1, gap = false, owner = SessionOwner.Editor))
    assertTrue(editor.chatIsReadOnly())
    assertEquals(SessionOwner.Editor, editor.sessions.first { it.sessionId == "a" }.owner)
    assertNull(editor.sessions.first { it.sessionId == "b" }.owner)

    val phone = editor.applyServer(ServerMessage.Attached("a", 11, 1, gap = false, owner = SessionOwner.Phone))
    assertFalse(phone.chatIsReadOnly())
    assertEquals(SessionOwner.Phone, phone.sessions.first { it.sessionId == "a" }.owner)

    // An older answer without owner does not erase what the list already said.
    val kept = editor.applyServer(ServerMessage.Attached("a", 12, 1, gap = false))
    assertEquals(SessionOwner.Editor, kept.sessions.first { it.sessionId == "a" }.owner)
  }

  @Test
  fun sessionListAndUpdatesCarryTheOwnerToTheOpenChat() {
    val open = UiState(currentSession = "a")
    val listed = open.applyServer(ServerMessage.Sessions(listOf(session("a", owner = SessionOwner.Editor))))
    assertTrue(listed.chatIsReadOnly())
    val switched = listed.applyServer(ServerMessage.SessionUpdated(session("a", owner = SessionOwner.Phone)))
    assertFalse(switched.chatIsReadOnly())
  }

  @Test
  fun aNewEditorOwnedSessionOpensReadOnly() {
    val state = UiState(resumeRequested = true).applyServer(ServerMessage.SessionCreated(session("s1", owner = SessionOwner.Editor)))
    assertEquals("s1", state.currentSession)
    assertTrue(state.chat.loadingHistory)
    assertTrue(state.chatIsReadOnly())
  }

  @Test
  fun noOpenChatIsNeverReadOnly() {
    assertFalse(UiState(sessions = listOf(session("a", owner = SessionOwner.Editor))).chatIsReadOnly())
  }

  @Test
  fun aStateAnswerOfAnotherChatNeverClearsTheHint() {
    val hinted = inChat("s1").copy(providerHint = ProviderHint.OpenedOnPc)
    val other = hinted.applyServer(reply("state:s2", """{"model":{"id":"m","name":"M","provider":"nan"}}""").let { ServerMessage.Response("s2", "state:s2", it.response) })
    assertEquals(ProviderHint.OpenedOnPc, other.providerHint)
  }
}
