package dev.picode.mobile.launcher

import dev.picode.mobile.UiState
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRulesTest {
  private val question = Approval("q", "confirm", "Run it?", null, emptyList(), null)

  private fun chat(id: String, at: Long = 0, running: Boolean = false, exited: Boolean = false, name: String? = "Chat $id") =
    SessionInfo(id, "D:\\code\\shop", name, createdAt = 1, lastSeq = 0, exited = exited, running = running, lastActivity = at)

  private fun stored(id: String, at: Long) = HistoryItem(id, "/home/me/blog", "Stored $id", at)

  private fun UiState.snapshot(last: String? = null, previous: WidgetSnapshot = WidgetSnapshot()) = widgetSnapshot(last, previous, now = 1_000)

  @Test
  fun whatNeedsThePersonComesFirstThenWhatWorksThenPinsThenTheLatest() {
    val state = UiState(
      sessions = listOf(chat("old", 10), chat("new", 90), chat("busy", 5, running = true), chat("asks", 1, running = true), chat("pin", 2), chat("gone", 99, exited = true)),
      history = listOf(stored("file", 50)),
      waiting = mapOf("asks" to question),
      pins = setOf("pin"),
    )
    val shown = state.snapshot()
    assertEquals(listOf("asks", "busy", "pin", "new", "file", "old"), shown.chats.map { it.id })
    assertEquals(listOf(WidgetStatus.Waiting, WidgetStatus.Working, WidgetStatus.Idle), shown.chats.take(3).map { it.status })
    assertEquals(1, shown.waiting)
    assertEquals(1, shown.working)
  }

  @Test
  fun aStoredConversationThatIsRunningIsNotListedTwice() {
    val state = UiState(sessions = listOf(chat("live", 9)), history = listOf(stored("file", 5)), transcripts = mapOf("live" to "file"))
    val only = state.snapshot().chats.single()
    assertEquals("live", only.id)
    assertEquals("file", only.stored)
  }

  @Test
  fun aChatShowsItsNameAndProjectOrJustTheProject() {
    val (named, nameless) = UiState(sessions = listOf(chat("a", 2), chat("b", 1, name = " "))).snapshot().chats
    assertEquals("Chat a" to "shop", named.title to named.project)
    assertEquals("shop", nameless.title)
  }

  @Test
  fun aNamelessChatKeepsTheTitleOfTheConversationItReopened() {
    val state = UiState(sessions = listOf(chat("live", 9, name = null)), history = listOf(stored("file", 5)), transcripts = mapOf("live" to "file"))
    assertEquals("Stored file", state.snapshot().chats.single().title)
  }

  @Test
  fun whichConversationAChatWritesIsNotForgottenWhenTheAppRestarts() {
    val first = UiState(sessions = listOf(chat("live", 9, name = null)), history = listOf(stored("file", 5)), transcripts = mapOf("live" to "file"))
    val restarted = first.copy(transcripts = emptyMap()).snapshot(previous = first.snapshot())
    assertEquals(first.snapshot().chats, restarted.chats)
  }

  @Test
  fun aWorkingChatDoesNotRedrawTheWidgetOnEveryStep() {
    val before = UiState(sessions = listOf(chat("a", 10, running = true))).snapshot()
    val after = UiState(sessions = listOf(chat("a", 20, running = true))).snapshot()
    assertEquals(before, after)
  }

  @Test
  fun theLastChatIsRememberedOnceItIsNoLongerRunning() {
    val first = UiState(sessions = listOf(chat("live", 9, running = true)), transcripts = mapOf("live" to "file")).snapshot(last = "live")
    assertEquals(WidgetStatus.Working, first.last?.status)
    val later = UiState().snapshot(last = "live", previous = first)
    assertEquals("Chat live", later.last?.title)
    assertEquals(WidgetStatus.Idle, later.last?.status)
    assertEquals("file", later.last?.stored)
    assertNull(UiState().snapshot(last = "other", previous = first).last)
  }

  @Test
  fun aLockedAppTellsTheHomeScreenNothing() {
    val previous = UiState(sessions = listOf(chat("a", 9))).snapshot(last = "a")
    val locked = UiState(appLock = true, sessions = listOf(chat("a", 9, running = true)), history = listOf(stored("f", 1))).snapshot(last = "a", previous = previous)
    assertTrue(locked.locked)
    assertTrue(locked.chats.isEmpty())
    assertEquals(WidgetChat("a", title = "", project = ""), locked.last)
    assertEquals(0, locked.working + locked.waiting)
  }

  @Test
  fun aStateNobodyHasConfirmedForAWhileIsNotShownAsCurrent() {
    val seen = WidgetSnapshot(updatedAt = 1_000_000)
    assertTrue(seen.isFresh(1_000_000 + 9 * 60_000))
    assertFalse(seen.isFresh(1_000_000 + 10 * 60_000))
    assertFalse("clock moved back", seen.isFresh(1_000_000 - 60 * 60_000))
  }

  @Test
  fun aTallerWidgetFitsMoreChats() {
    assertEquals(1, rowsFor(0))
    assertEquals(2, rowsFor(180))
    assertEquals(MAX_WIDGET_CHATS, rowsFor(2_000))
  }

  @Test
  fun everyWidgetStretchesBothWays() {
    for (folder in listOf("xml", "xml-v31")) for (name in listOf("session", "sessions", "status", "shortcuts")) {
      val file = File("src/main/res/$folder/${name}_widget.xml").readText()
      assertTrue("$folder/$name", "android:resizeMode=\"horizontal|vertical\"" in file)
    }
  }

  @Test
  fun theShortcutsTakeTheShapeOfTheWidget() {
    assertEquals(ShortcutGrid(4, 1, labels = true), shortcutGrid(0, 0)) // size not known yet
    assertEquals(ShortcutGrid(4, 1, labels = true), shortcutGrid(320, 90))
    assertEquals(ShortcutGrid(4, 1, labels = false), shortcutGrid(320, 56))
    assertEquals(ShortcutGrid(2, 1, labels = true), shortcutGrid(130, 90)) // the first ones, whole
    assertEquals(ShortcutGrid(2, 2, labels = true), shortcutGrid(160, 190))
    assertEquals(ShortcutGrid(1, 3, labels = true), shortcutGrid(70, 210))
    assertEquals(ShortcutGrid(1, 4, labels = true), shortcutGrid(70, 400))
  }

  @Test
  fun theLastSessionStacksOnceThereIsHeightForIt() {
    assertFalse(stacksLastSession(0))
    assertFalse(stacksLastSession(90))
    assertTrue(stacksLastSession(160))
  }

  @Test
  fun theStatusIsOneLineWhenThereIsNoHeightForMore() {
    assertFalse(statusInOneLine(0))
    assertTrue(statusInOneLine(90))
    assertFalse(statusInOneLine(130))
  }

  @Test
  fun whatIsSavedReadsBackTheSameAndDamageIsIgnored() {
    val snapshot = UiState(sessions = listOf(chat("a", 9, running = true)), history = listOf(stored("f", 1))).snapshot(last = "a").copy(paired = true)
    assertEquals(snapshot, readSnapshot(snapshot.toJson()))
    assertEquals(WidgetSnapshot(), readSnapshot("{broken"))
  }

  @Test
  fun theColoursTheLauncherReadsAreTheOnesOfTheApp() {
    val xml = File("src/main/res/values/colors.xml").readText()
    for ((name, argb) in WIDGET_PREVIEW_COLORS) {
      assertTrue("$name should be $argb", xml.contains("<color name=\"$name\">#%08X</color>".format(argb)))
    }
  }
}
