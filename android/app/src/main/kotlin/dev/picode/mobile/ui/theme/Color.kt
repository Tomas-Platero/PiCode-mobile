package dev.picode.mobile.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The "PiCode Dark" palette, taken from the editor's own theme
 * (extensions/theme-defaults/themes/picode-dark.json) so the phone matches the desktop.
 */
object PiCodeColors {
  val ActivityBar = Color(0xFF030712) // activityBar / statusBar / titleBar
  val Background = Color(0xFF050811) // editor.background
  val Sidebar = Color(0xFF080C17) // sideBar.background, tabs
  val Surface = Color(0xFF0B1020) // editorWidget / input / button.secondary
  val Hover = Color(0xFF0F172A) // list.hoverBackground
  val Border = Color(0xFF111827) // widget.border
  val Selection = Color(0xFF1F2937) // list.activeSelectionBackground

  val Foreground = Color(0xFFF3F4F6)
  val Muted = Color(0xFF9CA3AF) // descriptionForeground
  val Disabled = Color(0xFF6B7280)

  val Primary = Color(0xFF2563EB) // button.background, focusBorder
  val PrimaryHover = Color(0xFF1D4ED8)
  val Accent = Color(0xFF3B82F6) // links, active tab, cursor

  /** The mark's own colours (media/picode.svg and the greeting animation). */
  val MarkBody = Color(0xFFC5C5C5)
  val MarkAccent = Color(0xFF3B9BFF)

  val Added = Color(0xFF73C991) // gitDecoration.addedResourceForeground
  val Warning = Color(0xFFFBBF24) // usage above 80 %; amber reads on the dark surfaces
  val Danger = Color(0xFFF87171) // not defined by the PiCode theme; chosen to read on its dark surfaces
}
