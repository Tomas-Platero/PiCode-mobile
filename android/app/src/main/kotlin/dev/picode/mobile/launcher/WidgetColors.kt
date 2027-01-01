package dev.picode.mobile.launcher

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.ui.theme.PiCodeDarkPalette
import dev.picode.mobile.ui.theme.PiCodeLightPalette
import dev.picode.mobile.ui.theme.WidgetWarningLight
import dev.picode.mobile.ui.theme.widgetSurface

/** The colours of a widget, which the launcher and the preview in Settings share. */
internal data class WidgetColors(
  val surface: Color,
  val foreground: Color,
  val muted: Color,
  val accent: Color,
  val warning: Color,
  /** Behind the icons. */
  val raised: Color,
  /** The dot of a chat that is doing nothing. */
  val idle: Color,
)

/** From here on the wallpaper shows through enough for grey text to get lost in it. */
private const val SEE_THROUGH = 20

internal fun widgetColors(look: WidgetLook, dark: Boolean): WidgetColors {
  val palette = if (dark) PiCodeDarkPalette else PiCodeLightPalette
  val surface = widgetSurface(look.tone, dark)
  val seeThrough = look.transparency >= SEE_THROUGH
  return WidgetColors(
    surface = surface,
    foreground = palette.foreground,
    muted = if (seeThrough) palette.foreground else palette.muted,
    // The app's light accents are made for white and fall short on a tinted background.
    accent = if (dark) palette.accent else palette.primaryHover,
    warning = if (dark) palette.warning else WidgetWarningLight,
    raised = lerp(surface, palette.foreground, 0.12f),
    idle = lerp(surface, palette.foreground, if (seeThrough) 0.7f else 0.3f),
  )
}
