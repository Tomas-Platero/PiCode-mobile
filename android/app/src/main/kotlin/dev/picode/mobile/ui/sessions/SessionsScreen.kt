package dev.picode.mobile.ui.sessions

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.Dp
import dev.picode.mobile.sessions.SessionSections
import dev.picode.mobile.sessions.sessionSections
import dev.picode.mobile.sessions.isPinned
import dev.picode.mobile.ui.chat.NameField
import dev.picode.mobile.ui.chat.SheetAction
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import dev.picode.mobile.ui.components.Chip
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.SceneState
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import dev.picode.mobile.i18n.relativeTime
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.data.SessionStyle
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.NumericTextStyle
import dev.picode.mobile.ui.components.Offline
import dev.picode.mobile.ui.components.OfflineNotice
import dev.picode.mobile.ui.components.OfflineState
import androidx.compose.ui.draw.alpha
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
  link: LinkState,
  authed: Boolean,
  /** Set while the PC cannot be reached; the lists then show what it last said. */
  offline: Offline?,
  sessions: List<SessionInfo>,
  history: List<HistoryItem>,
  error: String?,
  onOpen: (String) -> Unit,
  onResume: (HistoryItem) -> Unit,
  onNew: () -> Unit,
  onRefresh: () -> Unit,
  onTogglePin: (String) -> Unit,
  onRename: (id: String, name: String) -> Unit,
  modifier: Modifier = Modifier,
  style: SessionStyle = SessionStyle.Cards,
  pins: Set<String> = emptySet(),
  transcripts: Map<String, String> = emptyMap(),
  /** Chats with a question for the person. */
  waiting: Set<String> = emptySet(),
  /** Another app sent something and it needs a chat. */
  sharing: Boolean = false,
  onDropShared: () -> Unit = {},
) {
  var actionsFor by rememberSaveable { mutableStateOf<String?>(null) }
  var refreshing by remember { mutableStateOf(false) }
  LaunchedEffect(sessions, history) { if (refreshing) refreshing = false }
  LaunchedEffect(refreshing) {
    if (refreshing) {
      delay(900)
      refreshing = false
    }
  }

  val ordered = remember(sessions, waiting) {
    sessions.sortedWith(compareByDescending<SessionInfo> { it.sessionId in waiting }.thenByDescending { it.running && !it.exited }.thenByDescending { it.lastActivity })
  }
  val repoOptions = remember(ordered, history) {
    (ordered.map { repoOf(it.cwd) } + history.map { repoOf(it.cwd) }).filter { it.isNotBlank() }.distinct().take(4)
  }
  var query by rememberSaveable { mutableStateOf("") }
  var activeFilter by rememberSaveable { mutableStateOf("all") }
  val needle = query.trim().lowercase()
  val matchesQuery: (String) -> Boolean = { text -> needle.isEmpty() || text.lowercase().contains(needle) }
  val filteredSessions = ordered.filter { session ->
    val title = session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd)
    val working = session.running && !session.exited
    val repo = repoOf(session.cwd)
    matchesQuery("$title ${session.cwd}") && when {
      activeFilter == "running" -> working
      activeFilter == "idle" -> !working
      activeFilter.startsWith("repo:") -> repo == activeFilter.removePrefix("repo:")
      else -> true
    }
  }
  val filteredHistory = if (activeFilter == "running") emptyList() else history.filter { item ->
    val repo = repoOf(item.cwd)
    matchesQuery("${item.title} ${item.cwd}") && (!activeFilter.startsWith("repo:") || repo == activeFilter.removePrefix("repo:"))
  }

  val sections = remember(filteredSessions, filteredHistory, pins, transcripts) {
    sessionSections(filteredSessions, filteredHistory, pins, transcripts)
  }

  actionsFor?.let { id ->
    val live = sessions.firstOrNull { it.sessionId == id }
    val stored = history.firstOrNull { it.id == id }
    if (live == null && stored == null) {
      actionsFor = null
    } else {
      SessionActionsSheet(
        title = live?.let { it.name?.takeIf(String::isNotBlank) ?: folderName(it.cwd) } ?: stored?.title.orEmpty(),
        // Only a chat the phone runs can take a new name from here.
        name = live?.takeIf { !it.exited && it.owner != SessionOwner.Editor }?.let { it.name.orEmpty() },
        pinned = isPinned(id, pins, transcripts),
        enabled = authed,
        onTogglePin = { onTogglePin(id); actionsFor = null },
        onRename = { onRename(id, it); actionsFor = null },
        onDismiss = { actionsFor = null },
      )
    }
  }

  Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.nav_sessions), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = PiCodeColors.Foreground)
        if (offline == null) ConnectionLine(link, authed)
      }
      PiScene(Scene.Wave, 62.dp)
    }

    val empty = sessions.isEmpty() && history.isEmpty()
    if (offline != null) {
      if (empty) {
        OfflineState(offline, Scene.Wave)
        return@Column
      }
      OfflineNotice(offline, Modifier.padding(top = 10.dp))
    }
    if (error != null && (offline == null || error != "Not connected.")) Text(localized(error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    if (sharing) {
      val shape = RoundedCornerShape(16.dp)
      Row(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(shape).background(PiCodeColors.Accent.copy(alpha = 0.14f))
          .border(1.dp, PiCodeColors.Accent.copy(alpha = 0.45f), shape).padding(start = 14.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(stringResource(R.string.share_title), color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
          Text(stringResource(R.string.share_hint), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        val cancel = stringResource(R.string.action_cancel)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClickLabel = cancel, onClick = onDropShared).semantics { contentDescription = cancel }, contentAlignment = Alignment.Center) {
          PiIcon(PiGlyph.Close, PiCodeColors.Muted, 16.dp)
        }
      }
    }

    SessionSearchField(query, onQuery = { query = it })
    Row(
      Modifier.padding(top = 9.dp).horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(7.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Chip(stringResource(R.string.filter_all), activeFilter == "all") { activeFilter = "all" }
      repoOptions.forEach { repo ->
        Chip(repo, activeFilter == "repo:$repo") { activeFilter = if (activeFilter == "repo:$repo") "all" else "repo:$repo" }
      }
      Chip(stringResource(R.string.sessions_filter_running), activeFilter == "running") { activeFilter = "running" }
      Chip(stringResource(R.string.sessions_filter_idle), activeFilter == "idle") { activeFilter = "idle" }
    }

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp).alpha(if (offline != null) 0.5f else 1f)) {
      PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
          refreshing = true
          if (offline != null) offline.onRetry() else onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
      ) {
        val noMatches = authed && (sessions.isNotEmpty() || history.isNotEmpty()) && filteredSessions.isEmpty() && filteredHistory.isEmpty()
        if (empty) {
          SceneState(Scene.Wave, if (authed) stringResource(R.string.sessions_empty) else stringResource(R.string.status_connecting))
        } else if (noMatches) {
          SceneState(Scene.Wave, stringResource(R.string.sessions_no_match))
        } else if (style == SessionStyle.List) {
          SessionSectionsList(
            sections,
            spacing = 4.dp,
            session = { SessionRow(it, waiting = it.sessionId in waiting, onClick = { if (authed) onOpen(it.sessionId) }, onLongClick = { actionsFor = it.sessionId }) },
            stored = { HistoryRow(it, onClick = { onResume(it) }, onLongClick = { actionsFor = it.id }, enabled = authed) },
          )
        } else {
          SessionSectionsList(
            sections,
            spacing = 8.dp,
            session = { SessionCard(it, waiting = it.sessionId in waiting, onClick = { if (authed) onOpen(it.sessionId) }, onLongClick = { actionsFor = it.sessionId }) },
            stored = { HistoryCard(it, onClick = { onResume(it) }, onLongClick = { actionsFor = it.id }, enabled = authed) },
          )
        }
      }
    }

    Button(
      onClick = onNew,
      enabled = authed,
      shape = RoundedCornerShape(12.dp),
      colors = ButtonDefaults.buttonColors(containerColor = PiCodeColors.Primary, contentColor = Color.White),
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(48.dp),
    ) {
      PiIcon(PiGlyph.Plus, Color.White, 18.dp)
      Text(stringResource(R.string.sessions_new), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
    }
  }
}

@Composable
private fun SessionSectionsList(
  sections: SessionSections,
  spacing: Dp,
  session: @Composable (SessionInfo) -> Unit,
  stored: @Composable (HistoryItem) -> Unit,
) {
  LazyColumn(verticalArrangement = Arrangement.spacedBy(spacing), contentPadding = PaddingValues(bottom = 24.dp)) {
    if (!sections.pinnedEmpty) {
      item(key = "pinned-header") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          PiIcon(PiGlyph.Pin, PiCodeColors.Muted, 14.dp, Modifier.padding(top = 6.dp))
          SectionLabel(stringResource(R.string.sessions_pinned))
        }
      }
      items(sections.pinnedSessions, key = { it.sessionId }) { session(it) }
      items(sections.pinnedHistory, key = { "h:" + it.id }) { stored(it) }
      if (sections.sessions.isNotEmpty()) item(key = "pinned-end") { Spacer(Modifier.height(8.dp)) }
    }
    items(sections.sessions, key = { it.sessionId }) { session(it) }
    if (sections.history.isNotEmpty()) {
      item(key = "history-header") { SectionLabel(stringResource(R.string.sessions_earlier)) }
      items(sections.history, key = { "h:" + it.id }) { stored(it) }
    }
  }
}

/** What a long press on a chat offers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionActionsSheet(
  title: String,
  /** Its current name, or null when it cannot be renamed from the phone. */
  name: String?,
  pinned: Boolean,
  enabled: Boolean,
  onTogglePin: () -> Unit,
  onRename: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(
      Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
      if (name != null) NameField(name, enabled, onRename)
      SheetAction(PiGlyph.Pin, stringResource(if (pinned) R.string.session_unpin else R.string.session_pin), onTogglePin)
    }
  }
}

@Composable
private fun SessionSearchField(query: String, onQuery: (String) -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  BasicTextField(
    value = query,
    onValueChange = onQuery,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = PiCodeColors.Foreground),
    cursorBrush = SolidColor(PiCodeColors.Primary),
    modifier = Modifier.padding(top = 10.dp).fillMaxWidth().height(40.dp).clip(shape)
      .background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(horizontal = 12.dp),
    decorationBox = { inner ->
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiGlyph.Search, PiCodeColors.Muted, 16.dp)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
          if (query.isEmpty()) {
            Text(stringResource(R.string.sessions_search_hint), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
          }
          inner()
        }
        if (query.isNotEmpty()) {
          Box(Modifier.size(24.dp).clip(CircleShape).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
            PiIcon(PiGlyph.Close, PiCodeColors.Muted, 13.dp)
          }
        }
      }
    },
  )
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = PiCodeColors.Muted,
    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 2.dp),
  )
}

@Composable
private fun ConnectionLine(link: LinkState, authed: Boolean) {
  val (color, label) =
    when {
      link is LinkState.Connected && authed -> PiCodeColors.Added to stringResource(R.string.conn_connected)
      link is LinkState.Connected || link is LinkState.Connecting -> PiCodeColors.Accent to stringResource(R.string.conn_connecting)
      link is LinkState.Failed -> PiCodeColors.Danger to stringResource(R.string.conn_offline)
      else -> PiCodeColors.Disabled to stringResource(R.string.conn_disconnected)
    }
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
    Box(Modifier.size(7.dp).clip(CircleShape).background(color))
    Text(label, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 7.dp))
  }
}

@Composable
private fun ExpandableTitle(
  title: String,
  style: androidx.compose.ui.text.TextStyle,
  fontWeight: FontWeight,
  expanded: Boolean,
  onToggle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val long = title.length > 56 || title.contains('\n')
  Row(modifier, verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      title,
      style = style,
      fontWeight = fontWeight,
      color = PiCodeColors.Foreground,
      maxLines = if (expanded) 8 else 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (long) {
      Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle).padding(top = 2.dp),
        contentAlignment = Alignment.Center,
      ) {
        PiIcon(if (expanded) PiGlyph.ChevronUp else PiGlyph.ChevronDown, PiCodeColors.Muted, 15.dp)
      }
    }
  }
}

@Composable
private fun SessionCard(session: SessionInfo, waiting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
  val working = session.running && !session.exited
  var expanded by rememberSaveable(session.sessionId) { mutableStateOf(false) }
  val shape = RoundedCornerShape(14.dp)
  val title = session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface)
      .border(1.dp, if (working) PiCodeColors.Accent.copy(alpha = 0.55f) else PiCodeColors.Border, shape)
      .pressable(onClick, onLongClick).padding(horizontal = 12.dp, vertical = 11.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Box(Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(if (session.exited) PiCodeColors.Disabled else if (working) PiCodeColors.Accent else PiCodeColors.Added))
      ExpandableTitle(title, MaterialTheme.typography.titleMedium, FontWeight.SemiBold, expanded, onToggle = { expanded = !expanded }, modifier = Modifier.weight(1f))
      if (session.owner == SessionOwner.Editor) PcBadge()
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 16.dp)) {
      Text(repoOf(session.cwd).ifBlank { folderName(session.cwd) }, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
      Text("·", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelMedium)
      Text(session.cwd, style = NumericTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
    SessionStatusRow(session, working, waiting, modifier = Modifier.padding(start = 16.dp))
  }
}

/** Compact row variant for the "List" sessions layout. */
@Composable
private fun SessionRow(session: SessionInfo, waiting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
  val working = session.running && !session.exited
  var expanded by rememberSaveable(session.sessionId) { mutableStateOf(false) }
  val shape = RoundedCornerShape(12.dp)
  val title = session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface)
      .border(1.dp, if (working) PiCodeColors.Accent.copy(alpha = 0.45f) else PiCodeColors.Border, shape)
      .pressable(onClick, onLongClick).padding(horizontal = 10.dp, vertical = 9.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(
      Modifier.padding(top = 1.dp).size(30.dp).clip(RoundedCornerShape(9.dp))
        .background(if (working) PiCodeColors.Accent.copy(alpha = 0.16f) else PiCodeColors.Surface),
      contentAlignment = Alignment.Center,
    ) {
      when {
        working -> WorkingDots()
        session.exited -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Disabled))
        else -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Added))
      }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpandableTitle(title, MaterialTheme.typography.titleSmall, FontWeight.SemiBold, expanded, onToggle = { expanded = !expanded }, modifier = Modifier.weight(1f))
        if (session.owner == SessionOwner.Editor) PcBadge()
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(repoOf(session.cwd).ifBlank { folderName(session.cwd) }, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        Text(session.cwd, style = NumericTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      }
      SessionStatusRow(session, working, waiting)
    }
  }
}

@Composable
private fun SessionStatusRow(session: SessionInfo, working: Boolean, waiting: Boolean, modifier: Modifier = Modifier) {
  val status =
    when {
      session.exited -> stringResource(R.string.session_ended)
      working -> stringResource(R.string.session_working)
      else -> stringResource(R.string.session_idle)
    }
  val time = session.lastActivity.takeIf { it > 0L }?.let { relativeTime(it) }
  Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (waiting) {
      Row(
        Modifier.clip(RoundedCornerShape(50)).background(PiCodeColors.WarningSoft).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        PiIcon(PiGlyph.Bell, PiCodeColors.ThinkingText, 12.dp)
        Text(stringResource(R.string.session_waiting), color = PiCodeColors.ThinkingText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
      }
    } else if (working) {
      Row(
        Modifier.clip(RoundedCornerShape(50)).background(PiCodeColors.Accent.copy(alpha = 0.14f))
          .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        WorkingDots()
        Text(status, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
      }
    } else {
      Text(status.trimEnd('.'), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
    }
    if (time != null) Text("· $time", color = PiCodeColors.Muted, style = NumericTextStyle)
  }
}

/** Three quiet bouncing dots saying the agent is working right now; still when motion is off. */
@Composable
private fun WorkingDots(color: Color = PiCodeColors.Accent) {
  val motion = rememberMotionAllowed()
  if (motion) {
    val transition = rememberInfiniteTransition(label = "working")
    val phase by transition.animateFloat(
      0f, (2 * PI).toFloat(),
      infiniteRepeatable(tween(1100, easing = LinearEasing)),
      label = "workingPhase",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
      repeat(3) { index ->
        val alpha = 0.3f + 0.7f * ((sin(phase - index * 0.9) + 1) / 2).toFloat()
        Box(Modifier.size(3.5.dp).clip(CircleShape).background(color.copy(alpha = alpha)))
      }
    }
  } else {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
      repeat(3) { Box(Modifier.size(3.5.dp).clip(CircleShape).background(color.copy(alpha = 0.55f))) }
    }
  }
}

/** Marks a conversation held by PiCode on the PC (the phone only reads it). */
@Composable
private fun PcBadge() {
  val shape = RoundedCornerShape(50)
  Text(
    stringResource(R.string.session_open_on_pc),
    color = PiCodeColors.Accent,
    style = MaterialTheme.typography.labelSmall,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.clip(shape).background(PiCodeColors.Accent.copy(alpha = 0.10f))
      .border(1.dp, PiCodeColors.Border, shape).padding(horizontal = 7.dp, vertical = 2.dp),
  )
}

@Composable
private fun HistoryCard(item: HistoryItem, onClick: () -> Unit, onLongClick: () -> Unit, enabled: Boolean) {
  val shape = RoundedCornerShape(14.dp)
  var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .pressable(onClick, onLongClick, enabled).padding(horizontal = 12.dp, vertical = 11.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    ExpandableTitle(item.title, MaterialTheme.typography.titleSmall, FontWeight.SemiBold, expanded, onToggle = { expanded = !expanded })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(repoOf(item.cwd).ifBlank { folderName(item.cwd) }, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
      Text("·", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelSmall)
      Text(item.cwd, style = NumericTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      relativeTime(item.modified)?.let { Text(it, color = PiCodeColors.Muted, style = NumericTextStyle) }
    }
  }
}

/** Compact row variant for the stored history in the "List" sessions layout. */
@Composable
private fun HistoryRow(item: HistoryItem, onClick: () -> Unit, onLongClick: () -> Unit, enabled: Boolean) {
  var expanded by rememberSaveable(item.id) { mutableStateOf(false) }
  Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PiCodeColors.Surface)
      .border(1.dp, PiCodeColors.Border, RoundedCornerShape(12.dp))
      .pressable(onClick, onLongClick, enabled).padding(horizontal = 10.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    ExpandableTitle(item.title, MaterialTheme.typography.titleSmall, FontWeight.Medium, expanded, onToggle = { expanded = !expanded })
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(repoOf(item.cwd).ifBlank { folderName(item.cwd) }, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
      Text(item.cwd, style = NumericTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      relativeTime(item.modified)?.let { Text(it, color = PiCodeColors.Muted, style = NumericTextStyle) }
    }
  }
}

internal fun repoOf(cwd: String): String {
  val clean = cwd.trimEnd('\\', '/')
  val folder = clean.substringAfterLast('\\').substringAfterLast('/')
  return folder.ifEmpty { clean }
}

private fun folderName(cwd: String) = repoOf(cwd)

/** Tap opens, a long press offers the rest; screen readers hear that there is more. */
@Composable
private fun Modifier.pressable(onClick: () -> Unit, onLongClick: () -> Unit, enabled: Boolean = true): Modifier {
  val label = stringResource(R.string.chat_more_actions)
  return combinedClickable(onLongClickLabel = label, onLongClick = onLongClick) { if (enabled) onClick() }
}
