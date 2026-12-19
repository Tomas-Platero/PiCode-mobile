package dev.picode.mobile.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.R
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.modelsForProvider
import dev.picode.mobile.chat.providerFilters
import dev.picode.mobile.chat.providerLabel
import dev.picode.mobile.ui.theme.PiCodeColors
import java.util.Locale

/** Context pills inside the composer dock plus the redesigned model/reasoning sheet. */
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
    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ContextPill(
      label = stringResource(R.string.controls_plan),
      selected = planMode,
      enabled = enabled,
      onClick = onTogglePlan,
    )
    ContextPill(
      label = controls.model?.name ?: stringResource(R.string.controls_model),
      selected = false,
      enabled = enabled,
      maxWidth = 150.dp,
      onClick = { onOpenModels(); open = true },
    )
    controls.thinkingLevel?.let { level ->
      ContextPill(
        label = stringResource(R.string.controls_thinking_chip, level),
        selected = false,
        enabled = enabled,
        onClick = { onOpenModels(); open = true },
      )
    }
  }

  if (open) {
    ModalBottomSheet(
      onDismissRequest = { open = false },
      containerColor = PiCodeColors.Glass,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
    ) {
      Column(
        Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        if (controls.levels.isNotEmpty() && controls.model?.reasoning != false) {
          SectionTitle(stringResource(R.string.controls_thinking))
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            controls.levels.forEach { level ->
              ChoicePill(level, selected = level == controls.thinkingLevel) { onSetThinking(level) }
            }
          }
        }

        val actionShape = RoundedCornerShape(16.dp)
        Row(
          Modifier.fillMaxWidth().clip(actionShape).background(PiCodeColors.OverlaySurface)
            .border(1.dp, PiCodeColors.GlassBorder, actionShape)
            .clickable { onCompact(); open = false }.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(PiCodeColors.Accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
          ) { Text("🧹", style = MaterialTheme.typography.bodyLarge) }
          Text(
            stringResource(R.string.controls_compact),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
          )
          Text("›", color = PiCodeColors.Muted, style = MaterialTheme.typography.titleMedium)
        }

        SectionTitle(stringResource(R.string.controls_model))
        if (controls.models.isEmpty()) {
          Text(stringResource(R.string.controls_loading_models), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        } else {
          val filters = providerFilters(controls.models, controls.model)
          val active = provider?.takeIf { it in filters }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.filter_all), selected = active == null) { provider = null }
            filters.forEach { id ->
              ChoicePill(providerLabel(id), selected = active == id) { provider = id }
            }
          }
          LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f, fill = false)) {
            items(modelsForProvider(controls.models, active), key = { it.provider + "/" + it.id }) { option ->
              ModelRow(option, controls.isCurrent(option)) { onSetModel(option); open = false }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SectionTitle(text: String) {
  Text(
    text.uppercase(Locale.getDefault()),
    style = MaterialTheme.typography.labelSmall,
    color = PiCodeColors.Muted,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.2.sp,
  )
}

@Composable
private fun ContextPill(
  label: String,
  selected: Boolean,
  enabled: Boolean,
  maxWidth: Dp = Dp.Unspecified,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(50)
  val container = if (selected) PiCodeColors.Primary else PiCodeColors.OverlaySurface
  val border = if (selected) PiCodeColors.Accent.copy(alpha = 0.85f) else PiCodeColors.GlassBorder
  Box(
    Modifier.height(32.dp).alpha(if (enabled) 1f else 0.35f)
      .then(if (maxWidth != Dp.Unspecified) Modifier.widthIn(max = maxWidth) else Modifier)
      .clip(shape).background(container)
      .border(1.dp, border, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) androidx.compose.ui.graphics.Color.White else PiCodeColors.Foreground,
    )
  }
}

@Composable
private fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.height(34.dp).clip(shape)
      .background(if (selected) PiCodeColors.Primary else PiCodeColors.OverlaySurface)
      .border(1.dp, if (selected) PiCodeColors.Accent.copy(alpha = 0.8f) else PiCodeColors.GlassBorder, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      label,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = MaterialTheme.typography.labelMedium,
      color = if (selected) androidx.compose.ui.graphics.Color.White else PiCodeColors.Foreground,
    )
  }
}

@Composable
private fun ModelRow(option: ModelOption, current: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape)
      .background(if (current) PiCodeColors.Accent.copy(alpha = 0.14f) else PiCodeColors.OverlaySurface)
      .border(1.dp, if (current) PiCodeColors.Accent.copy(alpha = 0.45f) else PiCodeColors.GlassBorder, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        option.name,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
      )
      Text(providerLabel(option.provider), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
    }
    if (current) {
      Box(
        Modifier.size(22.dp).clip(CircleShape).background(PiCodeColors.Accent),
        contentAlignment = Alignment.Center,
      ) { Text("✓", color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold) }
    } else {
      Box(Modifier.size(22.dp).clip(CircleShape).border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape))
    }
  }
}
