package dev.picode.mobile.ui.performance

import java.util.Locale
import androidx.compose.ui.res.pluralStringResource
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.performance.Level
import dev.picode.mobile.performance.PerformanceState
import dev.picode.mobile.performance.ProcessFilter
import dev.picode.mobile.performance.ProcessInfo
import dev.picode.mobile.performance.ProcessKind
import dev.picode.mobile.performance.ProcessSort
import dev.picode.mobile.performance.badgeLetter
import dev.picode.mobile.performance.formatCpu
import dev.picode.mobile.performance.formatMemory
import dev.picode.mobile.performance.lookAlikes
import dev.picode.mobile.performance.programCpuLevel
import dev.picode.mobile.performance.programMemoryLevel
import dev.picode.mobile.performance.totalsOf
import dev.picode.mobile.performance.visible
import dev.picode.mobile.ui.components.Chip
import dev.picode.mobile.ui.theme.PiCodeColors

private fun levelColor(level: Level, normal: Color): Color = when (level) {
  Level.Normal -> normal
  Level.Warning -> PiCodeColors.Warning
  Level.Critical -> PiCodeColors.Danger
}

/** stringResource(R.string.proc_title): every program PiCode's editor started, read only. */
@Composable
fun ProcessesSection(state: PerformanceState, onFilter: (ProcessFilter) -> Unit, onSort: (ProcessSort) -> Unit) {
  Column(Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.proc_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    val items = state.processes
    if (items == null) {
      Note(stringResource(R.string.proc_loading))
      return@Column
    }
    if (!state.processesAvailable) {
      Note(stringResource(R.string.proc_unavailable))
      return@Column
    }
    val totals = totalsOf(items)
    Text(
      "${pluralStringResource(R.plurals.proc_count, totals.count, totals.count)} · ${stringResource(R.string.proc_totals, formatCpu(totals.cpu), formatMemory(totals.memory, Locale.getDefault()))}",
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.padding(top = 2.dp),
    )
    // Wraps instead of scrolling, so no filter is ever hidden past the edge of a narrow screen.
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      ProcessFilter.entries.forEach { Chip(stringResource(it.label), state.filter == it) { onFilter(it) } }
    }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.proc_sort_by), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
      ProcessSort.entries.forEach { Chip(stringResource(it.label), state.sort == it) { onSort(it) } }
    }
    val shown = visible(items, state.filter, state.sort)
    if (shown.isEmpty()) {
      Note(stringResource(if (items.isEmpty()) R.string.proc_none else R.string.proc_none_group))
      return@Column
    }
    val alike = lookAlikes(items)
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)) {
      shown.forEachIndexed { index, p ->
        if (index > 0) HorizontalDivider(color = PiCodeColors.Border)
        ProcessRow(p, numbered = p.pid in alike)
      }
    }
  }
}

@Composable
private fun Note(text: String) {
  Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ProcessRow(p: ProcessInfo, numbered: Boolean) {
  val cpuLevel = programCpuLevel(p.cpu)
  val cpuColor = levelColor(cpuLevel, PiCodeColors.Accent)
  Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    Badge(p)
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(p.label, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (numbered) Text("#${p.pid}", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
      }
      if (!p.detail.isNullOrBlank()) {
        Text(p.detail, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      val track = RoundedCornerShape(50)
      Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(4.dp).clip(track).background(PiCodeColors.Selection)) {
        val fraction = if (p.cpu <= 0.0) 0f else (p.cpu / 100.0).toFloat().coerceIn(0.02f, 1f)
        Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(track).background(cpuColor))
      }
    }
    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.End) {
      Text(formatCpu(p.cpu), color = cpuColor, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
      Text(
        formatMemory(p.memory, Locale.getDefault()),
        color = levelColor(programMemoryLevel(p.memory), PiCodeColors.Muted),
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.End,
      )
    }
  }
}

/** The service's initial when it belongs to one, otherwise a small drawing for what kind of program it is. */
@Composable
private fun Badge(p: ProcessInfo) {
  val shape = RoundedCornerShape(10.dp)
  Box(Modifier.size(40.dp).clip(shape).background(PiCodeColors.Selection), contentAlignment = Alignment.Center) {
    val letter = badgeLetter(p)
    if (letter != null) {
      Text(letter, color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    } else {
      Canvas(Modifier.size(22.dp)) { kindIcon(p.kind, PiCodeColors.Muted) }
    }
  }
}

private fun DrawScope.kindIcon(kind: ProcessKind, c: Color) {
  val u = size.minDimension / 24f
  val line = Stroke(width = 1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
  when (kind) {
    ProcessKind.Editor -> {
      drawRoundRect(c, Offset(3 * u, 4 * u), Size(18 * u, 16 * u), CornerRadius(2.5f * u), style = line)
      drawLine(c, Offset(3 * u, 9 * u), Offset(21 * u, 9 * u), strokeWidth = 1.8f * u)
    }
    ProcessKind.Agent -> {
      val star = Path().apply {
        moveTo(12 * u, 3 * u); lineTo(14 * u, 10 * u); lineTo(21 * u, 12 * u); lineTo(14 * u, 14 * u)
        lineTo(12 * u, 21 * u); lineTo(10 * u, 14 * u); lineTo(3 * u, 12 * u); lineTo(10 * u, 10 * u); close()
      }
      drawPath(star, c, style = line)
    }
    ProcessKind.Mcp, ProcessKind.Memory -> {
      drawRoundRect(c, Offset(6 * u, 6 * u), Size(12 * u, 12 * u), CornerRadius(2 * u), style = line)
      for (x in listOf(9.5f, 14.5f)) {
        drawLine(c, Offset(x * u, 3 * u), Offset(x * u, 6 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
        drawLine(c, Offset(x * u, 18 * u), Offset(x * u, 21 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
      }
    }
    ProcessKind.Job -> {
      drawCircle(c, radius = 9 * u, center = Offset(12 * u, 12 * u), style = line)
      drawLine(c, Offset(12 * u, 7 * u), Offset(12 * u, 12 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
      drawLine(c, Offset(12 * u, 12 * u), Offset(15.5f * u, 14 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    }
    ProcessKind.Terminal -> {
      val chevron = Path().apply { moveTo(5 * u, 7 * u); lineTo(11 * u, 12 * u); lineTo(5 * u, 17 * u) }
      drawPath(chevron, c, style = line)
      drawLine(c, Offset(13 * u, 18 * u), Offset(20 * u, 18 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    }
    ProcessKind.Other -> drawRoundRect(c, Offset(5 * u, 5 * u), Size(14 * u, 14 * u), CornerRadius(3 * u), style = line)
  }
}
