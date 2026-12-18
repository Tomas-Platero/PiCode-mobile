package dev.picode.mobile.ui.pair

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ui.theme.PiCodeColors

private const val CYCLE_MS = 5200
private const val GRID = 11

/** 0 before [from], 1 after [to], linear in between. */
internal fun segment(progress: Float, from: Float, to: Float): Float = ((progress - from) / (to - from)).coerceIn(0f, 1f)

/** A fixed, QR-looking pattern: three finder squares plus deterministic noise. No text, so it works in every language. */
internal fun qrCell(x: Int, y: Int): Boolean {
  if (x < 3 && y < 3 || x > GRID - 4 && y < 3 || x < 3 && y > GRID - 4) return true
  if (x == 3 && y < 4 || y == 3 && x < 4 || x == GRID - 4 && y < 4 || y == 3 && x > GRID - 5 || x == 3 && y > GRID - 5 || y == GRID - 4 && x < 4) return false
  return (x * 7 + y * 13 + x * y) % 3 != 1
}

/**
 * Looping illustration of the only thing the user has to do: point the phone at the QR code on the PC.
 * The phone rises into view, a viewfinder locks on, a scan line sweeps, a check confirms, then it resets.
 */
@Composable
fun ScanDemo(modifier: Modifier = Modifier) {
  val transition = rememberInfiniteTransition(label = "scan-demo")
  val progress by transition.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(CYCLE_MS, easing = LinearEasing), RepeatMode.Restart),
    label = "progress",
  )
  val accent = PiCodeColors.Accent
  val frame = PiCodeColors.Border
  val surface = PiCodeColors.Surface
  val ink = PiCodeColors.Foreground

  Canvas(modifier.fillMaxWidth().height(230.dp)) {
    drawMonitor(surface, frame, ink)
    drawPhoneAndScan(progress, accent, frame, ink)
  }
}

private fun DrawScope.drawMonitor(surface: Color, frame: Color, ink: Color) {
  val w = size.width
  val screen = Size(w * 0.62f, size.height * 0.72f)
  val topLeft = Offset(w * 0.04f, size.height * 0.04f)
  drawRoundRect(surface, topLeft, screen, CornerRadius(14.dp.toPx()))
  drawRoundRect(frame, topLeft, screen, CornerRadius(14.dp.toPx()), style = Stroke(2.dp.toPx()))
  // Stand.
  val standX = topLeft.x + screen.width / 2
  val standTop = topLeft.y + screen.height
  drawLine(frame, Offset(standX, standTop), Offset(standX, standTop + 16.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
  drawLine(frame, Offset(standX - 26.dp.toPx(), standTop + 18.dp.toPx()), Offset(standX + 26.dp.toPx(), standTop + 18.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
  // QR code, centred in the screen.
  val side = screen.height * 0.72f
  val origin = Offset(topLeft.x + (screen.width - side) / 2, topLeft.y + (screen.height - side) / 2)
  val cell = side / GRID
  for (x in 0 until GRID) for (y in 0 until GRID) {
    if (qrCell(x, y)) drawRect(ink, Offset(origin.x + x * cell, origin.y + y * cell), Size(cell * 0.9f, cell * 0.9f))
  }
}

private fun DrawScope.drawPhoneAndScan(progress: Float, accent: Color, frame: Color, ink: Color) {
  val w = size.width
  val h = size.height
  val qrSide = h * 0.72f * 0.72f
  val qrCenter = Offset(w * 0.04f + w * 0.62f / 2, h * 0.04f + h * 0.72f / 2)

  // Phone slides in from the bottom right, tilts slightly, then holds.
  val enter = segment(progress, 0.0f, 0.22f)
  val eased = 1f - (1f - enter) * (1f - enter)
  val exit = segment(progress, 0.92f, 1f)
  val phoneSize = Size(w * 0.26f, h * 0.88f)
  val restX = w * 0.70f
  val restY = h * 0.10f
  val x = restX + (1f - eased) * w * 0.12f + exit * w * 0.12f
  val y = restY + (1f - eased) * h * 0.40f + exit * h * 0.4f
  val alpha = (eased * (1f - exit)).coerceIn(0f, 1f)
  rotate(degrees = -8f * (1f - eased) + 4f, pivot = Offset(x + phoneSize.width / 2, y + phoneSize.height / 2)) {
    drawRoundRect(PiCodeColors.Background, Offset(x, y), phoneSize, CornerRadius(18.dp.toPx()), alpha = alpha)
    drawRoundRect(frame, Offset(x, y), phoneSize, CornerRadius(18.dp.toPx()), style = Stroke(3.dp.toPx()), alpha = alpha)
    drawLine(frame, Offset(x + phoneSize.width * 0.38f, y + 10.dp.toPx()), Offset(x + phoneSize.width * 0.62f, y + 10.dp.toPx()), 3.dp.toPx(), StrokeCap.Round, alpha = alpha)
  }

  // Viewfinder locks onto the QR code.
  val lock = segment(progress, 0.22f, 0.36f)
  if (lock > 0f && exit == 0f) {
    val half = qrSide / 2 * (1.35f - 0.25f * lock) + 4.dp.toPx()
    val arm = half * 0.38f
    val stroke = Stroke(3.dp.toPx(), cap = StrokeCap.Round)
    val tint = accent.copy(alpha = lock)
    fun corner(sx: Float, sy: Float) {
      val c = Offset(qrCenter.x + sx * half, qrCenter.y + sy * half)
      drawLine(tint, c, Offset(c.x - sx * arm, c.y), stroke.width, StrokeCap.Round)
      drawLine(tint, c, Offset(c.x, c.y - sy * arm), stroke.width, StrokeCap.Round)
    }
    corner(-1f, -1f); corner(1f, -1f); corner(-1f, 1f); corner(1f, 1f)
  }

  // Scan line sweeps down, then back up.
  val sweep = segment(progress, 0.36f, 0.66f)
  if (sweep > 0f && sweep < 1f) {
    val t = if (sweep < 0.5f) sweep * 2 else (1f - sweep) * 2
    val lineY = qrCenter.y - qrSide / 2 + qrSide * t
    drawLine(accent, Offset(qrCenter.x - qrSide / 2, lineY), Offset(qrCenter.x + qrSide / 2, lineY), 3.dp.toPx(), StrokeCap.Round)
    drawRect(accent.copy(alpha = 0.14f), Offset(qrCenter.x - qrSide / 2, lineY - 18.dp.toPx()), Size(qrSide, 18.dp.toPx()))
  }

  // Check pops over the code once it is read.
  val done = segment(progress, 0.70f, 0.80f)
  if (done > 0f && exit == 0f) {
    val r = 26.dp.toPx() * (0.6f + 0.4f * done)
    drawCircle(accent.copy(alpha = done), r, qrCenter)
    val s = r * 0.5f
    val check = androidx.compose.ui.graphics.Path().apply {
      moveTo(qrCenter.x - s * 0.8f, qrCenter.y + s * 0.05f)
      lineTo(qrCenter.x - s * 0.2f, qrCenter.y + s * 0.65f)
      lineTo(qrCenter.x + s * 0.9f, qrCenter.y - s * 0.6f)
    }
    drawPath(check, ink.copy(alpha = done), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
  }
}
