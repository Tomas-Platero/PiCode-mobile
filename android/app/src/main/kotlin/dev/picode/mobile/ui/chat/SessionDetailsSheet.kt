package dev.picode.mobile.ui.chat

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.chat.SessionStats
import dev.picode.mobile.chat.shortCount
import dev.picode.mobile.ui.sessions.repoOf
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.NumericTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import java.util.Locale

/** What the sheet behind a chat's title needs to know about its session. */
data class SessionDetails(
  val name: String,
  val folder: String,
  val pinned: Boolean,
  /** PiCode holds this chat on the PC: the phone cannot compact it. */
  val heldByPc: Boolean = false,
  /** False when only the PC can rename it. */
  val canRename: Boolean = true,
)

/** Blue while there is room, amber when it fills up, red just before pi has to compact. */
@Composable
internal fun contextColor(percent: Int): Color = when {
  percent >= 90 -> PiCodeColors.Danger
  percent >= 70 -> PiCodeColors.Warning
  else -> PiCodeColors.Accent
}

/** A small ring that fills with the context. */
@Composable
fun ContextRing(percent: Int, size: Dp = 13.dp, modifier: Modifier = Modifier) {
  val color = contextColor(percent)
  val track = PiCodeColors.GlassBorderStrong
  Canvas(modifier.size(size)) {
    val width = this.size.minDimension * 0.18f
    val inset = width / 2
    val area = androidx.compose.ui.geometry.Size(this.size.width - width, this.size.height - width)
    drawArc(track, 0f, 360f, false, Offset(inset, inset), area, style = Stroke(width))
    drawArc(color, -90f, 3.6f * percent, false, Offset(inset, inset), area, style = Stroke(width, cap = StrokeCap.Round))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionDetailsSheet(
  details: SessionDetails,
  stats: SessionStats?,
  /** False while offline or once the session has ended: names and the context live on the PC. */
  enabled: Boolean,
  running: Boolean,
  /** The model and reasoning capsule, which opens its own sheet. */
  model: (@Composable () -> Unit)?,
  onRename: (String) -> Unit,
  onTogglePin: () -> Unit,
  onCompact: () -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(stringResource(R.string.session_details), color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.session_name))
        if (!details.canRename) {
          Text(details.name, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge)
          Text(stringResource(R.string.session_rename_pc), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        } else {
          NameField(details.name, enabled, onRename, unnamed = repoOf(details.folder))
        }
        Text(details.folder, color = PiCodeColors.Muted, style = NumericTextStyle)
      }

      if (model != null) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SectionTitle(stringResource(R.string.controls_model))
          model()
        }
      }

      if (stats != null) ContextBlock(stats, enabled && !running, onCompact.takeUnless { details.heldByPc })

      SheetAction(
        icon = PiGlyph.Pin,
        label = stringResource(if (details.pinned) R.string.session_unpin else R.string.session_pin),
        onClick = onTogglePin,
      )
    }
  }
}

@Composable
internal fun NameField(
  name: String,
  enabled: Boolean,
  onRename: (String) -> Unit,
  /** What the chat is called while it has no name of its own. */
  unnamed: String = "",
) {
  var text by rememberSaveable(name) { mutableStateOf(name) }
  val label = stringResource(R.string.session_name)
  val shape = RoundedCornerShape(12.dp)
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    BasicTextField(
      value = text,
      onValueChange = { text = it.take(200) },
      enabled = enabled,
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = PiCodeColors.Foreground),
      cursorBrush = SolidColor(PiCodeColors.Accent),
      modifier = Modifier.weight(1f).height(46.dp).clip(shape).background(PiCodeColors.GlassField)
        .border(1.dp, PiCodeColors.GlassBorder, shape).padding(horizontal = 12.dp)
        .semantics { contentDescription = label },
      decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) {
        if (text.isEmpty()) Text(unnamed, color = PiCodeColors.Disabled, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        inner()
      } },
    )
    Button(
      onClick = { onRename(text) },
      enabled = enabled && text.isNotBlank() && text.trim() != name,
      shape = shape,
      colors = ButtonDefaults.buttonColors(containerColor = PiCodeColors.Primary, contentColor = Color.White),
      modifier = Modifier.height(46.dp),
    ) { Text(stringResource(R.string.action_save)) }
  }
}

@Composable
private fun ContextBlock(stats: SessionStats, canCompact: Boolean, onCompact: (() -> Unit)?) {
  val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    SectionTitle(stringResource(R.string.context_title))
    val percent = stats.percent
    if (percent == null) {
      Text(stringResource(R.string.context_unknown), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
    } else {
      val used = stats.contextTokens
      val window = stats.contextWindow
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$percent %", color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (used != null && window != null) {
          Text(
            stringResource(R.string.context_used, shortCount(used, locale), shortCount(window, locale)),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.bodySmall,
          )
        }
      }
      val bar = RoundedCornerShape(50)
      Box(Modifier.fillMaxWidth().height(8.dp).clip(bar).background(PiCodeColors.OverlaySurface).clearAndSetSemantics {}) {
        Box(Modifier.fillMaxWidth(percent / 100f).height(8.dp).clip(bar).background(contextColor(percent)))
      }
    }
    if (onCompact != null) {
      OutlinedButton(onClick = onCompact, enabled = canCompact, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.controls_compact), color = if (canCompact) PiCodeColors.Foreground else PiCodeColors.Disabled)
      }
    }
    stats.messages?.let { StatLine(stringResource(R.string.stats_messages), it.toString()) }
    stats.totalTokens?.let { StatLine(stringResource(R.string.stats_tokens), shortCount(it, locale)) }
    // A subscription reports no cost, and "$0" would read as if it had been measured.
    stats.cost?.takeIf { it > 0 }?.let { StatLine(stringResource(R.string.stats_cost), String.format(locale, "$%.2f", it)) }
  }
}

@Composable
private fun StatLine(label: String, value: String) {
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    Text(value, color = PiCodeColors.Foreground, style = NumericTextStyle)
  }
}
