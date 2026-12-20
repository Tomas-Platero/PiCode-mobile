package dev.picode.mobile.ui.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.ui.theme.PiCodeColors
import dev.picode.mobile.update.UpdateMessages
import dev.picode.mobile.update.UpdateState
import kotlin.math.roundToInt

/** The "update available" dialog: release notes, download progress and the installer hand-off. */
@Composable
fun UpdateDialog(
  state: UpdateState,
  onStartUpdate: () -> Unit,
  onDismiss: () -> Unit,
) {
  val info = state.available ?: return
  if (!state.prompt) return
  val percent = ((state.progress ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
  val note = state.message
  val noteColor = if (note == UpdateMessages.ALLOW_INSTALLS || note == UpdateMessages.OPENING_INSTALLER) PiCodeColors.Muted else PiCodeColors.Danger
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = PiCodeColors.Surface,
    title = { Text(stringResource(R.string.update_title), fontWeight = FontWeight.SemiBold, color = PiCodeColors.Foreground) },
    text = {
      Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
        Text(
          stringResource(R.string.settings_update_available, info.version),
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        if (info.notes.isNotEmpty()) {
          info.notes.forEach { line ->
            Text(
              "• $line",
              color = PiCodeColors.Foreground,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(bottom = 6.dp),
            )
          }
        } else {
          Text(
            stringResource(R.string.update_notes_empty, info.version),
            color = PiCodeColors.Foreground,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
        if (state.downloading) {
          Spacer(Modifier.height(12.dp))
          LinearProgressIndicator(
            progress = { state.progress ?: 0f },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(PiCodeColors.GlassBorder),
            color = PiCodeColors.Accent,
            trackColor = PiCodeColors.GlassBorder,
          )
          Spacer(Modifier.height(8.dp))
          Text(
            stringResource(R.string.settings_update_downloading, percent),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.bodySmall,
          )
        } else if (note != null) {
          Spacer(Modifier.height(8.dp))
          Text(localized(note), color = noteColor, style = MaterialTheme.typography.bodySmall)
        }
      }
    },
    confirmButton = {
      when {
        state.downloading -> TextButton(onClick = onDismiss) { Text(stringResource(R.string.update_later), color = PiCodeColors.Muted) }
        state.waitingPermission -> TextButton(onClick = onStartUpdate) { Text(stringResource(R.string.settings_update_allow)) }
        state.readyPath != null -> TextButton(onClick = onStartUpdate) { Text(stringResource(R.string.settings_update_install)) }
        else -> TextButton(onClick = onStartUpdate) { Text(stringResource(R.string.update_now)) }
      }
    },
    dismissButton = {
      if (!state.downloading && state.waitingPermission) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = PiCodeColors.Muted) }
      } else if (!state.downloading) {
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.update_later), color = PiCodeColors.Muted) }
      }
    },
  )
}
