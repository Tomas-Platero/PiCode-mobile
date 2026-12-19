package dev.picode.mobile.ui.memory

import dev.picode.mobile.ui.components.SceneState
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.i18n.localized
import androidx.compose.ui.res.pluralStringResource
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.artifacts.projectLabel
import dev.picode.mobile.memory.MemoryDetail
import dev.picode.mobile.memory.MemoryItem
import dev.picode.mobile.memory.MemoryState
import dev.picode.mobile.memory.kindLabel
import dev.picode.mobile.memory.kindLabelRes
import dev.picode.mobile.ui.chat.MarkdownText
import dev.picode.mobile.i18n.relativeTime
import dev.picode.mobile.ui.components.Chip
import dev.picode.mobile.ui.theme.PiCodeColors

@Composable
fun MemoryScreen(
  state: MemoryState,
  authed: Boolean,
  onBack: () -> Unit,
  onRefresh: () -> Unit,
  onProject: (String) -> Unit,
  onSearch: (String) -> Unit,
  onOpen: (Long) -> Unit,
  onCloseDetail: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (state.showDetail) {
    BackHandler(onBack = onCloseDetail)
    MemoryDetailScreen(state.opened, onCloseDetail, modifier)
    return
  }
  BackHandler(onBack = onBack)

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.nav_memory), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      if (!state.stopped && !state.items.isNullOrEmpty()) PiScene(Scene.Thinking, 64.dp, Modifier.padding(end = 4.dp))
      TextButton(onClick = onRefresh, enabled = authed) { Text(stringResource(R.string.action_refresh), color = PiCodeColors.Accent) }
    }

    val summary = state.summary
    if (state.stopped) {
      SceneState(Scene.Thinking, stringResource(R.string.mem_off))
      return@Column
    }
    if (summary != null) {
      Text(
        pluralStringResource(R.plurals.mem_total, summary.total, summary.total),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    if (state.error != null) Text(localized(state.error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    SearchField(state.query, onSearch)
    if (summary != null && summary.projects.isNotEmpty()) {
      Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        summary.projects.forEach { Chip("${localized(projectLabel(it.name))} · ${it.memories}", state.project == it.name) { onProject(it.name) } }
      }
    }

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
      val items = state.items
      when {
        summary == null -> SceneState(Scene.Thinking, if (authed) stringResource(R.string.mem_loading) else stringResource(R.string.status_connecting))
        items == null && state.loading -> SceneState(Scene.Thinking, stringResource(R.string.mem_loading))
        items == null -> SceneState(Scene.Thinking, stringResource(R.string.mem_pick))
        items.isEmpty() -> SceneState(Scene.Thinking, if (state.query.isNotEmpty()) stringResource(R.string.mem_not_found, state.query) else stringResource(R.string.mem_none_project))
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(items, key = { it.id }) { MemoryCard(it) { onOpen(it.id) } }
        }
      }
    }
  }
}

@Composable
private fun SearchField(query: String, onSearch: (String) -> Unit) {
  var text by rememberSaveable { mutableStateOf(query) }
  OutlinedTextField(
    value = text,
    onValueChange = { text = it },
    placeholder = { Text(stringResource(R.string.mem_search_hint), color = PiCodeColors.Disabled) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSearch(text) }),
    trailingIcon = {
      if (text.isNotEmpty()) TextButton(onClick = { text = ""; onSearch("") }) { Text(stringResource(R.string.action_clear), color = PiCodeColors.Muted) }
    },
    colors = OutlinedTextFieldDefaults.colors(
      focusedBorderColor = PiCodeColors.Primary,
      unfocusedBorderColor = PiCodeColors.Border,
      focusedTextColor = PiCodeColors.Foreground,
      unfocusedTextColor = PiCodeColors.Foreground,
      cursorColor = PiCodeColors.Accent,
      focusedContainerColor = PiCodeColors.Surface,
      unfocusedContainerColor = PiCodeColors.Surface,
    ),
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
  )
}

@Composable
private fun MemoryCard(item: MemoryItem, onClick: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).clickable(onClick = onClick).padding(16.dp),
  ) {
    Text(item.title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(meta(item.kind, item.project, item.updatedAt), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
    if (!item.preview.isNullOrBlank()) {
      Text(item.preview, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
    }
  }
}

@Composable
private fun meta(kind: String, project: String, updatedAt: Long): String =
  listOfNotNull(kindLabelRes(kind)?.let { stringResource(it) } ?: kindLabel(kind), project.takeIf { it.isNotBlank() }?.let { localized(projectLabel(it)) }, relativeTime(updatedAt)).joinToString(" · ")

@Composable
private fun MemoryDetailScreen(detail: MemoryDetail?, onBack: () -> Unit, modifier: Modifier) {
  Column(modifier.fillMaxSize().safeDrawingPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = PiCodeColors.Accent, style = MaterialTheme.typography.titleMedium) }
    }
    if (detail == null) {
      SceneState(Scene.Thinking, stringResource(R.string.status_opening))
      return@Column
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
      Text(detail.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
      Text(meta(detail.kind, detail.project, detail.updatedAt), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
      MarkdownText(detail.content)
      if (detail.truncated) {
        Text(stringResource(R.string.mem_long), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
      }
      Box(Modifier.padding(bottom = 24.dp))
    }
  }
}
