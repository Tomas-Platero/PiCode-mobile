package dev.picode.mobile.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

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

/** The "PiCode Dark" palette from the editor's own theme (picode-dark.json). */
internal val PiCodeDarkPalette = PiCodePalette(
  activityBar = Color(0xFF030712),
  background = Color(0xFF050811),
  sidebar = Color(0xFF080C17),
  surface = Color(0xFF0B1020),
  hover = Color(0xFF0F172A),
  border = Color(0xFF111827),
  selection = Color(0xFF1F2937),
  foreground = Color(0xFFF3F4F6),
  muted = Color(0xFF9CA3AF),
  disabled = Color(0xFF6B7280),
  primary = Color(0xFF2563EB),
  primaryHover = Color(0xFF1D4ED8),
  accent = Color(0xFF3B82F6),
  markBody = Color(0xFFC5C5C5),
  markAccent = Color(0xFF3B9BFF),
  added = Color(0xFF73C991),
  warning = Color(0xFFFBBF24),
  danger = Color(0xFFF87171),
  midnightBottom = Color(0xFF070D1B),
  glass = Color(0xFF0B1222),
  glassTranslucent = Color(0xCC0B1222),
  glassStrong = Color(0xF20B1222),
  glassField = Color(0x99050A14),
  glassBorder = Color(0x1AFFFFFF),
  glassBorderStrong = Color(0x2EFFFFFF),
  codePanel = Color(0xFF040812),
  overlaySurface = Color(0x0DFFFFFF),
  skeleton = Color(0x14FFFFFF),
  inlineCode = Color(0xFFBFDBFE),
  dockTop = Color(0xF20B1222),
  dockBottom = Color(0xF2070D1B),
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
  primary = Color(0xFF0284C7),
  primaryHover = Color(0xFF0369A1),
  accent = Color(0xFF0284C7),
  markBody = Color(0xFF94A3B8),
  markAccent = Color(0xFF0284C7),
  added = Color(0xFF16A34A),
  warning = Color(0xFFD97706),
  danger = Color(0xFFDC2626),
  midnightBottom = Color(0xFFF1F5F9),
  glass = Color(0xFFFFFFFF),
  glassTranslucent = Color(0xF2FFFFFF),
  glassStrong = Color(0xF7FFFFFF),
  glassField = Color(0xFFF1F5F9),
  glassBorder = Color(0x140F172A),
  glassBorderStrong = Color(0x260F172A),
  codePanel = Color(0xFFFFFFFF),
  overlaySurface = Color(0x0D0F172A),
  skeleton = Color(0x140F172A),
  inlineCode = Color(0xFF0369A1),
  dockTop = Color(0xF2FFFFFF),
  dockBottom = Color(0xF2F8FAFC),
  userBubbleStart = Color(0xFF0284C7),
  userBubbleEnd = Color(0xFF0369A1),
  thinkingText = Color(0xFFB45309),
  warningSoft = Color(0x1FF59E0B),
  dangerSoft = Color(0x1FDC2626),
)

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
