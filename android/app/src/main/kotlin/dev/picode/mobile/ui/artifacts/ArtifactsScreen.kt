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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.artifacts.ArtifactKind
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.artifacts.ArtifactsState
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.picode.mobile.artifacts.fileGlyph
import dev.picode.mobile.artifacts.canViewHere
import dev.picode.mobile.artifacts.groupByAge
import dev.picode.mobile.artifacts.kindCounts
import dev.picode.mobile.artifacts.visibleItems
import dev.picode.mobile.ui.chat.SheetAction
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.SearchField

/** The library: every file PiCode made in sessions on the PC, with a viewer on top while one is open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtifactsScreen(
  state: ArtifactsState,
  authed: Boolean,
  offline: Offline?,
  onBack: () -> Unit,
  onProject: (String?) -> Unit,
  onKind: (ArtifactKind?) -> Unit,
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
  // Kept above the viewer, so closing a file comes back to the same place of the same search.
  var query by rememberSaveable { mutableStateOf("") }
  var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
  var refreshing by remember { mutableStateOf(false) }
  val list = rememberLazyListState()
  LaunchedEffect(state.loading) { if (!state.loading) refreshing = false }

  if (state.showViewer) {
    BackHandler(onBack = onCloseViewer)
    val name = state.opened?.name ?: state.items?.firstOrNull { it.id == state.opening }?.name ?: stringResource(R.string.file_default_name)
    ArtifactViewer(name = name, file = state.opened, notice = state.notice, onBack = onCloseViewer, modifier = modifier)
    return
  }
  BackHandler(onBack = onBack)

  val items = state.items
  val filter = { change: () -> Unit -> change(); list.requestScrollToItem(0) }

  items?.firstOrNull { it.id == actionsFor }?.let { item ->
    FileActionsSheet(
      item,
      enabled = authed,
      onOpen = { actionsFor = null; onOpen(item) },
      onViewHere = { actionsFor = null; onViewHere(item) },
      onShare = { actionsFor = null; onShare(item) },
      onDismiss = { actionsFor = null },
    )
  }

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.nav_library), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      if (!items.isNullOrEmpty()) PiScene(Scene.Filing, 62.dp)
    }
    if (items.isNullOrEmpty()) Text(stringResource(R.string.art_subtitle), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
    if (offline != null && items != null) OfflineNotice(offline, Modifier.padding(top = 10.dp))
    if (state.error != null && authed) Text(localized(state.error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    if (!items.isNullOrEmpty()) {
      SearchField(query, stringResource(R.string.lib_search_hint), onQuery = { filter { query = it } })
      val inProject = remember(items, state.project) { visibleItems(items, state.project, null, "") }
      val kinds = remember(inProject) { kindCounts(inProject) }
      val projects = remember(items) { projectsOf(items) }
      if (kinds.size > 1 || state.kind != null) {
        ChipRow {
          Chip("${stringResource(R.string.art_filter_all)} · ${inProject.size}", state.kind == null) { filter { onKind(null) } }
          kinds.forEach { (kind, count) -> Chip("${stringResource(kind.label)} · $count", state.kind == kind) { filter { onKind(if (state.kind == kind) null else kind) } } }
        }
      }
      if (projects.size > 1) {
        ChipRow {
          Chip(stringResource(R.string.lib_all_projects), state.project == null) { filter { onProject(null) } }
          projects.forEach { Chip(localized(projectLabel(it)), state.project == it) { filter { onProject(if (state.project == it) null else it) } } }
        }
      }
    }

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).alpha(if (offline != null && items != null) 0.5f else 1f)) {
      PullToRefreshBox(
        isRefreshing = refreshing && state.loading,
        onRefresh = {
          refreshing = true
          if (offline != null) offline.onRetry() else onRetry()
        },
        modifier = Modifier.fillMaxSize(),
      ) {
        val shown = remember(items, state.project, state.kind, query) { items?.let { visibleItems(it, state.project, state.kind, query) } }
        when {
          shown == null && offline != null -> OfflineState(offline, Scene.Filing)
          shown == null -> SceneState(Scene.Filing, if (state.loading || authed) stringResource(R.string.art_loading) else stringResource(R.string.status_connecting))
          items.isNullOrEmpty() -> ArtifactsEmpty(onRefresh = onRetry, onSessions = onBack, refreshEnabled = authed && !state.loading)
          shown.isEmpty() -> SceneState(Scene.Filing, stringResource(R.string.lib_no_match))
          else -> LazyColumn(Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            groupByAge(shown).forEach { (age, files) ->
              item(key = age.name) {
                Text(stringResource(age.label), style = MaterialTheme.typography.labelLarge, color = PiCodeColors.Muted, modifier = Modifier.padding(top = 8.dp, start = 2.dp))
              }
              items(files, key = { it.id }) {
                FileCard(it, opening = it.id == state.opening, enabled = authed, onClick = { onOpen(it) }, onMore = { actionsFor = it.id })
              }
            }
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
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
  Row(Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp), content = content)
}

/** One file: the name gets the whole width; everything but opening it lives behind the dots or a long press. */
@Composable
private fun FileCard(item: ArtifactItem, opening: Boolean, enabled: Boolean, onClick: () -> Unit, onMore: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  val more = stringResource(R.string.lib_more)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, if (opening) PiCodeColors.Accent else PiCodeColors.Border, shape)
      .combinedClickable(enabled = enabled, onLongClickLabel = more, onLongClick = onMore, onClick = onClick).padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    KindBadge(item)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(item.name, color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (item.sessionTitle.isNotBlank()) {
        Text(item.sessionTitle, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      Text(
        if (opening) stringResource(R.string.status_opening) else fileFacts(item),
        color = if (opening) PiCodeColors.Accent else PiCodeColors.Muted,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onMore).semantics { contentDescription = more }, contentAlignment = Alignment.Center) {
      PiIcon(PiGlyph.More, PiCodeColors.Muted, 20.dp)
    }
  }
}

/** "2 h ago · 8.1 KB · PiCode"; the project goes last, as it is the one that can be long. */
@Composable
private fun fileFacts(item: ArtifactItem): String =
  listOfNotNull(
    relativeTime(item.createdAt),
    formatSize(item.size, java.util.Locale.getDefault()),
    item.project.takeIf { it.isNotBlank() }?.let { projectLabel(it) },
  ).joinToString(" · ")

/** What the dots of a file offer, under its full name. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FileActionsSheet(item: ArtifactItem, enabled: Boolean, onOpen: () -> Unit, onViewHere: () -> Unit, onShare: () -> Unit, onDismiss: () -> Unit) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KindBadge(item)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(item.name, color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
          if (item.sessionTitle.isNotBlank()) Text(item.sessionTitle, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
          Text("${stringResource(item.kind.label)} · ${fileFacts(item)}", color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
        }
      }
      if (enabled) {
        SheetAction(PiGlyph.External, stringResource(R.string.lib_open), onOpen)
        if (canViewHere(item.name)) SheetAction(PiGlyph.Book, stringResource(R.string.action_view_here), onViewHere)
        SheetAction(PiGlyph.Share, stringResource(R.string.action_share), onShare)
      }
    }
  }
}

/** A small coloured tile with the icon of the file's type; the colours come from the editor's palette. */
@Composable
private fun KindBadge(item: ArtifactItem) {
  val color = when (item.kind) {
    ArtifactKind.Image -> PiCodeColors.Warning
    ArtifactKind.Document -> PiCodeColors.Accent
    ArtifactKind.Page -> PiCodeColors.MarkAccent
    ArtifactKind.Pdf -> PiCodeColors.Danger
    ArtifactKind.Sheet -> PiCodeColors.Added
    ArtifactKind.Slides -> PiCodeColors.MarkBody
    ArtifactKind.Video, ArtifactKind.Audio -> PiCodeColors.Muted
    ArtifactKind.Other -> PiCodeColors.Disabled
  }
  val shape = RoundedCornerShape(10.dp)
  Box(Modifier.size(44.dp).clip(shape).background(color.copy(alpha = 0.14f)).border(1.dp, color.copy(alpha = 0.5f), shape), contentAlignment = Alignment.Center) {
    PiIcon(fileGlyph(item.name, item.kind), color, 24.dp)
  }
}
