package dev.picode.mobile.chat

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnsTest {
  private fun user(key: String, text: String = "do $key") = UserMessage(key, text)
  private fun answer(key: String, text: String = "text $key", thinking: String = "", images: List<ChatImage> = emptyList()) =
    AssistantMessage(key, text, thinking, streaming = false, images = images)
  private fun tool(key: String, name: String = "bash", args: String = key, status: ToolStatus = ToolStatus.Done, ms: Long? = null) =
    ToolCall("t:$key", key, name, args, status, null, ms)
  private fun shape(rows: List<DisplayRow>) = rows.map {
    when (it) {
      is DisplayRow.One -> it.item.key
      is DisplayRow.Tools -> "tools(" + it.tools.joinToString(",") { tool -> tool.toolCallId } + ")"
      is DisplayRow.Work -> "work(" + it.items.joinToString(",") { item -> item.key } + ")"
    }
  }

  // ---- folding ----

  @Test
  fun aFinishedTurnFoldsItsWorkAndKeepsTheQuestionAndTheAnswer() {
    val items = listOf(user("u"), answer("a1"), tool("1"), tool("2"), answer("a2"))
    assertEquals(listOf("u", "work(a1,t:1,t:2)", "a2"), shape(displayRows(items, foldLatest = true)))
  }

  @Test
  fun theLatestTurnStaysOpenWhileItRunsButEarlierOnesFold() {
    val items = listOf(user("u1"), tool("1"), answer("a1"), user("u2"), tool("2"), tool("3"), answer("a2"))
    assertEquals(listOf("u1", "work(t:1)", "a1", "u2", "tools(2,3)", "a2"), shape(displayRows(items, foldLatest = false)))
  }

  @Test
  fun aTurnWithoutToolsOrWithoutAnAnswerIsLeftAsItIs() {
    assertEquals(listOf("u", "a1", "a2"), shape(displayRows(listOf(user("u"), answer("a1"), answer("a2")), foldLatest = true)))
    assertEquals(listOf("u", "tools(1,2)"), shape(displayRows(listOf(user("u"), tool("1"), tool("2")), foldLatest = true)))
    val onlyThought = listOf(user("u"), tool("1"), answer("a", text = "", thinking = "hm"))
    assertEquals(listOf("u", "t:1", "a"), shape(displayRows(onlyThought, foldLatest = true)))
  }

  @Test
  fun toolsAfterTheLastAnswerStayInSight() {
    val items = listOf(user("u"), tool("1"), answer("a"), tool("2"))
    assertEquals(listOf("u", "work(t:1)", "a", "t:2"), shape(displayRows(items, foldLatest = true)))
  }

  @Test
  fun noticesAndPicturesAreNeverHidden() {
    val notice = Notice("n", "The model returned an error.", NoticeLevel.Error)
    val picture = answer("p", images = listOf(ChatImage("x", "image/png")))
    val items = listOf(user("u"), tool("1"), notice, picture, tool("2"), answer("a"))
    assertEquals(listOf("u", "work(t:1,t:2)", "n", "p", "a"), shape(displayRows(items, foldLatest = true)))
  }

  @Test
  fun theReasoningBehindTheAnswerMovesIntoTheFold() {
    val rows = displayRows(listOf(user("u"), tool("1"), answer("a", thinking = "why")), foldLatest = true)
    val work = rows[1] as DisplayRow.Work
    assertEquals("why", (work.items.last() as AssistantMessage).thinking)
    val shown = (rows[2] as DisplayRow.One).item as AssistantMessage
    assertEquals("", shown.thinking)
    assertEquals("text a", shown.text)
  }

  @Test
  fun rowKeysAreUnique() {
    val items = listOf(user("u1"), tool("1"), answer("a1", thinking = "x"), user("u2"), tool("2"), tool("3"), answer("a2"))
    for (fold in listOf(true, false)) {
      val keys = displayRows(items, fold).map { it.key }
      assertEquals(keys, keys.distinct())
    }
  }

  // ---- summary ----

  @Test
  fun theSummaryCountsEachKindOnceInOrderOfAppearance() {
    val tools = listOf(
      tool("1", "read", "a.kt"), tool("2", "read", "b.kt"), tool("3", "bash"), tool("4", "edit", "a.kt"),
      tool("5", "write", "c.kt"), tool("6", "grep"), tool("7", "ls"), tool("8", "web_search"),
    )
    assertEquals(
      listOf(ToolKind.Read to 2, ToolKind.Ran to 1, ToolKind.Edited to 2, ToolKind.Searched to 2, ToolKind.Other to 1),
      summarizeTools(tools),
    )
  }

  @Test
  fun touchingTheSameFileTwiceCountsAsOneFile() {
    val tools = listOf(tool("1", "read", "a.kt"), tool("2", "read", "a.kt"), tool("3", "edit", "a.kt"), tool("4", "edit", "a.kt"))
    assertEquals(listOf(ToolKind.Read to 1, ToolKind.Edited to 1), summarizeTools(tools))
  }

  @Test
  fun durationsReadLikeAPersonWouldSayThem() {
    assertEquals("158 ms", durationText(158, Locale.US))
    assertEquals("4.2 s", durationText(4_210, Locale.US))
    assertEquals("4,2 s", durationText(4_210, Locale.forLanguageTag("es")))
    assertEquals("17 s", durationText(17_400, Locale.US))
    assertEquals("1 min", durationText(59_900, Locale.US))
    assertEquals("2 min 5 s", durationText(125_000, Locale.US))
  }

  // ---- resend ----

  @Test
  fun askingAgainFromAnAnswerFindsTheQuestionThatLedToIt() {
    val items = listOf(user("u1", "first"), answer("a1"), user("u2", "second"), tool("1"), answer("a2"))
    assertEquals("first", promptBefore(items, "a1"))
    assertEquals("second", promptBefore(items, "a2"))
  }

  @Test
  fun thereIsNothingToAskAgainWithoutAWrittenQuestion() {
    assertNull(promptBefore(listOf(answer("a")), "a"))
    assertNull(promptBefore(listOf(user("u1", "old"), answer("a1"), user("u2", ""), answer("a2")), "a2"))
    assertNull(promptBefore(listOf(user("u")), "missing"))
    assertTrue(displayRows(emptyList(), foldLatest = true).isEmpty())
  }
}
