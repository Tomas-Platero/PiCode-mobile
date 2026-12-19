package dev.picode.mobile

import dev.picode.mobile.artifacts.ArtifactKind
import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.artifacts.launched
import dev.picode.mobile.artifacts.requesting
import dev.picode.mobile.artifacts.shareFailed
import dev.picode.mobile.protocol.ArtifactFile
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.protocol.ServerMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtifactsStateTest {
  private val id = "0123456789abcdef01234567"
  private fun item(i: String = id) = ArtifactItem(i, "a.png", ArtifactKind.Image, 10, 1, "s", "p")

  @Test
  fun theListFillsTheStateAndStopsLoading() {
    val ui = UiState(artifacts = ArtifactsState(loading = true)).applyServer(ServerMessage.Artifacts(null, listOf(item())))
    assertEquals(listOf(id), ui.artifacts.items!!.map { it.id })
    assertEquals(false, ui.artifacts.loading)
  }

  @Test
  fun theFileThatWasAskedForOpens() {
    val file = ArtifactFile(id, "a.png", "image/png", 3, byteArrayOf(1, 2, 3))
    val ui = UiState(artifacts = ArtifactsState(opening = id)).applyServer(ServerMessage.ArtifactOpened(file))
    assertEquals(file, ui.artifacts.opened)
    assertNull(ui.artifacts.opening)
  }

  @Test
  fun aFileNobodyAskedForIsIgnored() {
    val file = ArtifactFile(id, "a.png", "image/png", 3, byteArrayOf(1, 2, 3))
    val ui = UiState(artifacts = ArtifactsState(opening = "other")).applyServer(ServerMessage.ArtifactOpened(file))
    assertNull(ui.artifacts.opened)
    assertEquals("other", ui.artifacts.opening)
  }

  @Test
  fun anErrorWhileOpeningShowsInTheViewerNotAsAScreenWideError() {
    val ui = UiState(artifacts = ArtifactsState(opening = id)).applyServer(ServerMessage.Error(null, "that file is too large to open on the phone"))
    assertEquals("That file is too large to open on the phone.", ui.artifacts.error)
    assertNull(ui.artifacts.opening)
    assertNull(ui.error)
  }

  @Test
  fun anErrorWhileLoadingTheListShowsOnTheListScreen() {
    val ui = UiState(artifacts = ArtifactsState(loading = true)).applyServer(ServerMessage.Error(null, "boom"))
    assertEquals(false, ui.artifacts.loading)
    assertTrue(ui.artifacts.error != null)
  }

  @Test
  fun otherErrorsStillReachTheScreenWideError() {
    val ui = UiState().applyServer(ServerMessage.Error(null, "nope"))
    assertEquals("nope", ui.error)
  }

  @Test
  fun sharingFetchesTheFileWithoutOpeningTheViewer() {
    val requested = ArtifactsState().requesting(id, OpenMode.Share)
    assertEquals(OpenMode.Share, requested.mode)
    assertFalse(requested.showViewer)

    val file = ArtifactFile(id, "a.png", "image/png", 3, byteArrayOf(1, 2, 3))
    val shared = requested.copy(opening = null, opened = file).launched()
    assertEquals(OpenMode.Default, shared.mode)
    assertNull(shared.opened)
    assertNull(shared.opening)
  }

  @Test
  fun aMissingShareAppLeavesAWarningOnTheList() {
    val failed = ArtifactsState().requesting(id, OpenMode.Share).shareFailed()
    assertEquals(OpenMode.Default, failed.mode)
    assertNull(failed.opening)
    assertNull(failed.opened)
    assertEquals("No app on this phone can take this file.", failed.error)
  }
}
