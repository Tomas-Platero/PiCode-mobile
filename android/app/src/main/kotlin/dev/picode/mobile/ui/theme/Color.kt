package dev.picode.mobile.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.picode.mobile.data.WidgetTone

internal class PiCodePalette(
  val activityBar: Color,
  val background: Color,
  val sidebar: Color,
  val surface: Color,
  val hover: Color,
  val border: Color,
  val selection: Color,
  val foreground: Color,
  val muted: Color,
  val disabled: Color,
  val primary: Color,
  val primaryHover: Color,
  val accent: Color,
  val markBody: Color,
  val markAccent: Color,
  val added: Color,
  val warning: Color,
  val danger: Color,
  val midnightBottom: Color,
  val glass: Color,
  val glassTranslucent: Color,
  val glassStrong: Color,
  val glassField: Color,
  val glassBorder: Color,
  val glassBorderStrong: Color,
  val codePanel: Color,
  val overlaySurface: Color,
  val skeleton: Color,
  val inlineCode: Color,
  val dockTop: Color,
  val dockBottom: Color,
  val userBubbleStart: Color,
  val userBubbleEnd: Color,
  val thinkingText: Color,
  val warningSoft: Color,
  val dangerSoft: Color,
)

/** The "PiCode Dark" palette: midnight base, elevated surfaces and a sober cobalt accent. */
internal val PiCodeDarkPalette = PiCodePalette(
  activityBar = Color(0xFF05080F),
  background = Color(0xFF070B12),
  sidebar = Color(0xFF0A101B),
  surface = Color(0xFF0E1522),
  hover = Color(0xFF121C2D),
  border = Color(0xFF1B273B),
  selection = Color(0xFF1F2B41),
  foreground = Color(0xFFF1F5F9),
  muted = Color(0xFF94A3B8),
  disabled = Color(0xFF64748B),
  primary = Color(0xFF2563EB),
  primaryHover = Color(0xFF1D4ED8),
  accent = Color(0xFF3B9BFF), // the mark's blue: readable as text and icons, where the button cobalt is not
  markBody = Color(0xFFC9CDD6),
  markAccent = Color(0xFF3B9BFF),
  added = Color(0xFF73C991),
  warning = Color(0xFFFBBF24),
  danger = Color(0xFFF87171),
  midnightBottom = Color(0xFF070B12),
  glass = Color(0xFF0E1522),
  glassTranslucent = Color(0xF2101826),
  glassStrong = Color(0xFF0E1522),
  glassField = Color(0xFF0A101B),
  glassBorder = Color(0xFF1B273B),
  glassBorderStrong = Color(0xFF2A3A55),
  codePanel = Color(0xFF0A0F1A),
  overlaySurface = Color(0xFF121B2A),
  skeleton = Color(0xFF141F31),
  inlineCode = Color(0xFFBFDBFE),
  dockTop = Color(0xFF0E1522),
  dockBottom = Color(0xFF0B111C),
  userBubbleStart = Color(0xFF1D4ED8),
  userBubbleEnd = Color(0xFF1E3A8A),
  thinkingText = Color(0xFFFDE68A),
  warningSoft = Color(0x24FBBF24),
  dangerSoft = Color(0x24F87171),
)

/** The "PiCode Light" palette from the editor's own theme (picode-light.json), with the glass tokens derived from it. */
internal val PiCodeLightPalette = PiCodePalette(
  activityBar = Color(0xFFE2E8F0),
  background = Color(0xFFF8FAFC),
  sidebar = Color(0xFFF1F5F9),
  surface = Color(0xFFFFFFFF),
  hover = Color(0xFFEEF2F6),
  border = Color(0xFFE2E8F0),
  selection = Color(0xFFE2E8F0),
  foreground = Color(0xFF0F172A),
  muted = Color(0xFF475569),
  disabled = Color(0xFF64748B),
  primary = Color(0xFF2563EB),
  primaryHover = Color(0xFF1D4ED8),
  accent = Color(0xFF2563EB),
  markBody = Color(0xFF5B6B82),
  markAccent = Color(0xFF1D4ED8),
  added = Color(0xFF15803D),
  warning = Color(0xFFB45309),
  danger = Color(0xFFDC2626),
  midnightBottom = Color(0xFFF1F5F9),
  glass = Color(0xFFFFFFFF),
  glassTranslucent = Color(0xF2FFFFFF),
  glassStrong = Color(0xF7FFFFFF),
  glassField = Color(0xFFF1F5F9),
  glassBorder = Color(0xFFD7E0EC),
  glassBorderStrong = Color(0xFFB6C4D6),
  codePanel = Color(0xFFF8FAFC),
  overlaySurface = Color(0xFFF1F5F9),
  skeleton = Color(0xFFE2E8F0),
  inlineCode = Color(0xFF075985),
  dockTop = Color(0xF2FFFFFF),
  dockBottom = Color(0xF2F8FAFC),
  userBubbleStart = Color(0xFF0284C7),
  userBubbleEnd = Color(0xFF0369A1),
  thinkingText = Color(0xFFB45309),
  warningSoft = Color(0x1FF59E0B),
  dangerSoft = Color(0x1FDC2626),
)

/** Backgrounds to choose from for the home screen widgets, dark and light. */
internal fun widgetSurface(tone: WidgetTone, dark: Boolean): Color = when (tone) {
  WidgetTone.PiCode -> if (dark) PiCodeDarkPalette.surface else PiCodeLightPalette.surface
  WidgetTone.Black -> if (dark) Color(0xFF000000) else Color(0xFFE7E9EC)
  WidgetTone.Blue -> if (dark) Color(0xFF0F2A52) else Color(0xFFDBEAFE)
  WidgetTone.Green -> if (dark) Color(0xFF0D3326) else Color(0xFFDCFCE7)
  WidgetTone.Purple -> if (dark) Color(0xFF2A1B4D) else Color(0xFFEDE9FE)
  WidgetTone.Red -> if (dark) Color(0xFF42161F) else Color(0xFFFFE4E6)
  WidgetTone.Amber -> if (dark) Color(0xFF3A2A0A) else Color(0xFFFEF3C7)
}

/** Stands for the wallpaper behind the preview of a widget. */
internal val WidgetPreviewWallpaper = listOf(Color(0xFF9DB8E8), Color(0xFF4A66A8), Color(0xFF1B2440))

/** The light warning, darker so it reads on the tinted widget backgrounds. */
internal val WidgetWarningLight = Color(0xFF92400E)

/**
 * The app's colour tokens. They follow the active theme through snapshot state, so every
 * existing `PiCodeColors.X` read (including inside Canvas/DrawScope) picks up a theme change.
 */
object PiCodeColors {
  private var light by mutableStateOf(false)
  internal fun useLightMode(lightMode: Boolean) {
    if (light != lightMode) light = lightMode
  }

  private val palette: PiCodePalette
    get() = if (light) PiCodeLightPalette else PiCodeDarkPalette

  val ActivityBar: Color get() = palette.activityBar
  val Background: Color get() = palette.background
  val Sidebar: Color get() = palette.sidebar
  val Surface: Color get() = palette.surface
  val Hover: Color get() = palette.hover
  val Border: Color get() = palette.border
  val Selection: Color get() = palette.selection

  val Foreground: Color get() = palette.foreground
  val Muted: Color get() = palette.muted
  val Disabled: Color get() = palette.disabled

  val Primary: Color get() = palette.primary
  val PrimaryHover: Color get() = palette.primaryHover
  val Accent: Color get() = palette.accent

  val MarkBody: Color get() = palette.markBody
  val MarkAccent: Color get() = palette.markAccent

  val Added: Color get() = palette.added
  val Warning: Color get() = palette.warning
  val Danger: Color get() = palette.danger

  val MidnightBottom: Color get() = palette.midnightBottom
  val Glass: Color get() = palette.glass
  val GlassTranslucent: Color get() = palette.glassTranslucent
  val GlassStrong: Color get() = palette.glassStrong
  val GlassField: Color get() = palette.glassField
  val GlassBorder: Color get() = palette.glassBorder
  val GlassBorderStrong: Color get() = palette.glassBorderStrong
  val CodePanel: Color get() = palette.codePanel
  val OverlaySurface: Color get() = palette.overlaySurface
  val Skeleton: Color get() = palette.skeleton
  val InlineCode: Color get() = palette.inlineCode
  val DockTop: Color get() = palette.dockTop
  val DockBottom: Color get() = palette.dockBottom
  val UserBubbleStart: Color get() = palette.userBubbleStart
  val UserBubbleEnd: Color get() = palette.userBubbleEnd
  val ThinkingText: Color get() = palette.thinkingText
  val WarningSoft: Color get() = palette.warningSoft
  val DangerSoft: Color get() = palette.dangerSoft
}
