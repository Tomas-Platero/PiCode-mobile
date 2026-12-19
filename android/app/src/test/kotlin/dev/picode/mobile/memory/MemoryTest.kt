package dev.picode.mobile.memory

import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.nav.Section
import dev.picode.mobile.nav.section
import dev.picode.mobile.nav.showsBottomBar
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.parseServerMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryTest {
  private val ready = MemorySummary(true, 7, listOf(MemoryProject("demo-app", 5), MemoryProject("site", 2)))
  private val item = MemoryItem(42, "Use WSS only", "decision", "demo-app", 1_700_000_000_000, "The bridge never speaks plain WS")
  private val detail = MemoryDetail(42, "Use WSS only", "decision", "demo-app", 1_700_000_000_000, 1_690_000_000_000, "# Why\n\nBecause.", false)
  private fun state(s: MemoryState = MemoryState()) = s

  // ---- protocol: the three questions ----

  @Test
  fun theSummaryIsParsedBiggestProjectFirst() {
    val m = parseServerMessage("""{"type":"memory","state":"ready","total":7,"projects":[{"name":"demo-app","memories":5},{"name":"site","memories":2}]}""") as ServerMessage.MemoryOverview
    assertEquals(ready, m.summary)
  }

  @Test
  fun aStoppedEngineIsNotAnEmptyOne() {
    val m = parseServerMessage("""{"type":"memory","state":"stopped"}""") as ServerMessage.MemoryOverview
    assertFalse(m.summary.ready)
    assertEquals(0, m.summary.total)
  }

  @Test
  fun anUnknownStateIsIgnored() {
    assertNull(parseServerMessage("""{"type":"memory","state":"weird"}"""))
  }

  @Test
  fun aListIsParsedWithOptionalPreviews() {
    val m = parseServerMessage("""{"type":"memories","project":"demo-app","query":null,"available":true,"items":[{"id":42,"title":"Use WSS only","kind":"decision","project":"demo-app","updatedAt":1700000000000,"preview":"The bridge never speaks plain WS"},{"id":43,"title":"No preview","kind":"bugfix","project":"demo-app","updatedAt":1}]}""") as ServerMessage.MemoryList
    assertEquals("demo-app", m.project)
    assertNull(m.query)
    assertTrue(m.available)
    assertEquals(listOf(item, MemoryItem(43, "No preview", "bugfix", "demo-app", 1, null)), m.items)
  }

  @Test
  fun anItemWithoutAnIdOrTitleIsSkipped() {
    val m = parseServerMessage("""{"type":"memories","project":null,"query":"x","available":true,"items":[{"title":"no id","kind":"k","project":"p","updatedAt":1},{"id":1,"kind":"k","project":"p","updatedAt":1},{"id":2,"title":"ok","kind":"k","project":"p","updatedAt":1}]}""") as ServerMessage.MemoryList
    assertEquals(listOf(2L), m.items.map { it.id })
  }

  @Test
  fun aSingleMemoryIsParsed() {
    val m = parseServerMessage("""{"type":"memory_item","id":42,"title":"Use WSS only","kind":"decision","project":"demo-app","updatedAt":1700000000000,"createdAt":1690000000000,"content":"# Why\n\nBecause.","truncated":false}""") as ServerMessage.MemoryOpened
    assertEquals(detail, m.memory)
  }

  @Test
  fun aMemoryWithoutContentIsNotShown() {
    assertNull(parseServerMessage("""{"type":"memory_item","id":42,"title":"t","kind":"k","project":"p","updatedAt":1,"createdAt":1,"truncated":false}"""))
  }

  @Test
  fun theRequestsAreExactlyTheThreeQuestions() {
    assertEquals("""{"type":"get_memory"}""", ClientMessages.getMemory())
    assertEquals("""{"type":"list_memories"}""", ClientMessages.listMemories())
    assertEquals("""{"type":"list_memories","project":"demo-app"}""", ClientMessages.listMemories(project = "demo-app"))
    assertEquals("""{"type":"list_memories","project":"a","query":"wss"}""", ClientMessages.listMemories("a", "wss"))
    assertEquals("""{"type":"get_memory_item","id":42}""", ClientMessages.getMemoryItem(42))
  }

  // ---- state ----

  @Test
  fun readySummaryPicksTheBiggestProjectToShowSomethingAtOnce() {
    val s = MemoryState().withSummary(ready)
    assertEquals("demo-app", s.project)
    assertTrue(s.loading)
  }

  @Test
  fun aStoppedSummaryShowsNoList() {
    val s = MemoryState().withSummary(MemorySummary(false, 0, emptyList()))
    assertTrue(s.stopped)
    assertFalse(s.loading)
  }

  @Test
  fun aRefreshKeepsTheProjectTheUserPicked() {
    val s = MemoryState(summary = ready, project = "site").withSummary(ready)
    assertEquals("site", s.project)
  }

  @Test
  fun tappingTheSelectedProjectAgainClearsIt() {
    val s = MemoryState(summary = ready, project = "site", items = listOf(item)).choosing("site")
    assertNull(s.project)
    assertNull(s.items)
    assertFalse(s.loading) // nothing to ask without a project or a search
  }

  @Test
  fun choosingAProjectAsksForItsLatest() {
    val s = MemoryState(summary = ready).choosing("site")
    assertEquals("site", s.project)
    assertTrue(s.loading)
  }

  @Test
  fun searchingTrimsAndAsksEvenWithoutAProject() {
    val s = MemoryState(summary = ready).searching("  wss ")
    assertEquals("wss", s.query)
    assertTrue(s.loading)
  }

  @Test
  fun anEmptySearchWithoutAProjectAsksNothing() {
    val s = MemoryState(summary = ready, query = "x").searching("  ")
    assertEquals("", s.query)
    assertFalse(s.loading)
  }

  @Test
  fun aListForWhatIsOnScreenIsShown() {
    val s = MemoryState(summary = ready, project = "demo-app", loading = true).withList("demo-app", null, true, listOf(item))
    assertEquals(listOf(item), s.items)
    assertFalse(s.loading)
  }

  @Test
  fun aLateListForAnOldQuestionIsIgnored() {
    val s = MemoryState(summary = ready, project = "site", loading = true).withList("demo-app", null, true, listOf(item))
    assertNull(s.items)
    assertTrue(s.loading)
  }

  @Test
  fun anEngineThatTurnedOffMidWayIsShownAsStopped() {
    val s = MemoryState(summary = ready, project = "demo-app", loading = true).withList("demo-app", null, false, emptyList())
    assertTrue(s.stopped)
  }

  @Test
  fun openingShowsTheDetailAndTheAnswerOnlyFitsItsOwnRequest() {
    val s = MemoryState().requesting(42)
    assertTrue(s.showDetail)
    assertEquals(detail, s.opened(detail).opened)
    assertNull(s.opened(detail.copy(id = 7)).opened)
  }

  @Test
  fun closingTheDetailGoesBackToTheList() {
    val s = MemoryState(items = listOf(item)).requesting(42).opened(detail).closed()
    assertFalse(s.showDetail)
    assertEquals(listOf(item), s.items)
  }

  @Test
  fun aFailedOpenKeepsTheListAndSaysSo() {
    val s = UiState(showMemory = true, memory = MemoryState(items = listOf(item)).requesting(42)).applyServer(ServerMessage.Error(null, "that memory is not available"))
    assertFalse(s.memory.showDetail)
    assertEquals("That memory is not available.", s.memory.error)
    assertEquals(listOf(item), s.memory.items)
  }

  @Test
  fun kindsReadLikeWords() {
    assertEquals("Decision", kindLabel("decision"))
    assertEquals("Bug fix", kindLabel("bugfix"))
    assertEquals("Tool use", kindLabel("tool_use"))
    assertEquals("Note", kindLabel(""))
  }

  // ---- navigation ----

  private val paired = UiState(bridge = PairedBridge("h", 1, "fp", "d", "t"))

  @Test
  fun memoryIsASectionWithABar() {
    assertEquals(Section.Memory, paired.copy(showMemory = true).section)
    assertTrue(paired.copy(showMemory = true).showsBottomBar)
  }

  @Test
  fun theBarStepsAsideWhileAMemoryIsOpen() {
    assertFalse(paired.copy(showMemory = true, memory = MemoryState().requesting(1)).showsBottomBar)
  }

  @Test
  fun syncRulesFeedTheMemoryState() {
    var s = UiState(showMemory = true).applyServer(ServerMessage.MemoryOverview(ready))
    assertEquals(ready, s.memory.summary)
    s = s.applyServer(ServerMessage.MemoryList("demo-app", null, true, listOf(item)))
    assertEquals(listOf(item), s.memory.items)
  }
}
