package dev.picode.mobile.ui.memory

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
import dev.picode.mobile.ui.chat.MarkdownText
import dev.picode.mobile.ui.sessions.relativeTime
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
      Text("Memory", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      TextButton(onClick = onRefresh, enabled = authed) { Text("Refresh", color = PiCodeColors.Accent) }
    }

    val summary = state.summary
    if (state.stopped) {
      Centered("Memory is off on your PC.\nTurn it on in PiCode and what it remembers will show up here.")
      return@Column
    }
    if (summary != null) {
      Text(
        if (summary.total == 1) "PiCode remembers 1 thing from your conversations." else "PiCode remembers ${summary.total} things from your conversations.",
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodyMedium,
      )
    }
    if (state.error != null) Text(state.error, color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    SearchField(state.query, onSearch)
    if (summary != null && summary.projects.isNotEmpty()) {
      Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        summary.projects.forEach { Chip("${projectLabel(it.name)} · ${it.memories}", state.project == it.name) { onProject(it.name) } }
      }
    }

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
      val items = state.items
      when {
        summary == null -> Centered(if (authed) "Looking through its memory…" else "Connecting…")
        items == null && state.loading -> Centered("Looking through its memory…")
        items == null -> Centered("Pick a project or search to see what PiCode remembers.")
        items.isEmpty() -> Centered(if (state.query.isNotEmpty()) "Nothing found for “${state.query}”." else "PiCode has not remembered anything for this project yet.")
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
    placeholder = { Text("Search what PiCode remembers", color = PiCodeColors.Disabled) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    keyboardActions = KeyboardActions(onSearch = { onSearch(text) }),
    trailingIcon = {
      if (text.isNotEmpty()) TextButton(onClick = { text = ""; onSearch("") }) { Text("Clear", color = PiCodeColors.Muted) }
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
private fun Chip(label: String, active: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Text(
    label,
    color = if (active) PiCodeColors.Foreground else PiCodeColors.Muted,
    style = MaterialTheme.typography.labelLarge,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.clip(shape).background(if (active) PiCodeColors.Primary else PiCodeColors.Surface)
      .border(1.dp, if (active) PiCodeColors.Primary else PiCodeColors.Border, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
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

private fun meta(kind: String, project: String, updatedAt: Long): String =
  listOfNotNull(kindLabel(kind), project.takeIf { it.isNotBlank() }?.let(::projectLabel), relativeTime(updatedAt)).joinToString(" · ")

@Composable
private fun MemoryDetailScreen(detail: MemoryDetail?, onBack: () -> Unit, modifier: Modifier) {
  Column(modifier.fillMaxSize().safeDrawingPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onBack) { Text("‹ Back", color = PiCodeColors.Accent, style = MaterialTheme.typography.titleMedium) }
    }
    if (detail == null) {
      Centered("Opening…")
      return@Column
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
      Text(detail.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
      Text(meta(detail.kind, detail.project, detail.updatedAt), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
      MarkdownText(detail.content)
      if (detail.truncated) {
        Text("This memory is long, so only the first part is shown here.", color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 16.dp))
      }
      Box(Modifier.padding(bottom = 24.dp))
    }
  }
}

@Composable
private fun Centered(text: String) {
  Box(Modifier.fillMaxSize()) {
    Text(text, color = PiCodeColors.Muted, modifier = Modifier.align(Alignment.Center).padding(24.dp), style = MaterialTheme.typography.bodyLarge)
  }
}
