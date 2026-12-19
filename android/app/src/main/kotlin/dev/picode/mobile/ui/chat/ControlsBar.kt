package dev.picode.mobile.ui.chat

import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.modelsForProvider
import dev.picode.mobile.chat.providerFilters
import dev.picode.mobile.chat.providerLabel
import dev.picode.mobile.ui.theme.PiCodeColors

/** Compact chips just above the composer: model, reasoning effort and plan mode. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlsBar(
  controls: Controls,
  enabled: Boolean,
  planMode: Boolean,
  onTogglePlan: () -> Unit,
  onOpenModels: () -> Unit,
  onSetModel: (ModelOption) -> Unit,
  onSetThinking: (String) -> Unit,
  onCompact: () -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  var provider by remember { mutableStateOf<String?>(null) }
  Row(
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
  ) {
    Chip(stringResource(R.string.controls_plan), enabled, selected = planMode) { onTogglePlan() }
    Chip(controls.model?.name ?: stringResource(R.string.controls_model), enabled) { onOpenModels(); open = true }
    controls.thinkingLevel?.let { Chip(stringResource(R.string.controls_thinking_chip, it), enabled) { onOpenModels(); open = true } }
  }

  if (open) {
    ModalBottomSheet(onDismissRequest = { open = false }, containerColor = PiCodeColors.Surface) {
      Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (controls.levels.isNotEmpty() && controls.model?.reasoning != false) {
          Text(stringResource(R.string.controls_thinking), style = MaterialTheme.typography.labelLarge, color = PiCodeColors.Muted)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            controls.levels.forEach { level -> Chip(level, true, selected = level == controls.thinkingLevel) { onSetThinking(level) } }
          }
        }
        Chip(stringResource(R.string.controls_compact), true) { onCompact(); open = false }
        Text(stringResource(R.string.controls_model), style = MaterialTheme.typography.labelLarge, color = PiCodeColors.Muted, modifier = Modifier.padding(top = 6.dp))
        if (controls.models.isEmpty()) {
          Text(stringResource(R.string.controls_loading_models), color = PiCodeColors.Muted)
        } else {
          val filters = providerFilters(controls.models, controls.model)
          val active = provider?.takeIf { it in filters }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(stringResource(R.string.filter_all), true, selected = active == null) { provider = null }
            filters.forEach { id ->
              Chip(providerLabel(id), true, selected = active == id) { provider = id }
            }
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f, fill = false)) {
            items(modelsForProvider(controls.models, active), key = { it.provider + "/" + it.id }) { option ->
              val current = controls.isCurrent(option)
              Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                  .background(if (current) PiCodeColors.Accent.copy(alpha = 0.16f) else PiCodeColors.Background)
                  .clickable { onSetModel(option); open = false }.padding(12.dp),
              ) {
                Column(Modifier.weight(1f)) {
                  Text(option.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
                  Text(option.provider, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
                if (current) Text("✓", color = PiCodeColors.Accent)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun Chip(label: String, enabled: Boolean, selected: Boolean = false, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Text(
    label,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    style = MaterialTheme.typography.labelMedium,
    color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled,
    modifier = Modifier.clip(shape)
      .background(if (selected) PiCodeColors.Accent.copy(alpha = 0.2f) else PiCodeColors.Surface)
      .border(1.dp, if (selected) PiCodeColors.Accent else PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 6.dp),
  )
}
