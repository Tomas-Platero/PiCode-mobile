package dev.picode.mobile.ui.artifacts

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.artifacts.ArtifactKind
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.artifacts.viewableHere
import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.filterByProject
import dev.picode.mobile.artifacts.formatSize
import dev.picode.mobile.artifacts.projectLabel
import dev.picode.mobile.artifacts.projectsOf
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.ui.sessions.relativeTime
import dev.picode.mobile.ui.theme.PiCodeColors

/** The files PiCode made in sessions on the PC, with a viewer on top while one is open. */
@Composable
fun ArtifactsScreen(
  state: ArtifactsState,
  authed: Boolean,
  onBack: () -> Unit,
  onFilter: (String?) -> Unit,
  onOpen: (ArtifactItem) -> Unit,
  onViewHere: (ArtifactItem) -> Unit,
  onLaunched: () -> Unit,
  onNoApp: () -> Unit,
  onRetry: () -> Unit,
  onCloseViewer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  // The file arrived and the person wants their default app: hand it over, or fall back to our viewer.
  LaunchedEffect(state.opened, state.mode) {
    val file = state.opened
    if (file != null && state.mode == OpenMode.Default) {
      if (ArtifactFiles.openDefault(context, file)) onLaunched() else onNoApp()
    }
  }
  if (state.showViewer) {
    BackHandler(onBack = onCloseViewer)
    val name = state.opened?.name ?: state.items?.firstOrNull { it.id == state.opening }?.name ?: "File"
    ArtifactViewer(name = name, file = state.opened, notice = state.notice, onBack = onCloseViewer, modifier = modifier)
    return
  }
  BackHandler(onBack = onBack)

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text("Artifacts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      TextButton(onClick = onRetry, enabled = authed && !state.loading) { Text("Refresh", color = PiCodeColors.Accent) }
      TextButton(onClick = onBack) { Text("Back", color = PiCodeColors.Muted) }
    }
    Text(
      "What PiCode made for you on your PC: images, documents, spreadsheets and more.",
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.bodyMedium,
    )
    if (state.opening != null && state.mode == OpenMode.Default) Text("Opening…", color = PiCodeColors.Accent, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
    if (state.error != null) Text(state.error, color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    val items = state.items
    val projects = remember(items) { items?.let(::projectsOf).orEmpty() }
    if (projects.size > 1) ProjectChips(projects, state.project, onFilter)

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
      val shown = items?.let { filterByProject(it, state.project) }
      when {
        shown == null -> Centered(if (state.loading || authed) "Looking for your files…" else "Connecting…")
        shown.isEmpty() -> Centered("Nothing here yet. When PiCode makes an image or a document in a session, it will show up here.")
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(shown, key = { it.id }) { ArtifactCard(it, onClick = { onOpen(it) }, onViewHere = { onViewHere(it) }) }
        }
      }
    }
  }
}

@Composable
private fun Centered(text: String) {
  Box(Modifier.fillMaxSize()) {
    Text(text, color = PiCodeColors.Muted, modifier = Modifier.align(Alignment.Center).padding(24.dp), style = MaterialTheme.typography.bodyLarge)
  }
}

@Composable
private fun ProjectChips(projects: List<String>, selected: String?, onFilter: (String?) -> Unit) {
  Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Chip("All", selected == null) { onFilter(null) }
    projects.forEach { Chip(projectLabel(it), selected == it) { onFilter(it) } }
  }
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
private fun ArtifactCard(item: ArtifactItem, onClick: () -> Unit, onViewHere: () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable(onClick = onClick).padding(14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    KindBadge(item.kind)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      val from = item.sessionTitle.takeIf { it.isNotBlank() }
      Text(
        listOfNotNull(from, projectLabel(item.project).takeIf { item.project.isNotBlank() }).joinToString(" · ").ifEmpty { item.kind.label },
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        listOfNotNull(relativeTime(item.createdAt), formatSize(item.size)).joinToString(" · "),
        color = PiCodeColors.Disabled,
        style = MaterialTheme.typography.labelMedium,
      )
    }
    if (item.kind.viewableHere) {
      TextButton(onClick = onViewHere) { Text("View here", color = PiCodeColors.Accent, style = MaterialTheme.typography.labelLarge) }
    }
  }
}

/** A small coloured tile naming the type; the colours come from the editor's palette. */
@Composable
private fun KindBadge(kind: ArtifactKind) {
  val (color, short) = when (kind) {
    ArtifactKind.Image -> PiCodeColors.Accent to "IMG"
    ArtifactKind.Page -> PiCodeColors.MarkAccent to "WEB"
    ArtifactKind.Document -> PiCodeColors.Accent to "DOC"
    ArtifactKind.Pdf -> PiCodeColors.Danger to "PDF"
    ArtifactKind.Sheet -> PiCodeColors.Added to "XLS"
    ArtifactKind.Slides -> PiCodeColors.MarkBody to "PPT"
    ArtifactKind.Video -> PiCodeColors.Muted to "VID"
    ArtifactKind.Audio -> PiCodeColors.Muted to "AUD"
    ArtifactKind.Other -> PiCodeColors.Disabled to "FILE"
  }
  val shape = RoundedCornerShape(10.dp)
  Box(Modifier.size(46.dp).clip(shape).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.5f), shape), contentAlignment = Alignment.Center) {
    Text(short, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
  }
}
