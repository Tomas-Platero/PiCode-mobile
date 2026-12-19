package dev.picode.mobile.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
  @Test
  fun motionNeedsBothTheSwitchAndTheSystem() {
    assertTrue(motionAllowed(playful = true, systemScale = 1f))
    assertFalse(motionAllowed(playful = false, systemScale = 1f))
    assertFalse(motionAllowed(playful = true, systemScale = 0f))
  }

  @Test
  fun aCycleRepeatsAndGoesThroughItsStops() {
    val stops = arrayOf(0f to 0f, 0.5f to 10f, 1f to 0f)
    assertEquals(0f, cycle(0, 1000, 7f, *stops), 0.001f)
    assertEquals(10f, cycle(500, 1000, 7f, *stops), 0.001f)
    assertEquals(5f, cycle(250, 1000, 7f, *stops), 0.001f)
    assertEquals(10f, cycle(2500, 1000, 7f, *stops), 0.001f)
  }

  @Test
  fun aStillSceneShowsItsRestingValue() {
    assertEquals(7f, cycle(null, 1000, 7f, 0f to 0f, 1f to 1f), 0.001f)
  }
}
