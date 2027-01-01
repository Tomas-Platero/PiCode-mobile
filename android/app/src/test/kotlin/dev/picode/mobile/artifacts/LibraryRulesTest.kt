package dev.picode.mobile.artifacts

import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.ui.components.PiGlyph
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRulesTest {
  private val zone = ZoneId.of("Europe/Madrid")
  private val now = ZonedDateTime.of(2026, 5, 20, 9, 0, 0, 0, zone)
  private fun at(daysAgo: Long, hour: Int = 9) = now.minusDays(daysAgo).withHour(hour).toInstant().toEpochMilli()

  private fun item(name: String, kind: ArtifactKind = ArtifactKind.Document, project: String = "D:\\dev\\PiCode", session: String = "", at: Long = 1) =
    ArtifactItem(name, name, kind, 1, at, session, project)

  private fun names(items: List<ArtifactItem>) = items.map { it.name }

  @Test
  fun searchLooksAtTheNameTheSessionAndTheProjectFolder() {
    val items = listOf(item("report.pdf", at = 3), item("a.md", session = "Revisión del informe", at = 2), item("b.md", project = "D:\\dev\\Web", at = 1))
    assertEquals(listOf("report.pdf"), names(visibleItems(items, null, null, "REPORT")))
    assertEquals(listOf("a.md"), names(visibleItems(items, null, null, "revision informe"))) // no accents, any order
    assertEquals(listOf("b.md"), names(visibleItems(items, null, null, "web")))
    assertEquals(emptyList<String>(), names(visibleItems(items, null, null, "dev"))) // the rest of the path is never shown, so never matched
    assertEquals(3, visibleItems(items, null, null, "  ").size)
  }

  @Test
  fun projectKindAndSearchAddUpNewestFirst() {
    val items = listOf(
      item("old.pdf", ArtifactKind.Pdf, "A", at = 1), item("new.pdf", ArtifactKind.Pdf, "A", at = 9),
      item("other.pdf", ArtifactKind.Pdf, "B", at = 5), item("new.md", project = "A", at = 7),
    )
    assertEquals(listOf("new.pdf", "old.pdf"), names(visibleItems(items, "A", ArtifactKind.Pdf, "")))
    assertEquals(listOf("new.pdf"), names(visibleItems(items, "A", ArtifactKind.Pdf, "new")))
  }

  @Test
  fun kindsAreCountedMostCommonFirst() {
    val items = listOf(item("a", ArtifactKind.Image), item("b"), item("c"))
    assertEquals(listOf(ArtifactKind.Document to 2, ArtifactKind.Image to 1), kindCounts(items))
  }

  @Test
  fun filesAreGroupedByCalendarDayNotByHours() {
    val items = listOf(
      item("early", at = at(0, 1)), item("last night", at = at(1, 23)), item("week", at = at(6)),
      item("month", at = at(7)), item("old", at = at(30)), item("unknown", at = 0),
    )
    val groups = groupByAge(items, now.toInstant().toEpochMilli(), zone)
    assertEquals(
      listOf(
        AgeGroup.Today to listOf("early"), AgeGroup.Yesterday to listOf("last night"), AgeGroup.Week to listOf("week"),
        AgeGroup.Month to listOf("month"), AgeGroup.Older to listOf("old", "unknown"),
      ),
      groups.map { it.first to names(it.second) },
    )
  }

  @Test
  fun aFileFromAClockAheadOfThePhoneIsFromToday() {
    assertEquals(listOf(AgeGroup.Today), groupByAge(listOf(item("x", at = at(-2))), now.toInstant().toEpochMilli(), zone).map { it.first })
  }

  @Test
  fun viewHereIsOnlyOfferedForFilesTheAppCanReallyShow() {
    for (name in listOf("a.png", "a.JPG", "a.webp", "a.pdf", "a.md", "a.txt", "a.csv")) assertTrue(name, canViewHere(name))
    for (name in listOf("a.docx", "a.xlsx", "a.pptx", "a.svg", "a.html", "a.mp4", "a.mp3", "a")) assertFalse(name, canViewHere(name))
  }

  @Test
  fun everyTypeOfFileHasItsOwnIcon() {
    assertEquals(PiGlyph.Markdown, fileGlyph("README.md", ArtifactKind.Document))
    assertEquals(PiGlyph.Markdown, fileGlyph("x.MARKDOWN", ArtifactKind.Document))
    assertEquals(PiGlyph.Word, fileGlyph("letter.docx", ArtifactKind.Document))
    assertEquals(PiGlyph.File, fileGlyph("notes.txt", ArtifactKind.Document))
    val icons = ArtifactKind.entries.map { fileGlyph("x", it) }
    assertEquals(icons.size, icons.toSet().size)
  }

  @Test
  fun choosingAProjectDropsATypeItDoesNotHave() {
    val state = ArtifactsState(items = listOf(item("a.pdf", ArtifactKind.Pdf, "A"), item("b.md", project = "B")), kind = ArtifactKind.Pdf)
    assertEquals(ArtifactKind.Pdf, state.inProject("A").kind)
    assertNull(state.inProject("B").kind)
    assertEquals("B", state.inProject("B").project)
  }

  @Test
  fun aNewListKeepsTheFiltersThatStillMeanSomething() {
    val before = UiState(artifacts = ArtifactsState(loading = true, project = "A", kind = ArtifactKind.Pdf))
    val kept = before.applyServer(ServerMessage.Artifacts(null, listOf(item("a.pdf", ArtifactKind.Pdf, "A")))).artifacts
    assertEquals("A", kept.project); assertEquals(ArtifactKind.Pdf, kept.kind)
    val gone = before.applyServer(ServerMessage.Artifacts(null, listOf(item("b.md", project = "B")))).artifacts
    assertNull(gone.project); assertNull(gone.kind)
    assertFalse(gone.loading)
  }
}
