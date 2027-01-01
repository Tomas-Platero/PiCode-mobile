package dev.picode.mobile.artifacts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactRulesTest {
  @Test
  fun imagesThePhoneCanDrawOpenInTheImageViewer() {
    for (mime in listOf("image/png", "image/jpeg", "image/gif", "image/webp")) assertEquals(mime, ArtifactView.Image, viewFor(mime, "x"))
  }

  @Test
  fun anSvgIsNotABitmapSoItGoesToTheSystem() {
    assertEquals(ArtifactView.External, viewFor("image/svg+xml", "logo.svg"))
  }

  @Test
  fun pdfMarkdownAndPlainTextHaveTheirOwnViewers() {
    assertEquals(ArtifactView.Pdf, viewFor("application/pdf", "a.pdf"))
    assertEquals(ArtifactView.Markdown, viewFor("text/markdown", "notes.md"))
    assertEquals(ArtifactView.Markdown, viewFor("application/octet-stream", "README.markdown"))
    assertEquals(ArtifactView.Text, viewFor("text/plain", "log.txt"))
    assertEquals(ArtifactView.Text, viewFor("text/csv", "data.csv"))
    assertEquals(ArtifactView.Text, viewFor("application/json", "x.json"))
    assertEquals(ArtifactView.Text, viewFor("application/octet-stream", "data.csv"))
  }

  @Test
  fun htmlIsNeverRenderedInsideTheApp() {
    assertEquals(ArtifactView.External, viewFor("text/html", "page.html"))
    assertEquals(ArtifactView.External, viewFor("application/octet-stream", "page.htm"))
  }

  @Test
  fun officeFilesVideoAndAudioGoToTheSystem() {
    for (mime in listOf(
      "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
      "application/vnd.openxmlformats-officedocument.presentationml.presentation",
      "video/mp4", "audio/mpeg", "application/zip",
    )) assertEquals(mime, ArtifactView.External, viewFor(mime, "f"))
  }

  @Test
  fun mimeWinsOverAMisleadingName() {
    assertEquals(ArtifactView.Image, viewFor("image/png", "photo.html"))
  }

  @Test
  fun aFileNameCannotEscapeTheCacheFolder() {
    assertEquals("passwd", safeFileName("../../etc/passwd"))
    assertEquals("a.txt", safeFileName("C:\\Users\\me\\a.txt"))
    assertEquals("file", safeFileName("   "))
    assertEquals("file", safeFileName(".."))
    assertEquals("a_b.txt", safeFileName("a\u0000b.txt"))
    assertTrue(safeFileName("x".repeat(500)).length <= 100)
  }

  @Test
  fun theExtensionSurvivesTruncation() {
    val name = safeFileName("y".repeat(300) + ".pdf")
    assertTrue(name.endsWith(".pdf"))
    assertTrue(name.length <= 100)
  }

  @Test
  fun aProjectIsShownByItsFolderNameNeverItsPath() {
    assertEquals("demo-app", projectLabel("D:\\work\\demo-app"))
    assertEquals("demo-app", projectLabel("/home/me/demo-app/"))
    assertEquals("No project", projectLabel(""))
  }

  @Test
  fun sizesAreHumanReadable() {
    assertEquals("0 B", formatSize(0))
    assertEquals("900 B", formatSize(900))
    assertEquals("1.5 KB", formatSize(1536))
    assertEquals("2.0 MB", formatSize(2L * 1024 * 1024))
    assertEquals("1,5 KB", formatSize(1536, java.util.Locale.GERMANY))
  }

  @Test
  fun unknownKindsFallBackToAGenericFile() {
    assertEquals(ArtifactKind.Image, ArtifactKind.fromWire("image"))
    assertEquals(ArtifactKind.Sheet, ArtifactKind.fromWire("sheet"))
    assertEquals(ArtifactKind.Other, ArtifactKind.fromWire("hologram"))
    assertFalse(ArtifactKind.entries.any { it.label == 0 })
  }

  @Test
  fun projectsAreTheDistinctFoldersOfTheItemsNewestFirst() {
    val items = listOf(item("1", "A", 10), item("2", "B", 30), item("3", "A", 20))
    assertEquals(listOf("B", "A"), projectsOf(items))
  }

  @Test
  fun filteringByProjectKeepsOnlyThatProject() {
    val items = listOf(item("1", "A", 10), item("2", "B", 30))
    assertEquals(listOf("2"), visibleItems(items, "B", null, "").map { it.id })
    assertEquals(listOf("2", "1"), visibleItems(items, null, null, "").map { it.id })
  }

  private fun item(id: String, project: String, createdAt: Long) =
    dev.picode.mobile.protocol.ArtifactItem(id, "n$id", ArtifactKind.Other, 1, createdAt, "s", project)
}
