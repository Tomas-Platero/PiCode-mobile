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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.R
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.filterModels
import dev.picode.mobile.chat.modelsForProvider
import dev.picode.mobile.chat.providerFilters
import dev.picode.mobile.chat.providerLabel
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.PiCodeColors
import java.util.Locale

/** Context pills inside the composer dock plus the redesigned model/reasoning sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlsBar(
  controls: Controls,
  enabled: Boolean,
  onOpenModels: () -> Unit,
  onSetModel: (ModelOption) -> Unit,
  onSetThinking: (String) -> Unit,
  onCompact: () -> Unit,
) {
  var open by remember { mutableStateOf(false) }
  var provider by remember { mutableStateOf<String?>(null) }
  var query by remember { mutableStateOf("") }

  ContextSelector(
    modelName = controls.model?.name ?: stringResource(R.string.controls_model),
    thinking = controls.thinkingLevel,
    enabled = enabled,
    onClick = { query = ""; onOpenModels(); open = true },
  )

  if (open) {
    ModalBottomSheet(
      onDismissRequest = { open = false; query = "" },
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

        SheetAction(PiGlyph.Compact, stringResource(R.string.controls_compact)) { onCompact(); open = false; query = "" }

        SectionTitle(stringResource(R.string.controls_model))
        if (controls.models.isEmpty()) {
          Text(stringResource(R.string.controls_loading_models), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        } else {
          ModelSearchField(query = query, onQuery = { query = it })
          val filters = providerFilters(controls.models, controls.model)
          val active = provider?.takeIf { it in filters }
          Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.filter_all), selected = active == null) { provider = null }
            filters.forEach { id ->
              ChoicePill(providerLabel(id), selected = active == id) { provider = id }
            }
          }
          val filtered = filterModels(controls.models, active, query)
          if (filtered.isEmpty()) {
            Text(
              stringResource(R.string.models_no_match),
              color = PiCodeColors.Muted,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(vertical = 12.dp),
            )
          } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f, fill = false)) {
              items(filtered, key = { it.provider + "/" + it.id }) { option ->
                ModelRow(option, controls.isCurrent(option)) { onSetModel(option); open = false; query = "" }
              }
            }
          }
        }
      }
    }
  }
}

/** Compact search box for long model lists: type to narrow by model name, id or provider. */
@Composable
private fun ModelSearchField(query: String, onQuery: (String) -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  val focused = query.isNotEmpty()
  BasicTextField(
    value = query,
    onValueChange = onQuery,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PiCodeColors.Foreground),
    cursorBrush = SolidColor(PiCodeColors.Accent),
    modifier = Modifier.fillMaxWidth().height(42.dp).clip(shape).background(PiCodeColors.GlassField)
      .border(1.dp, if (focused) PiCodeColors.Accent.copy(alpha = 0.5f) else PiCodeColors.GlassBorder, shape)
      .padding(horizontal = 12.dp),
    decorationBox = { inner ->
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiGlyph.Search, PiCodeColors.Muted, 16.dp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (query.isEmpty()) {
            Text(
              stringResource(R.string.models_search),
              color = PiCodeColors.Muted.copy(alpha = 0.72f),
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          inner()
        }
        if (query.isNotEmpty()) {
          Box(
            Modifier.size(26.dp).clip(CircleShape).clickable { onQuery("") },
            contentAlignment = Alignment.Center,
          ) { PiIcon(PiGlyph.Close, PiCodeColors.Muted, 13.dp) }
        }
      }
    },
  )
}

/** One action of a bottom sheet: icon, label and the whole row to tap. */
@Composable
internal fun SheetAction(icon: PiGlyph, label: String, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.OverlaySurface)
      .border(1.dp, PiCodeColors.GlassBorder, shape).clickable(onClick = onClick).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(PiCodeColors.Accent.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, PiCodeColors.Accent, 18.dp) }
    Text(label, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    PiIcon(PiGlyph.ChevronRight, PiCodeColors.Muted, 18.dp)
  }
}

@Composable
internal fun SectionTitle(text: String) {
  Text(
    text.uppercase(Locale.getDefault()),
    style = MaterialTheme.typography.labelSmall,
    color = PiCodeColors.Muted,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.2.sp,
  )
}

/**
 * One quiet capsule above the composer: the model name and its reasoning level live together,
 * so a long model name shortens with an ellipsis while the reasoning stays fully readable.
 */
@Composable
private fun ContextSelector(
  modelName: String,
  thinking: String?,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(50)
  val thinkingDescription = thinking?.let { stringResource(R.string.controls_thinking_chip, it) }
  Row(
    Modifier.widthIn(max = 300.dp)
      .height(34.dp)
      .alpha(if (enabled) 1f else 0.35f)
      .clip(shape)
      .background(PiCodeColors.Surface)
      .border(1.dp, PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(start = 12.dp, end = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      modelName,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
      fontWeight = FontWeight.Medium,
      color = PiCodeColors.Foreground.copy(alpha = 0.9f),
      modifier = Modifier.weight(1f, fill = false),
    )
    if (thinking != null) {
      Box(Modifier.size(3.dp).clip(CircleShape).background(PiCodeColors.Muted.copy(alpha = 0.45f)))
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics { if (thinkingDescription != null) contentDescription = thinkingDescription },
      ) {
        PiIcon(PiGlyph.Sparkle, PiCodeColors.Accent, 13.dp)
        Text(
          thinking,
          maxLines = 1,
          style = MaterialTheme.typography.labelMedium,
          color = PiCodeColors.Muted,
          fontWeight = FontWeight.Medium,
        )
      }
    }
    PiIcon(PiGlyph.ChevronDown, PiCodeColors.Muted.copy(alpha = 0.8f), 14.dp)
  }
}

@Composable
internal fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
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
      color = if (selected) Color.White else PiCodeColors.Foreground,
    )
  }
}

@Composable
private fun ModelRow(option: ModelOption, current: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape)
      .background(if (current) PiCodeColors.Accent.copy(alpha = 0.18f) else PiCodeColors.Surface)
      .border(1.dp, if (current) PiCodeColors.Accent.copy(alpha = 0.7f) else PiCodeColors.Border, shape)
      .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (current) {
      Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(50)).background(PiCodeColors.Accent))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        option.name,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
        color = if (current) PiCodeColors.Foreground else PiCodeColors.Foreground.copy(alpha = 0.92f),
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val provider = providerLabel(option.provider)
        if (provider.isNotBlank() && provider != "—") {
          Text(provider, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
        }
        if (option.reasoning) {
          val badge = RoundedCornerShape(50)
          Text(
            stringResource(R.string.controls_thinking),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.clip(badge).background(PiCodeColors.Surface)
              .border(1.dp, PiCodeColors.Border, badge).padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
    }
    if (current) {
      Box(
        Modifier.size(22.dp).clip(CircleShape).background(PiCodeColors.Primary),
        contentAlignment = Alignment.Center,
      ) { PiIcon(PiGlyph.Check, Color.White, 14.dp) }
    } else {
      Box(Modifier.size(22.dp).clip(CircleShape).border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape))
    }
  }
}
