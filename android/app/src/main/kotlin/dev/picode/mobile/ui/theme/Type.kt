package dev.picode.mobile.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

val PiCodeTypography = Typography()

/** Code, diffs, tool output and terminal text. Tabular figures keep changing numbers aligned. */
val CodeTextStyle =
  TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp, fontFeatureSettings = "tnum")

/** Paths, clocks and metrics: monospaced with tabular figures, smaller than terminal text. */
val NumericTextStyle =
  TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp, fontFeatureSettings = "tnum")
