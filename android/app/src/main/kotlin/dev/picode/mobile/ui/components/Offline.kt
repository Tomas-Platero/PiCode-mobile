package dev.picode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.ui.theme.PiCodeColors

/** The PC cannot be reached. Screens show this one state instead of an error next to "Connecting…". */
data class Offline(
  /** An attempt is in flight right now, so there is nothing to retry by hand. */
  val retrying: Boolean,
  /** The PC said it stopped sharing, rather than just disappearing. */
  val stopped: Boolean,
  val onRetry: () -> Unit,
  /** Android keeps the app away from the PC's network; set, it asks the person to allow it. */
  val onAllow: (() -> Unit)? = null,
)

/** Fills a screen that has nothing else to show. */
@Composable
fun OfflineState(offline: Offline, scene: Scene, modifier: Modifier = Modifier) {
  Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      PiScene(scene, 150.dp)
      Text(
        stringResource(reason(offline, R.string.err_pc_unreachable)),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
      )
      Button(
        onClick = offline.onAllow ?: offline.onRetry,
        enabled = offline.onAllow != null || !offline.retrying,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
          containerColor = PiCodeColors.Primary,
          contentColor = Color.White,
          disabledContainerColor = PiCodeColors.Surface,
          disabledContentColor = PiCodeColors.Muted,
        ),
      ) { Text(retryLabel(offline), style = MaterialTheme.typography.labelLarge) }
    }
  }
}

/** One line over content loaded before the connection was lost. */
@Composable
fun OfflineNotice(offline: Offline, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    modifier.fillMaxWidth().clip(shape).background(PiCodeColors.WarningSoft).border(1.dp, PiCodeColors.GlassBorder, shape)
      .padding(start = 12.dp, end = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PiIcon(PiGlyph.Plug, PiCodeColors.ThinkingText, 17.dp)
    Text(
      stringResource(reason(offline, R.string.chat_offline)),
      color = PiCodeColors.ThinkingText,
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.weight(1f).padding(vertical = 9.dp),
    )
    val active = offline.onAllow != null || !offline.retrying
    TextButton(onClick = offline.onAllow ?: offline.onRetry, enabled = active) {
      Text(retryLabel(offline), color = if (!active) PiCodeColors.Muted else PiCodeColors.Accent, style = MaterialTheme.typography.labelLarge)
    }
  }
}

@Composable
private fun retryLabel(offline: Offline) = stringResource(
  when {
    offline.onAllow != null -> R.string.action_allow
    offline.retrying -> R.string.status_connecting
    else -> R.string.action_retry
  },
)

private fun reason(offline: Offline, other: Int): Int = when {
  offline.onAllow != null -> R.string.err_local_network
  offline.stopped -> R.string.chat_bridge_stopped
  else -> other
}
