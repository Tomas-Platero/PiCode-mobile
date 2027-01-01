package dev.picode.mobile.data

import kotlin.math.roundToInt

/** Background colours for the widgets; each has a dark and a light version. */
enum class WidgetTone(val stored: String) {
  PiCode("picode"),
  Black("black"),
  Blue("blue"),
  Green("green"),
  Purple("purple"),
  Red("red"),
  Amber("amber"),
}

/**
 * How every home screen widget looks. It has its own light or dark mode, apart from the app's, because it
 * lives next to the phone's wallpaper. [transparency] goes from 0 (solid) to 100 (only text and buttons).
 */
data class WidgetLook(
  val mode: ThemeMode = ThemeMode.System,
  val tone: WidgetTone = WidgetTone.PiCode,
  val transparency: Int = 0,
) {
  val surfaceAlpha: Int get() = ((100 - transparency) * 255 / 100f).roundToInt()

  companion object {
    fun of(mode: String?, tone: String?, transparency: Int) = WidgetLook(
      mode = ThemeMode.entries.firstOrNull { it.stored == mode } ?: ThemeMode.System,
      tone = WidgetTone.entries.firstOrNull { it.stored == tone } ?: WidgetTone.PiCode,
      transparency = transparency.coerceIn(0, 100),
    )
  }
}
