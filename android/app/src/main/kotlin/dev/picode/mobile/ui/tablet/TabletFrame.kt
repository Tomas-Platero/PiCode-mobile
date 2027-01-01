package dev.picode.mobile.ui.tablet

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.AppViewModel
import dev.picode.mobile.R
import dev.picode.mobile.UiState
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.i18n.relativeTime
import dev.picode.mobile.nav.Section
import dev.picode.mobile.nav.section
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.tasks.PiTask
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.NumericTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

/**
 * Wide-screen layout (tablets and foldables >= 768 dp): a persistent rail with the PC state,
 * new session and the conversation list; the current screen in the centre; and an inspector on
 * the right for background tasks, live logs and machine telemetry. Lists and the inspector keep
 * their fold state across visits.
 */
@Composable
fun TabletFrame(vm: AppViewModel, ui: UiState, session: SessionInfo?, content: @Composable () -> Unit) {
  var railCollapsed by rememberSaveable { mutableStateOf(false) }
  var inspectorOpen by rememberSaveable { mutableStateOf(true) }
  Row(Modifier.fillMaxSize().background(PiCodeColors.Background)) {
    TabletRail(vm, ui, collapsed = railCollapsed, onToggle = { railCollapsed = !railCollapsed })
    Box(Modifier.weight(1f).fillMaxHeight()) { content() }
    if (inspectorOpen) {
      TabletInspector(vm, ui, onCollapse = { inspectorOpen = false })
    } else {
      Box(
        Modifier.width(44.dp).fillMaxHeight().background(PiCodeColors.Sidebar)
          .border(1.dp, PiCodeColors.Border)
          .clickable { inspectorOpen = true }.padding(vertical = 12.dp),
        contentAlignment = Alignment.TopCenter,
      ) {
        val expandLabel = stringResource(R.string.inspector_expand)
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
          PiIcon(PiGlyph.ChevronRight, PiCodeColors.Muted, 18.dp)
          Text(
            stringResource(R.string.inspector_title),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.semantics { contentDescription = expandLabel },
          )
        }
      }
    }
  }
}

@Composable
private fun TabletRail(vm: AppViewModel, ui: UiState, collapsed: Boolean, onToggle: () -> Unit) {
  val width = if (collapsed) 64.dp else 268.dp
  Column(
    Modifier.width(width).fillMaxHeight().background(PiCodeColors.Sidebar)
      .border(1.dp, PiCodeColors.Border).padding(vertical = 10.dp),
  ) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 8.dp else 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (!collapsed) {
        Text("PiCode", color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        PiScene(Scene.Wave, 42.dp)
      }
      val toggleLabel = stringResource(if (collapsed) R.string.inspector_expand else R.string.inspector_collapse)
      Box(
        Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(PiCodeColors.Surface)
          .border(1.dp, PiCodeColors.Border, RoundedCornerShape(9.dp))
          .semantics { contentDescription = toggleLabel }
          .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
      ) { PiIcon(if (collapsed) PiGlyph.ChevronRight else PiGlyph.Back, PiCodeColors.Muted, 16.dp) }
    }

    if (!collapsed) {
      Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val connected = ui.link is LinkState.Connected && ui.authed && !ui.bridgeStopped
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (connected) PiCodeColors.Added else PiCodeColors.Warning))
        Text(
          stringResource(if (connected) R.string.conn_connected else if (ui.linkLost) R.string.conn_offline else R.string.status_connecting),
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.labelSmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    val plusShape = RoundedCornerShape(10.dp)
    Row(
      Modifier.padding(horizontal = if (collapsed) 10.dp else 14.dp).padding(top = 4.dp).fillMaxWidth()
        .clip(plusShape).background(PiCodeColors.Primary)
        .clickable { vm.goTo(Section.Sessions); vm.newSession() }.padding(horizontal = 10.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      PiIcon(PiGlyph.Plus, Color.White, 17.dp)
      if (!collapsed) Text(stringResource(R.string.sessions_new), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
    }

    if (!collapsed) {
      LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (ui.sessions.isNotEmpty()) {
          item { RailLabel(stringResource(R.string.nav_sessions)) }
          items(ui.sessions, key = { it.sessionId }) { info ->
            RailSessionRow(
              title = info.name?.takeIf { it.isNotBlank() } ?: folderOf(info.cwd),
              meta = listOfNotNull(
                folderOf(info.cwd),
                if (info.running && !info.exited) stringResource(R.string.sessions_filter_running) else stringResource(R.string.sessions_filter_idle),
              ).joinToString(" · "),
              active = ui.currentSession == info.sessionId,
              working = info.running && !info.exited,
              onClick = { vm.goTo(Section.Sessions); vm.openSession(info.sessionId) },
            )
          }
        }
        if (ui.history.isNotEmpty()) {
          item { RailLabel(stringResource(R.string.sessions_earlier)) }
          items(ui.history.take(20), key = { "h:" + it.id }) { item ->
            RailSessionRow(
              title = item.title,
              meta = listOfNotNull(folderOf(item.cwd), relativeTime(item.modified)).joinToString(" · "),
              active = false,
              working = false,
              onClick = { vm.goTo(Section.Sessions); vm.resume(item) },
            )
          }
        }
      }
    } else {
      Box(Modifier.weight(1f))
    }

    // Section navigation at the foot of the rail; the same destinations as the phone bottom bar.
    Column(Modifier.fillMaxWidth().padding(horizontal = if (collapsed) 8.dp else 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      NavItem(PiGlyph.List, stringResource(R.string.nav_sessions), ui.section == Section.Sessions, collapsed) { vm.goTo(Section.Sessions) }
      NavItem(PiGlyph.Library, stringResource(R.string.nav_library), ui.section == Section.Artifacts, collapsed) { vm.goTo(Section.Artifacts) }
      NavItem(PiGlyph.Clock, stringResource(R.string.nav_performance), ui.section == Section.Performance, collapsed) { vm.goTo(Section.Performance) }
      NavItem(PiGlyph.Bulb, stringResource(R.string.nav_memory), ui.section == Section.Memory, collapsed) { vm.goTo(Section.Memory) }
      NavItem(PiGlyph.Cube, stringResource(R.string.nav_settings), ui.section == Section.Settings, collapsed) { vm.goTo(Section.Settings) }
    }
  }
}

@Composable
private fun RailLabel(text: String) {
  Text(
    text.uppercase(),
    color = PiCodeColors.Muted,
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(start = 14.dp, top = 8.dp, bottom = 4.dp),
  )
}

@Composable
private fun RailSessionRow(title: String, meta: String, active: Boolean, working: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(10.dp)
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 6.dp).clip(shape)
      .background(if (active) PiCodeColors.Accent.copy(alpha = 0.16f) else Color.Transparent)
      .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(Modifier.size(6.dp).clip(CircleShape).background(if (working) PiCodeColors.Accent else PiCodeColors.Added))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodySmall, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(meta, color = PiCodeColors.Muted, style = NumericTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

@Composable
private fun NavItem(icon: PiGlyph, label: String, active: Boolean, collapsed: Boolean, onClick: () -> Unit) {
  val tint = if (active) PiCodeColors.Accent else PiCodeColors.Muted
  Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp))
      .background(if (active) PiCodeColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
      .clickable(onClick = onClick).padding(horizontal = if (collapsed) 10.dp else 10.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    PiIcon(icon, tint, 17.dp)
    if (!collapsed) Text(label, color = if (active) PiCodeColors.Accent else PiCodeColors.Foreground, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun TabletInspector(vm: AppViewModel, ui: UiState, onCollapse: () -> Unit) {
  val tasks = ui.chat.tasks
  val detail = ui.chat.taskDetail
  Column(
    Modifier.width(296.dp).fillMaxHeight().background(PiCodeColors.Sidebar).border(1.dp, PiCodeColors.Border)
      .verticalScroll(rememberScrollState()).padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val collapseLabel = stringResource(R.string.inspector_collapse)
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(stringResource(R.string.inspector_title), color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      Box(
        Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(PiCodeColors.Surface)
          .border(1.dp, PiCodeColors.Border, RoundedCornerShape(8.dp))
          .semantics { contentDescription = collapseLabel }
          .clickable(onClick = onCollapse),
        contentAlignment = Alignment.Center,
      ) { PiIcon(PiGlyph.Close, PiCodeColors.Muted, 14.dp) }
    }

    InspectorCard(stringResource(R.string.inspector_tasks)) {
      if (tasks.running.isEmpty() && tasks.finished.isEmpty()) {
        Text("—", color = PiCodeColors.Muted, style = NumericTextStyle)
      } else {
        tasks.running.forEach { TaskLine(it, now = System.currentTimeMillis()) { vm.openTaskDetail(it) } }
        if (tasks.finished.isNotEmpty()) {
          Text(stringResource(R.string.tasks_finished), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
          tasks.finished.forEach { TaskLine(it, now = System.currentTimeMillis()) { vm.openTaskDetail(it) } }
        }
      }
    }

    InspectorCard(stringResource(R.string.inspector_logs)) {
      val text = detail?.content?.trim().orEmpty()
      if (text.isEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          PiIcon(PiGlyph.Terminal, PiCodeColors.Muted, 15.dp)
          Text(detail?.let { stringResource(if (it.loading) R.string.tasks_detail_loading else R.string.tasks_detail_empty) } ?: stringResource(R.string.inspector_no_logs), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
        }
      } else {
        Text(
          text.takeLast(6_000),
          style = CodeTextStyle,
          color = PiCodeColors.Foreground,
          modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(PiCodeColors.CodePanel)
            .border(1.dp, PiCodeColors.Border, RoundedCornerShape(8.dp)).padding(8.dp),
        )
      }
    }

    InspectorCard(stringResource(R.string.inspector_telemetry)) {
      val latest = ui.performance.latest
      if (latest == null) {
        Text("—", color = PiCodeColors.Muted, style = NumericTextStyle)
      } else {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          TelemetryValue(stringResource(R.string.perf_processor), "${latest.cpuPercent.toInt()}%")
          TelemetryValue(stringResource(R.string.perf_memory), "${latest.memoryPercent.toInt()}%")
        }
        Text(
          stringResource(R.string.perf_memory_in_use, dev.picode.mobile.performance.formatMemory(latest.memoryUsed, java.util.Locale.getDefault()), dev.picode.mobile.performance.formatMemory(latest.memoryTotal, java.util.Locale.getDefault())),
          color = PiCodeColors.Muted,
          style = NumericTextStyle,
          modifier = Modifier.padding(top = 6.dp),
        )
      }
    }
    if (detail != null) {
      Text(
        stringResource(R.string.inspector_close),
        color = PiCodeColors.Accent,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clickable { vm.closeTaskDetail() },
      )
    }
  }
}

@Composable
private fun InspectorCard(title: String, content: @Composable () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(title.uppercase(), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    content()
  }
}

@Composable
private fun TelemetryValue(label: String, value: String) {
  Column {
    Text(label, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
    Text(value, color = PiCodeColors.Foreground, style = NumericTextStyle, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun TaskLine(task: PiTask, now: Long, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(7.dp),
  ) {
    Box(Modifier.padding(top = 5.dp).size(6.dp).clip(CircleShape).background(if (task.state == dev.picode.mobile.tasks.TaskState.Running) PiCodeColors.Accent else PiCodeColors.Muted))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
      Text(task.title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      val elapsed = dev.picode.mobile.tasks.durationOf(task.startedAt, task.endedAt, now)?.let { "${it.first}${if (it.unit == dev.picode.mobile.tasks.DurationUnit.Seconds) "s" else if (it.unit == dev.picode.mobile.tasks.DurationUnit.Minutes) "m" else "h"}" }
      Text(listOfNotNull(elapsed).joinToString(" · ").ifEmpty { task.activity }, color = PiCodeColors.Muted, style = NumericTextStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
  }
}

private fun folderOf(cwd: String): String {
  val clean = cwd.trimEnd('\\', '/')
  return clean.substringAfterLast('\\').substringAfterLast('/').ifEmpty { clean }
}
