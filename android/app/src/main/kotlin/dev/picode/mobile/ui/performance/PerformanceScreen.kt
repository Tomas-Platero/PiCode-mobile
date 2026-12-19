package dev.picode.mobile.ui.performance

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.picode.mobile.performance.Level
import dev.picode.mobile.performance.PerformanceState
import dev.picode.mobile.performance.Reading
import dev.picode.mobile.performance.formatMemory
import dev.picode.mobile.performance.formatUptime
import dev.picode.mobile.performance.levelFor
import dev.picode.mobile.ui.theme.PiCodeColors

private fun levelColor(level: Level): Color = when (level) {
  Level.Normal -> PiCodeColors.Accent
  Level.Warning -> PiCodeColors.Warning
  Level.Critical -> PiCodeColors.Danger
}

@Composable
fun PerformanceScreen(
  state: PerformanceState,
  onBack: () -> Unit,
  onFilter: (dev.picode.mobile.performance.ProcessFilter) -> Unit,
  onSort: (dev.picode.mobile.performance.ProcessSort) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  Column(modifier.fillMaxWidth().fillMaxHeight().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Text("Performance", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
    Text("How your PC is doing right now.", color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
    if (state.error != null) Text(state.error, color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    val latest = state.latest
    if (latest == null) {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        Text(
          if (state.error == null) "Waiting for your PC…" else "",
          color = PiCodeColors.Muted,
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          style = MaterialTheme.typography.bodyLarge,
        )
      }
      return
    }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      val cpuLevel = levelFor(latest.cpuPercent)
      MeterCard(
        title = "Processor",
        big = "${latest.cpuPercent.toInt()}%",
        note = "${latest.cores} ${if (latest.cores == 1) "core" else "cores"}",
        fraction = latest.cpuPercent / 100.0,
        level = cpuLevel,
      )
      val memoryLevel = levelFor(latest.memoryPercent)
      MeterCard(
        title = "Memory",
        big = "${latest.memoryPercent.toInt()}%",
        note = "${formatMemory(latest.memoryUsed)} of ${formatMemory(latest.memoryTotal)} in use",
        fraction = latest.memoryPercent / 100.0,
        level = memoryLevel,
      )
      if (latest.picodeMemory != null) {
        InfoCard(
          "PiCode",
          buildString {
            append("Using ${formatMemory(latest.picodeMemory)} of memory")
            latest.picodeProcesses?.let { append(" across $it ${if (it == 1) "program" else "programs"}") }
          },
        )
      }
      InfoCard("Your PC", "On for ${formatUptime(latest.uptimeSec)}")
      HistoryCard(state.readings)
      ProcessesSection(state, onFilter, onSort)
      Box(Modifier.height(8.dp))
    }
  }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Column(
    modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(16.dp),
  ) { content() }
}

@Composable
private fun MeterCard(title: String, big: String, note: String, fraction: Double, level: Level) {
  val color = levelColor(level)
  Card {
    Text(title, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelLarge)
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
      Text(big, color = color, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
      Text(note, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
    }
    val track = RoundedCornerShape(50)
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(track).background(PiCodeColors.Selection)) {
      Box(Modifier.fillMaxWidth(fraction.coerceIn(0.0, 1.0).toFloat()).fillMaxHeight().clip(track).background(color))
    }
    when (level) {
      Level.Warning -> Text("Getting busy.", color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
      Level.Critical -> Text("Almost full.", color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
      Level.Normal -> Unit
    }
  }
}

@Composable
private fun InfoCard(title: String, text: String) {
  Card {
    Text(title, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelLarge)
    Text(text, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
  }
}

/** The processor and memory lines over the readings kept on the phone. */
@Composable
private fun HistoryCard(readings: List<Reading>) {
  Card {
    Text("Recent activity", color = PiCodeColors.Muted, style = MaterialTheme.typography.labelLarge)
    Canvas(Modifier.padding(top = 12.dp).fillMaxWidth().height(96.dp)) {
      val w = size.width
      val h = size.height
      // Guide lines at 0, 50 and 100 %.
      for (f in listOf(0f, 0.5f, 1f)) {
        drawLine(PiCodeColors.Border, Offset(0f, h * f), Offset(w, h * f), strokeWidth = 1.dp.toPx())
      }
      if (readings.size < 2) return@Canvas
      fun line(color: Color, value: (Reading) -> Double) {
        val path = Path()
        readings.forEachIndexed { i, r ->
          val x = w * i / (readings.size - 1)
          val y = h * (1f - (value(r) / 100.0).coerceIn(0.0, 1.0).toFloat())
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
      }
      line(PiCodeColors.Disabled) { it.memoryPercent }
      line(PiCodeColors.Accent) { it.cpuPercent }
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Legend(PiCodeColors.Accent, "Processor")
      Legend(PiCodeColors.Disabled, "Memory")
    }
  }
}

@Composable
private fun Legend(color: Color, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.padding(end = 6.dp).height(8.dp).width(16.dp).clip(RoundedCornerShape(50)).background(color))
    Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
  }
}
