package dev.picode.mobile.ui.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.R
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.SlashCommand
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.PiCodeColors

/** Floating slash-command suggestions shown just above the dock. */
@Composable
fun SlashSuggestions(items: List<SlashCommand>, onPick: (SlashCommand) -> Unit, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier.fillMaxWidth().shadow(16.dp, shape, clip = false).clip(shape)
      .background(PiCodeColors.GlassStrong).border(1.dp, PiCodeColors.GlassBorder, shape).padding(6.dp),
  ) {
    items.forEach { command ->
      Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onPick(command) }
          .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          Modifier.size(28.dp).clip(RoundedCornerShape(9.dp)).background(PiCodeColors.Accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) { Text("/", color = PiCodeColors.Accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(command.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (command.description.isNotBlank()) {
            Text(command.description, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }
  }
}

/** Compact pill/tile used for connection, error and voice notices. */
@Composable
fun GlassNotice(
  text: String,
  icon: String,
  container: Color,
  content: Color,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    modifier.clip(shape).background(container).border(1.dp, PiCodeColors.GlassBorder, shape)
      .padding(horizontal = 12.dp, vertical = 9.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(icon, style = MaterialTheme.typography.bodyMedium)
    Text(text, style = MaterialTheme.typography.bodySmall, color = content, modifier = Modifier.weight(1f))
  }
}

/**
 * The single floating dock at the bottom of the chat: context pills, pending attachments, the growing
 * text field and the row of round actions plus the gradient send / stop button.
 */
@Composable
fun ComposerDock(
  draft: String,
  onDraft: (String) -> Unit,
  running: Boolean,
  inputEnabled: Boolean,
  canSend: Boolean,
  attachments: List<PendingAttachment>,
  onRemoveAttachment: (String) -> Unit,
  controls: Controls?,
  planMode: Boolean,
  onTogglePlan: () -> Unit,
  onOpenModels: () -> Unit,
  onSetModel: (ModelOption) -> Unit,
  onSetThinking: (String) -> Unit,
  onCompact: () -> Unit,
  enhancePending: Boolean,
  voiceListening: Boolean,
  onPickImage: () -> Unit,
  onPickFile: () -> Unit,
  onEnhance: () -> Unit,
  onSchedule: () -> Unit,
  onVoice: () -> Unit,
  onSend: () -> Unit,
  onAbort: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val motion = rememberMotionAllowed()
  var focused by remember { mutableStateOf(false) }
  val active = focused || draft.isNotBlank() || attachments.isNotEmpty()
  val borderColor by animateColorAsState(
    targetValue = if (active) PiCodeColors.Accent.copy(alpha = 0.72f) else PiCodeColors.GlassBorder,
    animationSpec = if (motion) tween(180) else snap(),
    label = "dockBorder",
  )
  val shape = RoundedCornerShape(28.dp)

  Column(
    modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp).shadow(18.dp, shape, clip = false)
      .clip(shape)
      .background(Brush.verticalGradient(listOf(PiCodeColors.DockTop, PiCodeColors.DockBottom)))
      .border(1.dp, borderColor, shape)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (controls != null && controls.noProvider != true) {
      ControlsBar(
        controls = controls,
        enabled = inputEnabled,
        planMode = planMode,
        onTogglePlan = onTogglePlan,
        onOpenModels = onOpenModels,
        onSetModel = onSetModel,
        onSetThinking = onSetThinking,
        onCompact = onCompact,
      )
    }

    PendingAttachmentsRow(attachments, onRemoveAttachment)

    BasicTextField(
      value = draft,
      onValueChange = onDraft,
      textStyle = MaterialTheme.typography.bodyLarge.copy(color = PiCodeColors.Foreground, lineHeight = 23.sp),
      cursorBrush = SolidColor(PiCodeColors.Accent),
      maxLines = 6,
      modifier = Modifier.fillMaxWidth().heightIn(min = 26.dp).onFocusChanged { focused = it.isFocused },
      decorationBox = { inner ->
        Box {
          if (draft.isEmpty()) {
            Text(
              stringResource(R.string.chat_placeholder),
              color = PiCodeColors.Muted.copy(alpha = 0.78f),
              style = MaterialTheme.typography.bodyLarge,
            )
          }
          inner()
        }
      },
    )

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Row(
        Modifier.weight(1f).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        DockIconButton("🖼", stringResource(R.string.chat_attach_image), enabled = inputEnabled, onClick = onPickImage)
        DockIconButton("📎", stringResource(R.string.chat_attach_file), enabled = inputEnabled, onClick = onPickFile)
        DockIconButton(
          emoji = "✨",
          label = stringResource(R.string.chat_enhance),
          enabled = inputEnabled && draft.isNotBlank(),
          onClick = onEnhance,
          loading = enhancePending,
        )
        DockIconButton("🕒", stringResource(R.string.schedule_title), enabled = inputEnabled, onClick = onSchedule)
        DockIconButton(
          emoji = if (voiceListening) "⏹" else "🎤",
          label = stringResource(R.string.chat_voice),
          enabled = inputEnabled,
          onClick = onVoice,
          active = voiceListening,
        )
      }
      SendStopButton(
        running = running,
        canSend = canSend && inputEnabled,
        onSend = onSend,
        onAbort = onAbort,
      )
    }
  }
}

@Composable
private fun DockIconButton(
  emoji: String,
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  active: Boolean = false,
  loading: Boolean = false,
) {
  val shape = CircleShape
  val container = if (active) PiCodeColors.Accent.copy(alpha = 0.24f) else PiCodeColors.OverlaySurface
  val border = if (active) PiCodeColors.Accent.copy(alpha = 0.6f) else PiCodeColors.GlassBorder
  Box(
    Modifier.size(40.dp).alpha(if (enabled) 1f else 0.3f).clip(shape).background(container)
      .border(1.dp, border, shape)
      .semantics { contentDescription = label }
      .clickable(enabled = enabled && !loading, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
    else Text(emoji, style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
private fun SendStopButton(running: Boolean, canSend: Boolean, onSend: () -> Unit, onAbort: () -> Unit) {
  val label = if (running) stringResource(R.string.chat_stop) else stringResource(R.string.action_send)
  val active = running || canSend
  val shape = CircleShape
  val gradient = Brush.linearGradient(listOf(PiCodeColors.Accent, PiCodeColors.Primary))
  Box(
    Modifier.size(48.dp)
      .then(if (active) Modifier.shadow(8.dp, shape, clip = false) else Modifier)
      .clip(shape)
      .background(if (active) gradient else SolidColor(PiCodeColors.OverlaySurface))
      .border(1.dp, if (active) PiCodeColors.Accent.copy(alpha = 0.55f) else PiCodeColors.GlassBorder, shape)
      .semantics { contentDescription = label }
      .clickable(enabled = active) { if (running) onAbort() else onSend() },
    contentAlignment = Alignment.Center,
  ) {
    if (running) {
      Box(Modifier.size(14.dp).clip(RoundedCornerShape(3.dp)).background(Color.White))
    } else {
      Canvas(Modifier.size(20.dp)) {
        val color = if (canSend) Color.White else PiCodeColors.Disabled
        val stroke = 2.3.dp.toPx()
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.82f), Offset(size.width * 0.5f, size.height * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.18f), Offset(size.width * 0.22f, size.height * 0.46f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.18f), Offset(size.width * 0.78f, size.height * 0.46f), stroke, StrokeCap.Round)
      }
    }
  }
}
