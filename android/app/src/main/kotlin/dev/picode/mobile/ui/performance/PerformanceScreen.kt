package dev.picode.mobile.ui.performance

import dev.picode.mobile.ui.components.SceneMood
import dev.picode.mobile.ui.components.SceneState
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.i18n.text
import dev.picode.mobile.i18n.uptimeOf
import java.util.Locale
import androidx.compose.ui.res.pluralStringResource
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.ui.unit.sp
import dev.picode.mobile.performance.Level
import dev.picode.mobile.ui.theme.NumericTextStyle
import dev.picode.mobile.performance.PerformanceState
import dev.picode.mobile.performance.Reading
import dev.picode.mobile.performance.formatMemory
import dev.picode.mobile.performance.levelFor
import dev.picode.mobile.ui.components.Offline
import dev.picode.mobile.ui.components.OfflineNotice
import dev.picode.mobile.ui.components.OfflineState
import androidx.compose.ui.draw.alpha
import dev.picode.mobile.ui.theme.PiCodeColors

private fun levelColor(level: Level): Color = when (level) {
  Level.Normal -> PiCodeColors.Accent
  Level.Warning -> PiCodeColors.Warning
  Level.Critical -> PiCodeColors.Danger
}

@Composable
fun PerformanceScreen(
  state: PerformanceState,
  authed: Boolean,
  offline: Offline?,
  onBack: () -> Unit,
  onFilter: (dev.picode.mobile.performance.ProcessFilter) -> Unit,
  onSort: (dev.picode.mobile.performance.ProcessSort) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  Column(modifier.fillMaxWidth().fillMaxHeight().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.nav_performance), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.perf_subtitle), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
      }
      state.latest?.let { PiScene(Scene.Panel, 80.dp, Modifier.padding(start = 12.dp), mood = sceneMood(it.cpuPercent, it.memoryPercent)) }
    }
    if (offline != null && state.latest != null) OfflineNotice(offline, Modifier.padding(top = 10.dp))
    if (state.error != null && authed) Text(localized(state.error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    val latest = state.latest
    if (latest == null) {
      if (offline != null) OfflineState(offline, Scene.Panel, Modifier.weight(1f))
      else SceneState(Scene.Panel, stringResource(if (authed) R.string.perf_waiting else R.string.status_connecting), Modifier.weight(1f))
      return
    }

    Column(Modifier.weight(1f).alpha(if (offline != null) 0.5f else 1f).verticalScroll(rememberScrollState()).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      val cpuLevel = levelFor(latest.cpuPercent)
      MeterCard(
        title = stringResource(R.string.perf_processor),
        big = "${latest.cpuPercent.toInt()}%",
        note = pluralStringResource(R.plurals.perf_cores, latest.cores, latest.cores),
        fraction = latest.cpuPercent / 100.0,
        level = cpuLevel,
      )
      val memoryLevel = levelFor(latest.memoryPercent)
      MeterCard(
        title = stringResource(R.string.perf_memory),
        big = "${latest.memoryPercent.toInt()}%",
        note = stringResource(R.string.perf_memory_in_use, formatMemory(latest.memoryUsed, Locale.getDefault()), formatMemory(latest.memoryTotal, Locale.getDefault())),
        fraction = latest.memoryPercent / 100.0,
        level = memoryLevel,
      )
      Text(
        stringResource(R.string.perf_thresholds),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      if (latest.picodeMemory != null) {
        InfoCard(
          "PiCode",
          buildString {
            append(stringResource(R.string.perf_using, formatMemory(latest.picodeMemory, Locale.getDefault())))
            latest.picodeProcesses?.let { append(" "); append(pluralStringResource(R.plurals.perf_programs, it, it)) }
          },
        )
      }
      InfoCard(stringResource(R.string.perf_your_pc), stringResource(R.string.perf_on_for, uptimeOf(latest.uptimeSec).text()))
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
      Text(big, color = color, style = NumericTextStyle.copy(fontSize = 28.sp, lineHeight = 34.sp), fontWeight = FontWeight.SemiBold)
      Text(note, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 12.dp, bottom = 6.dp))
    }
    val track = RoundedCornerShape(50)
    Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(8.dp).clip(track).background(PiCodeColors.Selection)) {
      Box(Modifier.fillMaxWidth(fraction.coerceIn(0.0, 1.0).toFloat()).fillMaxHeight().clip(track).background(color))
    }
    when (level) {
      Level.Warning -> Text(stringResource(R.string.perf_busy), color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
      Level.Critical -> Text(stringResource(R.string.perf_full), color = color, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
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
    Text(stringResource(R.string.perf_recent), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.padding(top = 12.dp).fillMaxWidth()) {
      Column(Modifier.height(96.dp).padding(end = 6.dp), verticalArrangement = Arrangement.SpaceBetween) {
        listOf("100%", "50%", "0%").forEach { Text(it, color = PiCodeColors.Muted, style = NumericTextStyle) }
      }
      Canvas(Modifier.weight(1f).height(96.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 1.dp.toPx()
        // Horizontal scale (0, 50, 100 %) and vertical guides so values read against a grid.
        for (f in listOf(0f, 0.5f, 1f)) {
          drawLine(if (f == 0f) PiCodeColors.Disabled.copy(alpha = 0.5f) else PiCodeColors.Border, Offset(0f, h * f), Offset(w, h * f), strokeWidth = stroke)
        }
        for (f in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
          drawLine(PiCodeColors.Border.copy(alpha = 0.6f), Offset(w * f, 0f), Offset(w * f, h), strokeWidth = stroke)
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
    }
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
      Legend(PiCodeColors.Accent, stringResource(R.string.perf_processor))
      Legend(PiCodeColors.Disabled, stringResource(R.string.perf_memory))
    }
    Text(
      stringResource(R.string.perf_chart_note),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelSmall,
      modifier = Modifier.padding(top = 6.dp),
    )
  }
}

@Composable
private fun Legend(color: Color, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.padding(end = 6.dp).height(8.dp).width(16.dp).clip(RoundedCornerShape(50)).background(color))
    Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
  }
}

private fun sceneMood(cpu: Double, memory: Double): SceneMood {
  val worst = maxOf(cpu, memory)
  return when {
    levelFor(worst) != Level.Normal -> SceneMood.Alert
    cpu > 50.0 -> SceneMood.Busy
    else -> SceneMood.Calm
  }
}
