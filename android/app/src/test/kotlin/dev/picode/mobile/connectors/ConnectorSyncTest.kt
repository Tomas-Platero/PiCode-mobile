package dev.picode.mobile.connectors

import dev.picode.mobile.ProviderHint
import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.chat.parseUserFiles
import dev.picode.mobile.chat.AttachedIssue
import dev.picode.mobile.clearSessionExtras
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.parseServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.withLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectorSyncTest {
  private val issue = Issue(IssueSource.Github, "me/app#12", "Crash", "me/app", null, emptyList(), false)
  private fun from(text: String) = parseServerMessage(text)!!
  private fun chat() = UiState(sessions = listOf(SessionInfo("a", "/p/a", null, 1, 0, false, false, 0, null, false)), currentSession = "a", authed = true)

  @Test
  fun connectorsAreReadAndBadRowsSkipped() {
    val m = from("""{"type":"connectors","id":"connectors:1","available":true,"items":[{"id":"sentry","name":"Sentry","kind":"app","state":"connected","brand":"sentry","toolPrefixes":["mcp__sentry__",7,""]},{"name":"no id"},{"id":"jira","name":"Jira issues","kind":"issues","state":"signedOut"},{"id":"x","name":"X","kind":"app","state":"later"}]}""")
    val state = UiState(connectors = ConnectorsState(loading = true)).applyServer(m).connectors
    assertFalse(state.loading)
    assertEquals(listOf("sentry", "jira", "x"), state.items!!.map { it.id })
    assertEquals(listOf("mcp__sentry__"), state.items[0].toolPrefixes)
    assertEquals(ConnectorKind.Issues, state.items[1].kind)
    assertEquals(ConnectorStatus.Unavailable, state.items[2].state)
  }

  @Test
  fun anOlderPiCodeIsNotAnErrorBanner() {
    val state = UiState(connectors = ConnectorsState(loading = true)).applyServer(from("""{"type":"error","id":"connectors:1","message":"unknown message type: get_connectors"}"""))
    assertNull(state.error)
    assertTrue(state.connectors.unsupported)
    assertFalse(state.connectors.loading)
  }

  @Test
  fun aBridgeWithoutAPiCodeWindowSaysSo() {
    val state = UiState().applyServer(from("""{"type":"connectors","id":"connectors:1","available":false,"items":[]}""")).connectors
    assertFalse(state.available)
  }

  @Test
  fun openingOnThePcSaysWhetherItWorked() {
    assertEquals(ProviderHint.OpenedOnPc, UiState().applyServer(ServerMessage.HostActionResult("open_connectors", true)).connectors.hint)
    assertEquals(ProviderHint.DoItOnPc, UiState().applyServer(ServerMessage.HostActionResult("open_connectors", false)).connectors.hint)
    val refused = UiState().applyServer(from("""{"type":"error","id":"open_connectors","message":"unknown host action"}"""))
    assertEquals(ProviderHint.DoItOnPc, refused.connectors.hint)
    assertNull(refused.error)
    // the provider notice keeps its own hint
    assertNull(UiState().applyServer(ServerMessage.HostActionResult("open_connectors", true)).providerHint)
    assertEquals(ProviderHint.OpenedOnPc, UiState().applyServer(ServerMessage.HostActionResult("open_providers", true)).providerHint)
  }

  @Test
  fun onlyTheAnswerToTheLastIssueRequestCounts() {
    val asking = UiState(issuePicker = IssuePicker(IssueSource.Github, "issues:2"))
    val answer = """"source":"github","state":"ok","stale":false,"items":[{"key":"me/app#12","title":"Crash","project":"me/app","updatedAt":"2026-12-20T10:00:00Z","labels":["bug"],"external":true},{"title":"no key"}]}"""
    assertEquals(asking, asking.applyServer(from("""{"type":"issues","id":"issues:1",$answer""")))
    val picker = asking.applyServer(from("""{"type":"issues","id":"issues:2",$answer""")).issuePicker!!
    assertFalse(picker.loading)
    assertEquals(IssuesStatus.Ok, picker.status)
    assertEquals(listOf("me/app#12"), picker.items.map { it.key })
    assertEquals(1797760800000L, picker.items[0].updatedAt)
    assertTrue(picker.items[0].external)
  }

  @Test
  fun aFailedIssueListStaysInItsSheet() {
    val state = UiState(issuePicker = IssuePicker(IssueSource.Jira, "issues:1")).applyServer(from("""{"type":"error","id":"issues:1","message":"boom"}"""))
    assertNull(state.error)
    assertEquals(IssuesStatus.Failed, state.issuePicker!!.status)
    assertEquals(IssuesStatus.Failed, IssuesStatus.fromWire("somethingNew"))
    assertEquals(IssuesStatus.NotPro, IssuesStatus.fromWire("notPro"))
  }

  @Test
  fun aFolderWithoutARepositoryAndAClosedPiCodeAreNotAccountProblems() {
    assertEquals(IssuesStatus.NoRepository, IssuesStatus.fromWire("noRepository"))
    assertEquals(IssuesStatus.NoWindow, IssuesStatus.fromWire("noWindow"))
    assertFalse(IssuesStatus.NoRepository.fixedOnPc)
    assertFalse(IssuesStatus.NoWindow.fixedOnPc)
  }

  @Test
  fun aPromptWhoseIssueCouldNotBeReadComesBackToTheComposer() {
    val sent = chat().copy(issuePrompt = IssuePrompt("prompt:a", "fix it", listOf(issue), emptyList()))
    val refused = """{"type":"response","sessionId":"a","id":"prompt:a","response":{"type":"response","success":false,"error":"That issue could not be read."}}"""
    val error = """{"type":"error","id":"prompt:a","message":"That issue could not be read."}"""
    for (frame in listOf(refused, error)) {
      val state = sent.applyServer(from(frame))
      assertEquals("fix it", state.enhancedDraft)
      assertEquals(listOf(issue), state.attachedIssues)
      assertEquals("That issue could not be read.", state.error)
      assertNull(state.issuePrompt)
    }
    val fine = sent.applyServer(from("""{"type":"response","sessionId":"a","id":"prompt:a","response":{"type":"response","success":true}}"""))
    assertNull(fine.issuePrompt)
    assertNull(fine.enhancedDraft)
  }

  @Test
  fun aLinkLostWhileThePcReadsTheIssuesGivesTheMessageBack() {
    val sent = chat().copy(issuePrompt = IssuePrompt("prompt:a", "fix it", listOf(issue), emptyList()))
    for (link in listOf(LinkState.Disconnected, LinkState.Connecting)) {
      val state = sent.withLink(link)
      assertFalse(state.authed)
      assertEquals("fix it", state.enhancedDraft)
      assertEquals(listOf(issue), state.attachedIssues)
      assertNull(state.issuePrompt)
    }
    assertNull(chat().withLink(LinkState.Disconnected).enhancedDraft)
  }

  @Test
  fun issuesBelongToOneChatAndConnectorsToThePc() {
    val state = chat().copy(attachedIssues = listOf(issue), issuePicker = IssuePicker(IssueSource.Jira, "issues:1"), connectors = ConnectorsState(items = emptyList())).clearSessionExtras()
    assertTrue(state.attachedIssues.isEmpty())
    assertNull(state.issuePicker)
    assertEquals(emptyList<Connector>(), state.connectors.items)
  }

  @Test
  fun thePhoneSendsOnlyTheIssueKey() {
    val command = Json.parseToJsonElement(ClientMessages.prompt("a", "fix", id = "prompt:a", issues = listOf(issue))).jsonObject["command"]!!.jsonObject
    assertEquals("""[{"source":"github","key":"me/app#12"}]""", command["issues"].toString())
    val plain = Json.parseToJsonElement(ClientMessages.prompt("a", "fix")).jsonObject["command"]!!.jsonObject
    assertFalse("issues" in plain)
  }

  @Test
  fun theChatFoldsIssueBlocksIntoChips() {
    val raw = "fix it\n\n[File attached: a.txt]\nPath on this computer: /tmp/a.txt\n\n[Issue attached: me/app#12] Crash [iOS]\nframe\n---\nbody\n[End of issue me/app#12]\n\n[Issue attached: P-1] Two\nx\n[End of issue P-1]"
    val parsed = parseUserFiles(raw)
    assertEquals("fix it", parsed.text)
    assertEquals(listOf(AttachedIssue("me/app#12", "Crash [iOS]"), AttachedIssue("P-1", "Two")), parsed.issues)
    assertEquals(1, parsed.files.size)
    // an unfinished block is somebody's own text, not ours
    assertEquals("see\n\n[Issue attached: P-1] Two", parseUserFiles("see\n\n[Issue attached: P-1] Two").text)
  }
}
