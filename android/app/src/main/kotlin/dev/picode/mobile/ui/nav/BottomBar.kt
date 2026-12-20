package dev.picode.mobile.ui.nav

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import dev.picode.mobile.ui.components.rememberMotionAllowed
import androidx.compose.ui.res.stringResource
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.picode.mobile.nav.Section
import dev.picode.mobile.ui.theme.PiCodeColors

/** One destination of the bar: any number of them fit, each is an icon over a short label. */
data class BarItem(@StringRes val label: Int, val icon: DrawScope.(Color) -> Unit)

fun Section.barItem() = BarItem(
  label,
  when (this) {
    Section.Sessions -> ({ c -> chatIcon(c) })
    Section.Artifacts -> ({ c -> fileIcon(c) })
    Section.Performance -> ({ c -> gaugeIcon(c) })
    Section.Memory -> ({ c -> memoryIcon(c) })
    Section.Settings -> ({ c -> settingsIcon(c) })
  },
)

@Composable
fun PiBottomBar(items: List<BarItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier.fillMaxWidth().background(PiCodeColors.Sidebar).navigationBarsPadding()) {
    HorizontalDivider(color = PiCodeColors.Border)
    Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
      items.forEachIndexed { index, item -> BarButton(item, active = index == selected, onClick = { onSelect(index) }) }
    }
  }
}

@Composable
private fun RowScope.BarButton(item: BarItem, active: Boolean, onClick: () -> Unit) {
  val color = if (active) PiCodeColors.Accent else PiCodeColors.Muted
  val description = stringResource(item.label)
  Column(
    Modifier
      .weight(1f)
      .height(58.dp)
      .clickable(onClick = onClick)
      .semantics {
        role = Role.Tab
        selected = active
        contentDescription = description
      },
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    // A small hop when the person picks this section.
    val pop = remember { Animatable(1f) }
    val moving = rememberMotionAllowed()
    LaunchedEffect(active) {
      if (active && moving) {
        pop.animateTo(1.25f, tween(140))
        pop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
      } else {
        pop.snapTo(1f)
      }
    }
    Canvas(Modifier.size(22.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) { item.icon(this, color) }
    // One line in every language: long words get smaller instead of breaking in two.
    BasicText(
      stringResource(item.label),
      style = MaterialTheme.typography.labelSmall.copy(color = color, textAlign = TextAlign.Center),
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Ellipsis,
      autoSize = TextAutoSize.StepBased(minFontSize = 7.5.sp, maxFontSize = 11.sp, stepSize = 0.5.sp),
      modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 3.dp),
    )
  }
}

private fun stroke(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A speech bubble. */
private fun DrawScope.chatIcon(c: Color) {
  val u = size.minDimension / 24f
  val p = Path().apply {
    moveTo(5 * u, 4 * u); lineTo(19 * u, 4 * u); quadraticTo(21 * u, 4 * u, 21 * u, 6 * u)
    lineTo(21 * u, 14 * u); quadraticTo(21 * u, 16 * u, 19 * u, 16 * u)
    lineTo(11 * u, 16 * u); lineTo(6 * u, 20.5f * u); lineTo(6 * u, 16 * u)
    lineTo(5 * u, 16 * u); quadraticTo(3 * u, 16 * u, 3 * u, 14 * u)
    lineTo(3 * u, 6 * u); quadraticTo(3 * u, 4 * u, 5 * u, 4 * u); close()
  }
  drawPath(p, c, style = stroke(1.8f * u))
}

/** A light bulb: what PiCode has learned. */
private fun DrawScope.memoryIcon(c: Color) {
  val u = size.minDimension / 24f
  val bulb = Path().apply {
    moveTo(9 * u, 17 * u); lineTo(9 * u, 15.5f * u)
    cubicTo(6.5f * u, 14 * u, 5.5f * u, 11.5f * u, 6 * u, 9 * u)
    cubicTo(6.6f * u, 5.8f * u, 9.5f * u, 4 * u, 12 * u, 4 * u)
    cubicTo(14.5f * u, 4 * u, 17.4f * u, 5.8f * u, 18 * u, 9 * u)
    cubicTo(18.5f * u, 11.5f * u, 17.5f * u, 14 * u, 15 * u, 15.5f * u)
    lineTo(15 * u, 17 * u); close()
  }
  drawPath(bulb, c, style = stroke(1.8f * u))
  drawLine(c, Offset(9.5f * u, 20 * u), Offset(14.5f * u, 20 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
}

/** A rising line over a baseline: how busy the PC is. */
private fun DrawScope.gaugeIcon(c: Color) {
  val u = size.minDimension / 24f
  val p = Path().apply {
    moveTo(3 * u, 15 * u); lineTo(8 * u, 15 * u); lineTo(11 * u, 6 * u); lineTo(14 * u, 19 * u); lineTo(16.5f * u, 12 * u); lineTo(21 * u, 12 * u)
  }
  drawPath(p, c, style = stroke(1.8f * u))
}

/** A sheet with a folded corner and two lines of text. */
private fun DrawScope.fileIcon(c: Color) {
  val u = size.minDimension / 24f
  val p = Path().apply {
    moveTo(6 * u, 3 * u); lineTo(14 * u, 3 * u); lineTo(19 * u, 8 * u); lineTo(19 * u, 20 * u)
    quadraticTo(19 * u, 21 * u, 18 * u, 21 * u); lineTo(6 * u, 21 * u)
    quadraticTo(5 * u, 21 * u, 5 * u, 20 * u); lineTo(5 * u, 4 * u); quadraticTo(5 * u, 3 * u, 6 * u, 3 * u); close()
    moveTo(14 * u, 3 * u); lineTo(14 * u, 8 * u); lineTo(19 * u, 8 * u)
  }
  drawPath(p, c, style = stroke(1.8f * u))
  drawLine(c, Offset(8.5f * u, 13 * u), Offset(15.5f * u, 13 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
  drawLine(c, Offset(8.5f * u, 17 * u), Offset(13 * u, 17 * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
}

/** Three sliders: settings. */
private fun DrawScope.settingsIcon(c: Color) {
  val u = size.minDimension / 24f
  for ((y, knob) in listOf(6f to 15f, 12f to 8f, 18f to 13f)) {
    drawLine(c, Offset(4 * u, y * u), Offset(20 * u, y * u), strokeWidth = 1.8f * u, cap = StrokeCap.Round)
    drawCircle(c, radius = 2.6f * u, center = Offset(knob * u, y * u))
  }
}
