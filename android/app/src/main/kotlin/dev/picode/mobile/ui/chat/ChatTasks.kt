package dev.picode.mobile.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.tasks.DurationUnit
import dev.picode.mobile.tasks.PiTask
import dev.picode.mobile.tasks.TaskDetailState
import dev.picode.mobile.tasks.TaskKind
import dev.picode.mobile.tasks.TaskState
import dev.picode.mobile.tasks.TasksState
import dev.picode.mobile.tasks.durationOf
import dev.picode.mobile.tasks.kindLabelRes
import dev.picode.mobile.tasks.stateLabelRes
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.delay

/**
 * The tasks and agents of the conversation on screen, in a quiet strip above the composer.
 * Hidden when there are none: they belong to this session and last as long as their work.
 * Tapping a row opens its live output or transcript.
 */
@Composable
fun SessionTasksPanel(tasks: TasksState, onOpenTask: (PiTask) -> Unit) {
  if (!tasks.loaded || (tasks.running.isEmpty() && tasks.finished.isEmpty())) return
  var expanded by rememberSaveable { mutableStateOf(true) }
  var now by remember { mutableStateOf(System.currentTimeMillis()) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(1_000)
      now = System.currentTimeMillis()
    }
  }
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 4.dp)
      .clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape),
  ) {
    Row(
      Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PiIcon(PiGlyph.List, PiCodeColors.Accent, 17.dp)
      Spacer(Modifier.width(9.dp))
      Text(
        stringResource(R.string.nav_tasks),
        color = PiCodeColors.Foreground,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.width(10.dp))
      Text(
        summary(tasks),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      PiIcon(if (expanded) PiGlyph.ChevronDown else PiGlyph.ChevronRight, PiCodeColors.Muted, 18.dp)
    }
    if (expanded) {
      Column(
        Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState())
          .padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        tasks.running.forEach { ChatTaskRow(it, now) { onOpenTask(it) } }
        if (tasks.finished.isNotEmpty()) {
          if (tasks.running.isNotEmpty()) {
            Text(
              stringResource(R.string.tasks_finished),
              color = PiCodeColors.Muted,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.padding(top = 2.dp),
            )
          }
          tasks.finished.forEach { ChatTaskRow(it, now) { onOpenTask(it) } }
        }
      }
    }
  }
}

/** The sheet that follows one task: a job's live output or what an agent is doing and has done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailSheet(detail: TaskDetailState, onClose: () -> Unit) {
  ModalBottomSheet(
    onDismissRequest = onClose,
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(
      Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(PiCodeColors.Accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) { PiIcon(if (detail.kind == TaskKind.Job) PiGlyph.Terminal else PiGlyph.List, PiCodeColors.Accent, 19.dp) }
        Column(Modifier.weight(1f)) {
          Text(
            detail.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = PiCodeColors.Foreground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
          Text(stringResource(kindLabelRes(detail.kind)), style = MaterialTheme.typography.labelSmall, color = PiCodeColors.Muted)
        }
      }
      val shape = RoundedCornerShape(16.dp)
      Box(
        Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 420.dp)
          .clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorder, shape),
      ) {
        when {
          !detail.available -> Text(
            stringResource(R.string.tasks_detail_unavailable),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(14.dp),
          )
          detail.content.isBlank() -> Text(
            stringResource(if (detail.loading) R.string.tasks_detail_loading else R.string.tasks_detail_empty),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(14.dp),
          )
          else -> SelectionContainer {
            Text(
              detail.content,
              color = PiCodeColors.Foreground,
              style = MaterialTheme.typography.bodySmall,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun summary(tasks: TasksState): String {
  val parts = buildList {
    if (tasks.running.isNotEmpty()) add(stringResource(R.string.tasks_summary_running, tasks.running.size))
    if (tasks.finished.isNotEmpty()) add(stringResource(R.string.tasks_summary_finished, tasks.finished.size))
  }
  return parts.joinToString(" · ")
}

@Composable
private fun ChatTaskRow(task: PiTask, now: Long, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(vertical = 2.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(Modifier.padding(top = 5.dp, end = 8.dp).size(7.dp).clip(CircleShape).background(taskColor(task.state)))
    Column(Modifier.weight(1f)) {
      Text(
        task.title,
        color = PiCodeColors.Foreground,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        metaLine(task, now),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelSmall,
      )
      if (task.activity.isNotBlank()) {
        Text(
          task.activity,
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.bodySmall,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
    PiIcon(PiGlyph.ChevronRight, PiCodeColors.Muted, 16.dp)
  }
}

private fun taskColor(state: TaskState): Color = when (state) {
  TaskState.Running -> PiCodeColors.Accent
  TaskState.Queued, TaskState.Waiting -> PiCodeColors.Warning
  TaskState.Done -> PiCodeColors.Added
  TaskState.Failed -> PiCodeColors.Danger
  TaskState.Stopped -> PiCodeColors.Muted
}

@Composable
private fun metaLine(task: PiTask, now: Long): String {
  val duration = durationOf(task.startedAt, task.endedAt, now)?.let { value ->
    when (value.unit) {
      DurationUnit.Seconds -> stringResource(R.string.tasks_duration_seconds, value.first.toInt())
      DurationUnit.Minutes -> stringResource(R.string.tasks_duration_minutes, value.first.toInt())
      DurationUnit.Hours -> stringResource(R.string.tasks_duration_hours, value.first.toInt(), value.second.toInt())
    }
  }
  return listOfNotNull(stringResource(stateLabelRes(task.state)), stringResource(kindLabelRes(task.kind)), duration).joinToString(" · ")
}
