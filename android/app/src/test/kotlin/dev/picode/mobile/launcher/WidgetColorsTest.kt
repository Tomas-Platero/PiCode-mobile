package dev.picode.mobile.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.data.WidgetTone
import dev.picode.mobile.ui.theme.PiCodeDarkPalette
import dev.picode.mobile.ui.theme.PiCodeLightPalette
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetColorsTest {
  private fun contrast(a: Color, b: Color): Double {
    val (high, low) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (high + 0.05) / (low + 0.05)
  }

  @Test
  fun everyTextReadsOnEveryBackground() {
    for (tone in WidgetTone.entries) for (dark in listOf(true, false)) {
      val colors = widgetColors(WidgetLook(tone = tone), dark)
      for ((name, text) in listOf("title" to colors.foreground, "detail" to colors.muted, "working" to colors.accent, "waiting" to colors.warning)) {
        val ratio = contrast(text, colors.surface)
        assertTrue("$tone dark=$dark $name: $ratio", ratio >= 4.5)
      }
      assertTrue("$tone dark=$dark icon", contrast(colors.foreground, colors.raised) >= 4.5)
    }
  }

  /** Before Android 12 a widget with a settings page would open it before being added, so only the v31 files name one. */
  @Test
  fun theNewerWidgetFilesOnlyAddTheEditButton() {
    for (name in listOf("session", "sessions", "status", "shortcuts")) {
      val (old, new) = listOf("xml", "xml-v31").map { File("src/main/res/$it/${name}_widget.xml").readText() }
      val edit = listOf("    android:configure=\"dev.picode.mobile.MainActivity\"\n", "\n    android:widgetFeatures=\"reconfigurable|configuration_optional\"")
      assertTrue(name, edit.all { it in new })
      assertEquals(name, old, edit.fold(new) { text, line -> text.replace(line, "") })
    }
  }

  @Test
  fun everyToneHasItsOwnNightAndDayBackground() {
    val night = WidgetTone.entries.map { widgetColors(WidgetLook(tone = it), dark = true).surface }
    val day = WidgetTone.entries.map { widgetColors(WidgetLook(tone = it), dark = false).surface }
    assertEquals(night.size, night.toSet().size)
    assertEquals(day.size, day.toSet().size)
    assertTrue(night.all { it.luminance() < 0.05 })
    assertTrue(day.all { it.luminance() > 0.7 })
    assertEquals(PiCodeDarkPalette.surface, night.first())
    assertEquals(PiCodeLightPalette.surface, day.first())
  }

  @Test
  fun transparencyOnlyClearsTheBackground() {
    assertEquals(listOf(255, 128, 0), listOf(0, 50, 100).map { WidgetLook(transparency = it).surfaceAlpha })
    val clear = widgetColors(WidgetLook(transparency = 100), dark = true)
    assertEquals(1f, clear.foreground.alpha)
    assertEquals(1f, clear.raised.alpha)
  }

  @Test
  fun overTheWallpaperTheSecondLineIsAsStrongAsTheFirst() {
    val solid = widgetColors(WidgetLook(transparency = 10), dark = true)
    val clear = widgetColors(WidgetLook(transparency = 20), dark = true)
    assertEquals(PiCodeDarkPalette.muted, solid.muted)
    assertEquals(clear.foreground, clear.muted)
  }

  @Test
  fun whatIsSavedIsReadBackAndDamageFallsBackToTheDefault() {
    assertEquals(WidgetLook(ThemeMode.System, WidgetTone.PiCode, 0), WidgetLook.of(null, null, 0))
    assertEquals(WidgetLook(ThemeMode.Light, WidgetTone.Green, 30), WidgetLook.of("light", "green", 30))
    assertEquals(WidgetLook(ThemeMode.System, WidgetTone.PiCode, 100), WidgetLook.of("?", "?", 900))
    assertEquals(0, WidgetLook.of(null, null, -5).transparency)
  }
}
