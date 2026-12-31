package dev.picode.mobile.ui.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.R
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.SlashCommand
import dev.picode.mobile.connectors.Issue
import dev.picode.mobile.ui.connectors.PendingIssuesRow
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlin.math.PI
import kotlin.math.sin

/** Floating slash-command suggestions shown just above the dock. */
@Composable
fun SlashSuggestions(items: List<SlashCommand>, onPick: (SlashCommand) -> Unit, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(18.dp)
  Column(
    modifier.fillMaxWidth().clip(shape)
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
  icon: PiGlyph,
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
    PiIcon(icon, content, 17.dp)
    Text(text, style = MaterialTheme.typography.bodySmall, color = content, modifier = Modifier.weight(1f))
  }
}

/**
 * The single floating dock at the bottom of the chat: context pills, pending attachments, the growing
 * text field and the row of round actions plus the gradient send / stop button.
 */
@Composable
fun ComposerDock(
  /** While the agent works: hold the message until it finishes instead of passing it on now. */
  sendLater: Boolean,
  onSendLater: (Boolean) -> Unit,
  draft: String,
  onDraft: (String) -> Unit,
  running: Boolean,
  inputEnabled: Boolean,
  canSend: Boolean,
  attachments: List<PendingAttachment>,
  onRemoveAttachment: (String) -> Unit,
  issues: List<Issue> = emptyList(),
  sendingIssues: List<Issue> = emptyList(),
  onRemoveIssue: (Issue) -> Unit = {},
  /** Null while there is nowhere to pick issues from; the menu then leaves the entry out. */
  onPickIssue: (() -> Unit)? = null,
  controls: Controls?,
  planMode: Boolean,
  onTogglePlan: () -> Unit,
  onOpenModels: () -> Unit,
  onSetModel: (ModelOption) -> Unit,
  onSetThinking: (String) -> Unit,
  onCompact: () -> Unit,
  enhancePending: Boolean,
  voiceEnabled: Boolean = true,
  voiceListening: Boolean,
  voiceTranscribing: Boolean = false,
  onPickImage: () -> Unit,
  onTakePhoto: () -> Unit,
  onPickFile: () -> Unit,
  onEnhance: () -> Unit,
  onSchedule: () -> Unit,
  onVoice: () -> Unit,
  onSend: () -> Unit,
  onAbort: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val motion = rememberMotionAllowed()
  val context = LocalContext.current
  var focused by remember { mutableStateOf(false) }
  var toolsOpen by remember { mutableStateOf(false) }
  var fieldValue by remember { mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length))) }
  // Programmatic edits (the /, @, diff… shortcuts, voice or enhance) move the caret to the end;
  // typing keeps the selection the field itself carries.
  LaunchedEffect(draft) {
    if (fieldValue.text != draft) {
      fieldValue = TextFieldValue(draft, selection = TextRange(draft.length))
    }
  }
  val active = focused || draft.isNotBlank() || attachments.isNotEmpty() || issues.isNotEmpty()
  fun insert(token: String) {
    val base = draft.trimEnd()
    val next = when {
      base.isEmpty() -> "$token "
      base.endsWith("/") || base.endsWith("@") -> "$base$token"
      else -> "$base $token "
    }
    onDraft(next)
  }
  val pasteFromClipboard = {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val pasted = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    if (pasted.isNotBlank()) insert(pasted)
  }
  // Like Claude/ChatGPT: while idle the composer is only the input pill, so the chat keeps the room;
  // model and reasoning appear above it as soon as the person starts writing.
  val writing = active || toolsOpen
  val borderColor by animateColorAsState(
    targetValue = if (active) PiCodeColors.Accent.copy(alpha = 0.72f) else PiCodeColors.GlassBorder,
    animationSpec = if (motion) tween(180) else snap(),
    label = "dockBorder",
  )
  val shape = RoundedCornerShape(28.dp)

  Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)) {
    if (controls != null && controls.noProvider != true && writing) {
      Box(Modifier.padding(horizontal = 6.dp).padding(bottom = 8.dp)) {
        ControlsBar(
          controls = controls,
          enabled = inputEnabled,
          onOpenModels = onOpenModels,
          onSetModel = onSetModel,
          onSetThinking = onSetThinking,
          onCompact = onCompact,
        )
      }
    }
    if (writing || running) {
      QuickActionsBar(
        enabled = inputEnabled,
        running = running,
        onSlash = { insert("/") },
        onMention = { insert("@") },
        onDiff = { insert("git diff") },
        onLogs = { insert("logs") },
        onPaste = pasteFromClipboard,
        onStop = onAbort,
        modifier = Modifier.padding(horizontal = 4.dp).padding(bottom = 6.dp),
      )
    }
    if (running && canSend) {
      Row(Modifier.padding(horizontal = 4.dp).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoicePill(stringResource(R.string.queue_now), selected = !sendLater) { onSendLater(false) }
        ChoicePill(stringResource(R.string.queue_later), selected = sendLater) { onSendLater(true) }
      }
    }
    if (attachments.isNotEmpty()) {
      PendingAttachmentsRow(attachments, onRemoveAttachment, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
    }
    if (sendingIssues.isNotEmpty()) {
      Text(stringResource(R.string.issue_loading), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
      PendingIssuesRow(sendingIssues, null, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
    }
    if (issues.isNotEmpty()) {
      PendingIssuesRow(issues, onRemoveIssue, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 6.dp))
    }

    Row(
      Modifier.fillMaxWidth().clip(shape)
        .background(PiCodeColors.DockTop)
        .border(1.dp, borderColor, shape)
        .padding(horizontal = 6.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Box {
        AddButton(open = toolsOpen, enabled = inputEnabled, onClick = { toolsOpen = !toolsOpen })
        DropdownMenu(
          expanded = toolsOpen && inputEnabled,
          onDismissRequest = { toolsOpen = false },
          shape = RoundedCornerShape(22.dp),
          containerColor = PiCodeColors.Glass,
          tonalElevation = 0.dp,
        ) {
          ComposerMenuItem(
            glyph = PiGlyph.List,
            label = stringResource(R.string.controls_plan),
            enabled = inputEnabled,
            checked = planMode,
          ) {
            toolsOpen = false
            onTogglePlan()
          }
          ComposerMenuItem(PiGlyph.Camera, stringResource(R.string.chat_take_photo), enabled = inputEnabled) {
            toolsOpen = false
            onTakePhoto()
          }
          ComposerMenuItem(PiGlyph.Image, stringResource(R.string.chat_attach_image), enabled = inputEnabled) {
            toolsOpen = false
            onPickImage()
          }
          ComposerMenuItem(PiGlyph.File, stringResource(R.string.chat_attach_file), enabled = inputEnabled) {
            toolsOpen = false
            onPickFile()
          }
          if (onPickIssue != null) {
            ComposerMenuItem(PiGlyph.Bug, stringResource(R.string.issue_attach), enabled = inputEnabled) {
              toolsOpen = false
              onPickIssue()
            }
          }
          ComposerMenuItem(
            glyph = PiGlyph.Sparkle,
            label = stringResource(R.string.chat_enhance),
            enabled = inputEnabled && draft.isNotBlank(),
            loading = enhancePending,
          ) { onEnhance() }
          ComposerMenuItem(PiGlyph.Clock, stringResource(R.string.schedule_title), enabled = inputEnabled) {
            toolsOpen = false
            onSchedule()
          }
        }
      }

      BasicTextField(
        value = fieldValue,
        onValueChange = { value ->
          fieldValue = value
          onDraft(value.text)
        },
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = PiCodeColors.Foreground, fontSize = 16.sp, lineHeight = 24.sp),
        cursorBrush = SolidColor(PiCodeColors.Accent),
        maxLines = 6,
        modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
          Box(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            if (fieldValue.text.isEmpty()) {
              Text(
                stringResource(R.string.chat_placeholder),
                color = PiCodeColors.Muted.copy(alpha = 0.72f),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
              )
            }
            inner()
          }
        },
      )

      if (voiceEnabled) {
        VoiceButton(
          listening = voiceListening,
          transcribing = voiceTranscribing,
          label = stringResource(if (voiceListening) R.string.chat_stop else R.string.chat_voice),
          enabled = inputEnabled && !voiceTranscribing,
          onClick = onVoice,
        )
      }
      SendStopButton(
        // With something written the button sends it; Stop stays in the row above.
        running = running && !(canSend && inputEnabled),
        canSend = canSend && inputEnabled,
        onSend = onSend,
        onAbort = onAbort,
      )
    }
  }
}

/** A compact row of developer shortcuts just above the composer while writing or while the agent runs. */
@Composable
private fun QuickActionsBar(
  enabled: Boolean,
  running: Boolean,
  onSlash: () -> Unit,
  onMention: () -> Unit,
  onDiff: () -> Unit,
  onLogs: () -> Unit,
  onPaste: () -> Unit,
  onStop: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    QuickChip("/", enabled = enabled, onClick = onSlash)
    QuickChip("@", enabled = enabled, onClick = onMention)
    QuickChip("diff", enabled = enabled, onClick = onDiff)
    QuickChip("logs", enabled = enabled, onClick = onLogs)
    QuickChip(stringResource(R.string.chat_quick_paste), enabled = enabled, onClick = onPaste)
    if (running) {
      QuickChip(stringResource(R.string.chat_stop), enabled = true, danger = true, onClick = onStop)
    }
  }
}

@Composable
private fun QuickChip(label: String, enabled: Boolean, danger: Boolean = false, onClick: () -> Unit) {
  val shape = RoundedCornerShape(9.dp)
  val tint = when {
    !enabled -> PiCodeColors.Disabled
    danger -> PiCodeColors.Danger
    else -> PiCodeColors.Foreground
  }
  Box(
    Modifier.height(30.dp).clip(shape)
      .background(if (danger) PiCodeColors.DangerSoft else PiCodeColors.Surface)
      .border(1.dp, if (danger) PiCodeColors.Danger.copy(alpha = 0.35f) else PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      label,
      color = tint,
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace),
      maxLines = 1,
    )
  }
}

/** One line of the plus menu: monochrome glyph and label, like the app's overflow actions. */
@Composable
private fun ComposerMenuItem(
  glyph: PiGlyph,
  label: String,
  enabled: Boolean,
  loading: Boolean = false,
  checked: Boolean? = null,
  onClick: () -> Unit,
) {
  DropdownMenuItem(
    text = {
      Text(
        label,
        style = MaterialTheme.typography.bodyLarge,
        color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled,
      )
    },
    leadingIcon = {
      if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
      else PiIcon(glyph, if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled, 19.dp)
    },
    trailingIcon = if (checked != null) {
      {
        if (checked) PiIcon(PiGlyph.Check, PiCodeColors.Accent, 18.dp)
        else Box(Modifier.size(16.dp).clip(CircleShape).border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape))
      }
    } else {
      null
    },
    enabled = enabled && !loading,
    onClick = onClick,
  )
}

/** Round plus that opens the composer menu; stays a plus, only lighting up while its menu is open. */
@Composable
private fun AddButton(open: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val label = stringResource(R.string.chat_more_actions)
  val shape = CircleShape
  val container = if (open) PiCodeColors.Accent.copy(alpha = 0.18f) else PiCodeColors.OverlaySurface
  val border = if (open) PiCodeColors.Accent.copy(alpha = 0.45f) else PiCodeColors.GlassBorder
  val tint = if (open) PiCodeColors.Accent else PiCodeColors.Foreground.copy(alpha = 0.88f)
  Box(
    Modifier.size(40.dp).alpha(if (enabled) 1f else 0.3f).clip(shape).background(container)
      .border(1.dp, border, shape)
      .semantics { contentDescription = label }
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    PiIcon(PiGlyph.Plus, tint, 18.dp)
  }
}

/** Plain mic with no circle; while listening it becomes a live waveform so the recording state reads at a glance. */
@Composable
private fun VoiceButton(listening: Boolean, transcribing: Boolean, label: String, enabled: Boolean, onClick: () -> Unit) {
  Box(
    Modifier.size(40.dp).alpha(if (enabled) 1f else 0.3f).clip(CircleShape)
      .semantics { contentDescription = label }
      .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    when {
      listening -> VoiceWave()
      transcribing -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
      else -> PiIcon(PiGlyph.Mic, PiCodeColors.Foreground.copy(alpha = 0.88f), 20.dp)
    }
  }
}

@Composable
private fun VoiceWave() {
  val motion = rememberMotionAllowed()
  val heights: List<Float>
  if (motion) {
    val transition = rememberInfiniteTransition(label = "voice")
    val phase by transition.animateFloat(
      0f, (2 * PI).toFloat(),
      infiniteRepeatable(tween(900, easing = LinearEasing)),
      label = "voicePhase",
    )
    heights = List(4) { index ->
      val wave = ((sin(phase + index * 1.1) + 1.0) / 2.0).toFloat()
      6f + 10f * wave
    }
  } else {
    heights = listOf(6f, 12f, 16f, 9f)
  }
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    heights.forEach { height ->
      Box(
        Modifier.width(2.5.dp).height(height.dp).clip(RoundedCornerShape(50))
          .background(PiCodeColors.Accent),
      )
    }
  }
}

@Composable
private fun SendStopButton(running: Boolean, canSend: Boolean, onSend: () -> Unit, onAbort: () -> Unit) {
  val label = if (running) stringResource(R.string.chat_stop) else stringResource(R.string.action_send)
  val active = running || canSend
  val shape = CircleShape
  val gradient = Brush.linearGradient(listOf(PiCodeColors.Accent, PiCodeColors.Primary))
  Box(
    Modifier.size(44.dp)
      .clip(shape)
      .background(if (active) SolidColor(PiCodeColors.Primary) else SolidColor(PiCodeColors.OverlaySurface))
      .border(1.dp, if (active) PiCodeColors.Accent.copy(alpha = 0.55f) else PiCodeColors.GlassBorder, shape)
      .semantics { contentDescription = label }
      .clickable(enabled = active) { if (running) onAbort() else onSend() },
    contentAlignment = Alignment.Center,
  ) {
    if (running) {
      Box(Modifier.size(12.dp).clip(RoundedCornerShape(2.5.dp)).background(Color.White))
    } else {
      Canvas(Modifier.size(18.dp)) {
        val color = if (canSend) Color.White else PiCodeColors.Disabled
        val stroke = 2.1.dp.toPx()
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.82f), Offset(size.width * 0.5f, size.height * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.18f), Offset(size.width * 0.22f, size.height * 0.46f), stroke, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.5f, size.height * 0.18f), Offset(size.width * 0.78f, size.height * 0.46f), stroke, StrokeCap.Round)
      }
    }
  }
}
