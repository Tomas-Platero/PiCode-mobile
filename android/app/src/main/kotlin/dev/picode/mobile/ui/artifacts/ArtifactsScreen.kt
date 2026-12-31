package dev.picode.mobile.ui.artifacts

import dev.picode.mobile.ui.components.SceneState
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.i18n.localized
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import dev.picode.mobile.i18n.relativeTime
import dev.picode.mobile.ui.components.Chip
import dev.picode.mobile.ui.components.Offline
import dev.picode.mobile.ui.components.OfflineNotice
import dev.picode.mobile.ui.components.OfflineState
import androidx.compose.ui.draw.alpha
import dev.picode.mobile.ui.theme.PiCodeColors

/** The files PiCode made in sessions on the PC, with a viewer on top while one is open. */
@Composable
fun ArtifactsScreen(
  state: ArtifactsState,
  authed: Boolean,
  offline: Offline?,
  onBack: () -> Unit,
  onFilter: (String?) -> Unit,
  onOpen: (ArtifactItem) -> Unit,
  onViewHere: (ArtifactItem) -> Unit,
  onShare: (ArtifactItem) -> Unit,
  onLaunched: () -> Unit,
  onShared: () -> Unit,
  onShareFailed: () -> Unit,
  onNoApp: () -> Unit,
  onRetry: () -> Unit,
  onCloseViewer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  // The file arrived: hand it to the app the person asked for, or to the share sheet.
  LaunchedEffect(state.opened, state.mode) {
    val file = state.opened ?: return@LaunchedEffect
    when (state.mode) {
      OpenMode.Default -> if (ArtifactFiles.openDefault(context, file)) onLaunched() else onNoApp()
      OpenMode.Share -> if (ArtifactFiles.share(context, file)) onShared() else onShareFailed()
      OpenMode.Here -> Unit
    }
  }
  if (state.showViewer) {
    BackHandler(onBack = onCloseViewer)
    val name = state.opened?.name ?: state.items?.firstOrNull { it.id == state.opening }?.name ?: stringResource(R.string.file_default_name)
    ArtifactViewer(name = name, file = state.opened, notice = state.notice, onBack = onCloseViewer, modifier = modifier)
    return
  }
  BackHandler(onBack = onBack)

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.nav_artifacts), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      if (!state.items.isNullOrEmpty()) PiScene(Scene.Filing, 64.dp, Modifier.padding(end = 4.dp))
      if (offline == null) TextButton(onClick = onRetry, enabled = authed && !state.loading) { Text(stringResource(R.string.action_refresh), color = PiCodeColors.Accent) }
    }
    Text(
      stringResource(R.string.art_subtitle),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.bodyMedium,
    )
    if (state.opening != null && state.mode != OpenMode.Here) Text(stringResource(R.string.status_opening), color = PiCodeColors.Accent, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
    if (offline != null && state.items != null) OfflineNotice(offline, Modifier.padding(top = 10.dp))
    if (state.error != null && authed) Text(localized(state.error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    val items = state.items
    val projects = remember(items) { items?.let(::projectsOf).orEmpty() }
    if (projects.size > 1) ProjectChips(projects, state.project, onFilter)

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp).alpha(if (offline != null && items != null) 0.5f else 1f)) {
      val shown = items?.let { filterByProject(it, state.project) }
      when {
        shown == null && offline != null -> OfflineState(offline, Scene.Filing)
        shown == null -> SceneState(Scene.Filing, if (state.loading || authed) stringResource(R.string.art_loading) else stringResource(R.string.status_connecting))
        shown.isEmpty() -> ArtifactsEmpty(onRefresh = onRetry, onSessions = onBack, refreshEnabled = authed && !state.loading)
        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(shown, key = { it.id }) {
            ArtifactCard(it, onClick = { onOpen(it) }, onViewHere = { onViewHere(it) }, onShare = { onShare(it) })
          }
        }
      }
    }
  }
}

/** Empty state: the robot with its filing drawer, a quiet line and two ways forward. */
@Composable
private fun ArtifactsEmpty(onRefresh: () -> Unit, onSessions: () -> Unit, refreshEnabled: Boolean) {
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    PiScene(Scene.Filing, 148.dp)
    Text(
      stringResource(R.string.art_empty),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.bodyLarge,
      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
      modifier = Modifier.padding(top = 10.dp),
    )
    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      EmptyAction(stringResource(R.string.action_refresh), enabled = refreshEnabled, onClick = onRefresh)
      EmptyAction(stringResource(R.string.nav_sessions), enabled = true, onClick = onSessions)
    }
  }
}

@Composable
private fun EmptyAction(label: String, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Box(
    Modifier.clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
  ) {
    Text(label, color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
private fun ProjectChips(projects: List<String>, selected: String?, onFilter: (String?) -> Unit) {
  Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Chip(stringResource(R.string.art_filter_all), selected == null) { onFilter(null) }
    projects.forEach { Chip(localized(projectLabel(it)), selected == it) { onFilter(it) } }
  }
}

@Composable
private fun ArtifactCard(item: ArtifactItem, onClick: () -> Unit, onViewHere: () -> Unit, onShare: () -> Unit) {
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
        listOfNotNull(from, projectLabel(item.project).takeIf { item.project.isNotBlank() }).joinToString(" · ").ifEmpty { stringResource(item.kind.label) },
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        listOfNotNull(relativeTime(item.createdAt), formatSize(item.size, java.util.Locale.getDefault())).joinToString(" · "),
        color = PiCodeColors.Disabled,
        style = MaterialTheme.typography.labelMedium,
      )
    }
    if (item.kind.viewableHere) {
      TextButton(onClick = onViewHere) { Text(stringResource(R.string.action_view_here), color = PiCodeColors.Accent, style = MaterialTheme.typography.labelLarge) }
    }
    TextButton(onClick = onShare) { Text(stringResource(R.string.action_share), color = PiCodeColors.Accent, style = MaterialTheme.typography.labelLarge) }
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
