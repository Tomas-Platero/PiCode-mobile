package dev.picode.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PiCodeDarkScheme =
  darkColorScheme(
    primary = PiCodeColors.Primary,
    onPrimary = Color.White,
    primaryContainer = PiCodeColors.PrimaryHover,
    onPrimaryContainer = Color.White,
    secondary = PiCodeColors.Accent,
    onSecondary = Color.White,
    tertiary = PiCodeColors.MarkAccent,
    background = PiCodeColors.Background,
    onBackground = PiCodeColors.Foreground,
    surface = PiCodeColors.Background,
    onSurface = PiCodeColors.Foreground,
    surfaceVariant = PiCodeColors.Surface,
    onSurfaceVariant = PiCodeColors.Muted,
    surfaceContainerLowest = PiCodeColors.ActivityBar,
    surfaceContainerLow = PiCodeColors.Sidebar,
    surfaceContainer = PiCodeColors.Surface,
    surfaceContainerHigh = PiCodeColors.Hover,
    surfaceContainerHighest = PiCodeColors.Selection,
    outline = PiCodeColors.Disabled,
    outlineVariant = PiCodeColors.Border,
    error = PiCodeColors.Danger,
    onError = PiCodeColors.Background,
  )

/** PiCode is dark-first. A light variant (PiCode Light) is a later addition. */
@Composable
fun PiCodeTheme(content: @Composable () -> Unit) {
  MaterialTheme(colorScheme = PiCodeDarkScheme, typography = PiCodeTypography, content = content)
}
