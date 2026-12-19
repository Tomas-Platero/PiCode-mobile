package dev.picode.mobile.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownTest {
  private fun plain(spans: List<Span>) = spans.joinToString("") { it.text }

  @Test
  fun paragraphsAreSeparatedByBlankLines() {
    val blocks = parseMarkdown("First line\nstill first\n\nSecond")
    assertEquals(2, blocks.size)
    assertEquals("First line still first", plain((blocks[0] as Paragraph).spans))
  }

  @Test
  fun headingsKeepTheirLevel() {
    val heading = parseMarkdown("## Title here").single() as Heading
    assertEquals(2, heading.level)
    assertEquals("Title here", plain(heading.spans))
  }

  @Test
  fun inlineStylesAreRecognised() {
    val spans = (parseMarkdown("a **bold** and *it* and `code` end").single() as Paragraph).spans
    assertTrue(spans.any { it.text == "bold" && it.bold })
    assertTrue(spans.any { it.text == "it" && it.italic })
    assertTrue(spans.any { it.text == "code" && it.code })
    assertEquals("a bold and it and code end", plain(spans))
  }

  @Test
  fun codeFencesKeepLanguageAndContentVerbatim() {
    val code = parseMarkdown("```kotlin\nval x = *1*\n  indented\n```").single() as CodeBlock
    assertEquals("kotlin", code.language)
    assertEquals("val x = *1*\n  indented", code.code)
    assertTrue(code.closed)
  }

  @Test
  fun anUnclosedFenceWhileStreamingIsAlreadyACodeBlock() {
    val blocks = parseMarkdown("Here:\n```sh\nnpm te")
    val code = blocks.last() as CodeBlock
    assertEquals("npm te", code.code)
    assertFalse(code.closed)
  }

  @Test
  fun unclosedInlineMarkersStayLiteralInsteadOfSwallowingTheText() {
    assertEquals("half **bold", plain((parseMarkdown("half **bold").single() as Paragraph).spans))
    assertEquals("a `tick", plain((parseMarkdown("a `tick").single() as Paragraph).spans))
  }

  @Test
  fun listsAreGroupedAndOrderedFlagged() {
    val bullets = parseMarkdown("- one\n- two\n* three").single() as ListBlock
    assertFalse(bullets.ordered)
    assertEquals(listOf("one", "two", "three"), bullets.items.map { plain(it) })
    val numbered = parseMarkdown("1. a\n2. b").single() as ListBlock
    assertTrue(numbered.ordered)
    assertEquals(2, numbered.items.size)
  }

  @Test
  fun quotesAndRules() {
    assertEquals("careful", plain((parseMarkdown("> careful").single() as Quote).spans))
    assertTrue(parseMarkdown("---").single() is Rule)
  }

  @Test
  fun httpLinksBecomeLinkSpans() {
    val spans = (parseMarkdown("see [docs](https://example.com/a?b=1) now").single() as Paragraph).spans
    val link = spans.single { it.link != null }
    assertEquals("docs", link.text)
    assertEquals("https://example.com/a?b=1", link.link)
  }

  @Test
  fun dangerousLinkSchemesAreNeverClickable() {
    for (url in listOf("javascript:alert(1)", "intent://x#Intent;end", "file:///etc/passwd", "content://x", "data:text/html,x")) {
      val spans = (parseMarkdown("[click]($url)").single() as Paragraph).spans
      assertNull("$url must not be a link", spans.firstOrNull { it.link != null }?.link)
    }
  }

  @Test
  fun emptyInputGivesNoBlocksAndOddInputNeverThrows() {
    assertTrue(parseMarkdown("").isEmpty())
    for (s in listOf("**", "`", "[", "[]()", "```", "- ", "#", "> ", "1.", "_", "***x***")) parseMarkdown(s)
  }

  @Test
  fun snakeCaseIdentifiersAreNotItalicised() {
    assertEquals("use my_var_name here", plain((parseMarkdown("use my_var_name here").single() as Paragraph).spans))
    assertTrue((parseMarkdown("use my_var_name here").single() as Paragraph).spans.none { it.italic })
  }

  // ---- tables ----

  private fun cell(spans: List<Span>) = plain(spans)

  @Test
  fun aPipeTableBecomesATableBlock() {
    val table = parseMarkdown("| Item | State |\n|---|---|\n| Tunnel | ok |\n| Phone | **paired** |").single() as TableBlock
    assertEquals(listOf("Item", "State"), table.header.map(::cell))
    assertEquals(2, table.rows.size)
    assertEquals(listOf("Tunnel", "ok"), table.rows[0].map(::cell))
    assertTrue(table.rows[1][1].single().bold)
  }

  @Test
  fun aTableWithoutOuterPipesWorksToo() {
    val table = parseMarkdown("a | b\n--- | ---\n1 | 2").single() as TableBlock
    assertEquals(listOf("a", "b"), table.header.map(::cell))
    assertEquals(listOf("1", "2"), table.rows.single().map(::cell))
  }

  @Test
  fun columnAlignmentComesFromTheColons() {
    val table = parseMarkdown("| a | b | c | d |\n|:--|:-:|--:|---|\n| 1 | 2 | 3 | 4 |").single() as TableBlock
    assertEquals(listOf(ColumnAlign.Start, ColumnAlign.Center, ColumnAlign.End, ColumnAlign.Start), table.align)
  }

  @Test
  fun shortAndLongRowsAreFittedToTheHeader() {
    val table = parseMarkdown("| a | b |\n|---|---|\n| only |\n| 1 | 2 | 3 |").single() as TableBlock
    assertEquals(listOf("only", ""), table.rows[0].map(::cell))
    assertEquals(listOf("1", "2"), table.rows[1].map(::cell))
  }

  @Test
  fun anEscapedPipeStaysInsideItsCell() {
    val table = parseMarkdown("| a | b |\n|---|---|\n| x \\| y | z |").single() as TableBlock
    assertEquals(listOf("x | y", "z"), table.rows.single().map(::cell))
  }

  @Test
  fun aTableEndsAtABlankLineAndTextAroundItSurvives() {
    val blocks = parseMarkdown("Before\n| a | b |\n|---|---|\n| 1 | 2 |\n\nAfter")
    assertEquals(3, blocks.size)
    assertTrue(blocks[0] is Paragraph)
    assertTrue(blocks[1] is TableBlock)
    assertEquals("After", plain((blocks[2] as Paragraph).spans))
  }

  @Test
  fun aHalfReceivedTableIsStillATableNotNoise() {
    val table = parseMarkdown("| a | b |\n|---|---|").single() as TableBlock
    assertEquals(0, table.rows.size)
  }

  @Test
  fun aLoneLineWithPipesIsJustAParagraph() {
    val blocks = parseMarkdown("use a | b to pipe")
    assertTrue(blocks.single() is Paragraph)
  }

  @Test
  fun aHeaderWithoutADelimiterRowIsNotATable() {
    assertTrue(parseMarkdown("| a | b |\n| 1 | 2 |").none { it is TableBlock })
  }
}
