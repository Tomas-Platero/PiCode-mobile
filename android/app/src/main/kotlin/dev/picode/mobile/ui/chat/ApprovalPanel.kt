package dev.picode.mobile.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.delay

/** The panel takes the composer's place, so a tap meant for the keyboard or Send must not answer it. */
private const val ARM_DELAY_MS = 500L

/**
 * A question the agent is waiting on. It sits in the chat instead of floating over it: the conversation stays readable, and
 * only its own buttons answer. The full command scrolls while the buttons stay in place.
 */
@Composable
fun ApprovalPanel(
  approval: Approval,
  /** False while offline: the answer could not reach the PC. */
  enabled: Boolean,
  onAnswer: (String, Boolean?, String?, Boolean?) -> Unit,
  modifier: Modifier = Modifier,
) {
  var text by rememberSaveable(approval.id) { mutableStateOf("") }
  var armed by remember(approval.id) { mutableStateOf(false) }
  LaunchedEffect(approval.id) {
    delay(ARM_DELAY_MS)
    armed = true
  }
  val active = enabled && armed
  val writes = approval.method == "input" || approval.method == "editor"
  val confirms = approval.method == "confirm"
  val icon = when {
    confirms -> PiGlyph.Shield
    writes -> PiGlyph.Pencil
    else -> PiGlyph.List
  }
  val shape = RoundedCornerShape(24.dp)
  Column(
    modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * 0.6f).dp).clip(shape)
      .background(PiCodeColors.Glass).border(1.dp, PiCodeColors.GlassBorderStrong, shape).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      PiIcon(icon, PiCodeColors.Accent, 22.dp)
      Text(
        approval.title,
        color = PiCodeColors.Foreground,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
    }
    val message = approval.message?.takeIf { it.isNotBlank() }
    if (message != null || writes || approval.options.isNotEmpty()) {
      Column(
        Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        if (message != null) {
          val insetShape = RoundedCornerShape(14.dp)
          SelectionContainer {
            Text(
              message,
              style = CodeTextStyle,
              color = PiCodeColors.Foreground,
              modifier = Modifier.fillMaxWidth().clip(insetShape).background(PiCodeColors.GlassField)
                .border(1.dp, PiCodeColors.GlassBorder, insetShape).padding(12.dp),
            )
          }
        }
        if (approval.method == "select") {
          approval.options.forEach { option ->
            val optionShape = RoundedCornerShape(14.dp)
            Row(
              Modifier.fillMaxWidth().heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.5f).clip(optionShape)
                .background(PiCodeColors.OverlaySurface).border(1.dp, PiCodeColors.GlassBorder, optionShape)
                .clickable(enabled = active, role = Role.Button) { onAnswer(approval.id, null, option, null) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              PiIcon(PiGlyph.ChevronRight, PiCodeColors.Accent, 18.dp)
              Text(option, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
        if (writes) {
          OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = PiCodeColors.Accent,
              unfocusedBorderColor = PiCodeColors.GlassBorderStrong,
              focusedContainerColor = PiCodeColors.GlassField,
              unfocusedContainerColor = PiCodeColors.GlassField,
              cursorColor = PiCodeColors.Accent,
              focusedTextColor = PiCodeColors.Foreground,
              unfocusedTextColor = PiCodeColors.Foreground,
            ),
          )
        }
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      AnswerButton(stringResource(if (confirms) R.string.action_deny else R.string.action_cancel), filled = false, enabled, active, Modifier.weight(1f)) {
        if (confirms) onAnswer(approval.id, false, null, null) else onAnswer(approval.id, null, null, true)
      }
      if (confirms) {
        AnswerButton(stringResource(R.string.action_allow), filled = true, enabled, active, Modifier.weight(1f)) { onAnswer(approval.id, true, null, null) }
      } else if (writes) {
        AnswerButton(stringResource(R.string.action_send), filled = true, enabled, active, Modifier.weight(1f)) { onAnswer(approval.id, null, text, null) }
      }
    }
  }
}

@Composable
private fun AnswerButton(label: String, filled: Boolean, enabled: Boolean, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Box(
    modifier.heightIn(min = 52.dp).alpha(if (enabled) 1f else 0.5f).clip(shape)
      .background(if (filled) PiCodeColors.Primary else PiCodeColors.Surface)
      .border(1.dp, if (filled) PiCodeColors.Primary else PiCodeColors.Danger.copy(alpha = 0.45f), shape)
      .clickable(enabled = active, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      label,
      color = if (filled) Color.White else PiCodeColors.Danger,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
  }
}
