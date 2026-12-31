package dev.picode.mobile.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** WCAG AA for small text: 4.5 to 1. */
class ContrastTest {
  private fun ratio(a: Color, b: Color): Float {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05f) / (dark + 0.05f)
  }

  @Test
  fun accentTextIsReadableOnEveryPlainSurface() {
    for ((name, palette) in listOf("dark" to PiCodeDarkPalette, "light" to PiCodeLightPalette)) {
      val surfaces = listOf(palette.background, palette.surface, palette.sidebar, palette.codePanel, palette.overlaySurface)
      surfaces.forEachIndexed { i, surface ->
        val found = ratio(palette.accent, surface)
        assertTrue("$name surface $i: $found", found >= 4.5f)
      }
    }
  }

  @Test
  fun whiteIsReadableOnFilledButtons() {
    for (palette in listOf(PiCodeDarkPalette, PiCodeLightPalette)) assertTrue(ratio(Color.White, palette.primary) >= 4.5f)
  }
}
