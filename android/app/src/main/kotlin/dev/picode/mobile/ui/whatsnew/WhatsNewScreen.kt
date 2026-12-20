package dev.picode.mobile.ui.whatsnew

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.theme.PiCodeColors
import dev.picode.mobile.update.ReleaseHighlights
import dev.picode.mobile.update.WhatsNewItem

/** The app's own What's New: bundled with each version, shown once after updating and from Settings. */
@Composable
fun WhatsNewScreen(version: String, onClose: () -> Unit, modifier: Modifier = Modifier) {
  BackHandler(onBack = onClose)
  val entry = ReleaseHighlights.forVersion(version)
  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(
          stringResource(R.string.whats_new_title),
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.SemiBold,
          color = PiCodeColors.Foreground,
        )
        Text(
          stringResource(R.string.settings_version, version),
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.bodyMedium,
        )
      }
      PiScene(Scene.Wave, 84.dp, Modifier.padding(start = 12.dp))
    }

    Column(
      Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 14.dp).padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        stringResource(entry?.introRes ?: R.string.whats_new_intro),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodyMedium,
      )
      entry?.items?.forEach { item -> HighlightCard(item) }
      // Keeps the last card clear of the Continue button while scrolling to the end.
      Box(Modifier.height(8.dp))
    }

    Button(
      onClick = onClose,
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier.fillMaxWidth().padding(top = 6.dp).padding(bottom = 4.dp),
    ) {
      Text(stringResource(R.string.whats_new_done))
    }
  }
}

@Composable
private fun HighlightCard(item: WhatsNewItem) {
  val shape = RoundedCornerShape(20.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
      .border(1.dp, PiCodeColors.GlassBorder, shape).padding(14.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(
      Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) { PiIcon(item.icon, PiCodeColors.Accent, 20.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        stringResource(item.titleRes),
        color = PiCodeColors.Foreground,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(stringResource(item.bodyRes), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
    }
  }
}
