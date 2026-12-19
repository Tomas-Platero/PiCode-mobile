package dev.picode.mobile.nav

import dev.picode.mobile.UiState
import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.data.PairedBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionsTest {
  private val paired = UiState(bridge = PairedBridge("h", 1, "fp", "d", "t"))

  @Test
  fun sessionsIsTheDefaultSection() {
    assertEquals(Section.Sessions, paired.section)
  }

  @Test
  fun theArtifactsFlagSelectsTheArtifactsSection() {
    assertEquals(Section.Artifacts, paired.copy(showArtifacts = true).section)
  }

  @Test
  fun thePerformanceFlagSelectsThePerformanceSection() {
    assertEquals(Section.Performance, paired.copy(showPerformance = true).section)
    assertTrue(paired.copy(showPerformance = true).showsBottomBar)
  }

  @Test
  fun theBarShowsOnTheMainScreens() {
    assertTrue(paired.showsBottomBar)
    assertTrue(paired.copy(showArtifacts = true).showsBottomBar)
  }

  @Test
  fun theBarHidesInsideAChat() {
    assertFalse(paired.copy(currentSession = "s1").showsBottomBar)
  }

  @Test
  fun theBarHidesWhileChoosingAFolder() {
    assertFalse(paired.copy(pickingFolder = true).showsBottomBar)
  }

  @Test
  fun theBarHidesWhileAFileIsShownFullScreen() {
    val here = ArtifactsState(opening = "id", mode = OpenMode.Here)
    assertFalse(paired.copy(showArtifacts = true, artifacts = here).showsBottomBar)
  }

  @Test
  fun theBarStaysWhileAFileGoesToAnotherApp() {
    val other = ArtifactsState(opening = "id", mode = OpenMode.Default)
    assertTrue(paired.copy(showArtifacts = true, artifacts = other).showsBottomBar)
  }

  @Test
  fun theBarNeverShowsBeforePairing() {
    assertFalse(UiState().showsBottomBar)
  }

  @Test
  fun everySectionHasAPlainLabel() {
    assertEquals(listOf("Sessions", "Artifacts", "Performance", "Memory", "Settings"), Section.entries.map { it.name })
  }

  @Test
  fun settingsIsASectionWithTheBarUnderIt() {
    val state = paired.copy(showSettings = true)
    assertEquals(Section.Settings, state.section)
    assertTrue(state.showsBottomBar)
  }

  @Test
  fun pairingAgainTakesTheWholeScreen() {
    assertFalse(paired.copy(showSettings = true, showPair = true).showsBottomBar)
  }
}
