package dev.picode.mobile.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.data.WidgetTone
import dev.picode.mobile.launcher.widgetColors
import dev.picode.mobile.ui.theme.PiCodeColors
import dev.picode.mobile.ui.theme.WidgetPreviewWallpaper
import dev.picode.mobile.ui.theme.widgetSurface
import kotlin.math.roundToInt

private const val STEP = 10

/** The look shared by all the home screen widgets, with a preview that changes at once. */
@Composable
internal fun WidgetLookSettings(look: WidgetLook, onLook: (WidgetLook) -> Unit) {
  val dark = look.mode.resolveDark(isSystemInDarkTheme())
  // Following the phone means two looks: show both.
  val previews = if (look.mode == ThemeMode.System) listOf(false, true) else listOf(dark)
  Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(WidgetPreviewWallpaper)).padding(14.dp)
      .clearAndSetSemantics {},
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    for (night in previews) WidgetPreview(look, night, Modifier.weight(1f))
  }

  CardDivider()
  Label(stringResource(R.string.settings_theme))
  ThemeOptions(look.mode) { onLook(look.copy(mode = it)) }

  CardDivider()
  Label(stringResource(R.string.settings_widgets_color))
  Row(Modifier.fillMaxWidth().padding(top = 6.dp).selectableGroup()) {
    for (tone in WidgetTone.entries) {
      ToneOption(tone, previews, selected = tone == look.tone, onClick = { onLook(look.copy(tone = tone)) }, modifier = Modifier.weight(1f))
    }
  }

  CardDivider()
  val title = stringResource(R.string.settings_widgets_transparency)
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Label(title)
    Text("${look.transparency} %", color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyLarge)
  }
  Slider(
    value = look.transparency.toFloat(),
    onValueChange = { onLook(look.copy(transparency = (it / STEP).roundToInt() * STEP)) },
    valueRange = 0f..100f,
    steps = 100 / STEP - 1,
    colors = SliderDefaults.colors(
      thumbColor = PiCodeColors.Primary,
      activeTrackColor = PiCodeColors.Primary,
      activeTickColor = Color.Transparent,
      inactiveTrackColor = PiCodeColors.GlassBorderStrong,
      inactiveTickColor = Color.Transparent,
    ),
    modifier = Modifier.semantics { contentDescription = title },
  )
  Note(stringResource(R.string.settings_widgets_hint))
}

@Composable
private fun Label(text: String) =
  Text(text, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)

@Composable
private fun ToneOption(tone: WidgetTone, nights: List<Boolean>, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val name = toneLabel(tone)
  Box(
    modifier.height(48.dp).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick)
      .semantics { contentDescription = name },
    contentAlignment = Alignment.Center,
  ) {
    if (selected) Box(Modifier.size(42.dp).border(2.dp, PiCodeColors.Accent, CircleShape))
    Row(Modifier.size(32.dp).clip(CircleShape).border(1.dp, PiCodeColors.Muted.copy(alpha = 0.6f), CircleShape)) {
      for (night in nights) Box(Modifier.weight(1f).fillMaxHeight().background(widgetSurface(tone, night)))
    }
  }
}

@Composable
private fun toneLabel(tone: WidgetTone): String = when (tone) {
  WidgetTone.PiCode -> "PiCode"
  WidgetTone.Black -> stringResource(R.string.tone_black)
  WidgetTone.Blue -> stringResource(R.string.tone_blue)
  WidgetTone.Green -> stringResource(R.string.tone_green)
  WidgetTone.Purple -> stringResource(R.string.tone_purple)
  WidgetTone.Red -> stringResource(R.string.tone_red)
  WidgetTone.Amber -> stringResource(R.string.tone_amber)
}

@Composable
private fun WidgetPreview(look: WidgetLook, dark: Boolean, modifier: Modifier = Modifier) {
  val colors = widgetColors(look, dark)
  Column(
    modifier.clip(RoundedCornerShape(18.dp)).background(colors.surface.copy(alpha = look.surfaceAlpha / 255f)).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Image(painterResource(if (dark) R.drawable.widget_mark else R.drawable.widget_mark_light), null, Modifier.size(20.dp))
      Text(stringResource(R.string.nav_sessions), color = colors.foreground, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    PreviewRow("PiCode", stringResource(R.string.session_waiting), colors.foreground, colors.warning)
    PreviewRow("PiCode Mobile", stringResource(R.string.session_working), colors.foreground, colors.accent)
  }
}

@Composable
private fun PreviewRow(title: String, detail: String, foreground: Color, status: Color) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(status))
    Column {
      Text(title, color = foreground, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(detail, color = status, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}
