package dev.picode.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import dev.picode.mobile.data.ThemeMode

private fun schemeOf(palette: PiCodePalette, dark: Boolean): ColorScheme {
  fun base() = if (dark) darkColorScheme() else lightColorScheme()
  return base().let { scheme ->
    scheme.copy(
      primary = palette.primary,
      onPrimary = Color.White,
      primaryContainer = palette.primaryHover,
      onPrimaryContainer = Color.White,
      secondary = palette.primary,
      onSecondary = Color.White,
      tertiary = palette.markAccent,
      background = palette.background,
      onBackground = palette.foreground,
      surface = palette.background,
      onSurface = palette.foreground,
      surfaceVariant = palette.surface,
      onSurfaceVariant = palette.muted,
      surfaceContainerLowest = palette.activityBar,
      surfaceContainerLow = palette.sidebar,
      surfaceContainer = palette.surface,
      surfaceContainerHigh = palette.hover,
      surfaceContainerHighest = palette.selection,
      outline = palette.disabled,
      outlineVariant = palette.border,
      error = palette.danger,
      onError = if (dark) palette.background else Color.White,
    )
  }
}

/** PiCode's two looks plus "follow the phone" (System). */
@Composable
fun PiCodeTheme(mode: ThemeMode = ThemeMode.Dark, content: @Composable () -> Unit) {
  val dark = mode.resolveDark(isSystemInDarkTheme())
  val palette = if (dark) PiCodeDarkPalette else PiCodeLightPalette
  PiCodeColors.useLightMode(!dark)
  MaterialTheme(colorScheme = schemeOf(palette, dark), typography = PiCodeTypography, content = content)
}
