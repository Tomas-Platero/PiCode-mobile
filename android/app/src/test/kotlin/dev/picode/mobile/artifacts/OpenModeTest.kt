package dev.picode.mobile.artifacts

import dev.picode.mobile.protocol.ArtifactFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenModeTest {
  private val file = ArtifactFile("0123456789abcdef01234567", "a.png", "image/png", 3, byteArrayOf(1, 2, 3))

  @Test
  fun tappingACardAsksForTheFileToBeOpenedByTheDefaultApp() {
    val s = ArtifactsState(error = "old").requesting("id", OpenMode.Default)
    assertEquals("id", s.opening)
    assertEquals(OpenMode.Default, s.mode)
    assertNull(s.error)
    assertFalse(s.showViewer) // the list stays; the file goes to another app
  }

  @Test
  fun viewHereShowsTheViewerAtOnce() {
    assertTrue(ArtifactsState().requesting("id", OpenMode.Here).showViewer)
  }

  @Test
  fun onceAnotherAppTookTheFileWeAreBackOnTheList() {
    val s = ArtifactsState(opened = file, mode = OpenMode.Default).launched()
    assertNull(s.opened)
    assertNull(s.opening)
    assertFalse(s.showViewer)
  }

  @Test
  fun whenNoAppCanOpenItTheViewerAppearsWithAClearMessage() {
    val s = ArtifactsState(opened = file, mode = OpenMode.Default).noAppFound()
    assertTrue(s.showViewer)
    assertEquals("No app on this phone can open this kind of file.", s.notice)
    assertEquals(file, s.opened)
  }

  @Test
  fun aNewRequestClearsTheOldNotice() {
    assertNull(ArtifactsState(notice = "x").requesting("id", OpenMode.Default).notice)
  }

  @Test
  fun closingTheViewerResetsEverythingAboutTheFile() {
    val s = ArtifactsState(opened = file, mode = OpenMode.Here, notice = "x").closed()
    assertNull(s.opened); assertNull(s.opening); assertNull(s.notice)
    assertEquals(OpenMode.Default, s.mode)
  }

  @Test
  fun onlyKindsTheAppCanLikelyShowOfferViewHere() {
    assertTrue(ArtifactKind.Image.viewableHere)
    assertTrue(ArtifactKind.Pdf.viewableHere)
    assertTrue(ArtifactKind.Document.viewableHere)
    assertTrue(ArtifactKind.Sheet.viewableHere)
    assertFalse(ArtifactKind.Page.viewableHere)
    assertFalse(ArtifactKind.Video.viewableHere)
    assertFalse(ArtifactKind.Audio.viewableHere)
  }
}
