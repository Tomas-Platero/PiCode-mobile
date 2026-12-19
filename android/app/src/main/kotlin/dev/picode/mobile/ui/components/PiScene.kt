package dev.picode.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ui.theme.PiCodeColors

/**
 * The robot doing something that says where you are, one scene per section. Same geometry and timings as the
 * editor's `picodeMascot.ts`/`.css`; the wrench scene is the phone's own. [box] is the part of the drawing shown.
 */
enum class Scene(val box: FloatArray) {
  Wave(floatArrayOf(230f, 0f, 760f, 880f)),
  Filing(floatArrayOf(230f, 40f, 940f, 870f)),
  Panel(floatArrayOf(290f, 40f, 920f, 760f)),
  Thinking(floatArrayOf(220f, -90f, 1000f, 930f)),
  Wrench(floatArrayOf(230f, 60f, 920f, 800f)),
}

/** How hard the PC is working, which the panel scene shows. */
enum class SceneMood { Calm, Busy, Alert }

/** Frames are only needed about thirty times a second; Compose stops the clock while the app is not on screen. */
private const val FRAME_MS = 33L

@Composable
fun PiScene(scene: Scene, size: Dp, modifier: Modifier = Modifier, mood: SceneMood = SceneMood.Calm) {
  val moving = rememberMotionAllowed()
  val time = remember { mutableStateOf<Long?>(null) }
  LaunchedEffect(moving) {
    time.value = null
    if (!moving) return@LaunchedEffect
    var start = -1L
    while (true) {
      withFrameMillis { now ->
        if (start < 0) start = now
        val elapsed = now - start
        val last = time.value
        if (last == null || elapsed - last >= FRAME_MS) time.value = elapsed
      }
    }
  }
  // Time is read while drawing, so a frame redraws the canvas without recomposing anything.
  Canvas(modifier.size(size)) { drawScene(scene, mood, time.value) }
}

/** An empty or waiting screen: the section's robot over one line of text. */
@Composable
fun SceneState(scene: Scene, text: String, modifier: Modifier = Modifier, mood: SceneMood = SceneMood.Calm) {
  Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(
      Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      PiScene(scene, 150.dp, mood = mood)
      Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
  }
}

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

private object Shapes {
  val antenna = path("M512 200 V152")
  val head = path("M360 640 V262 Q360 200 422 200 H602 Q664 200 664 262 V640")
  val chevronLeft = path("M424 590 L360 660 L424 730")
  val chevronRight = path("M600 590 L664 660 L600 730")
  val leftBar = path("M268 432 H664")

  val waveArm = path("M664 432 L790 380 L790 250")
  val filingArm = path("M664 432 Q720 432 756 340 L810 270")
  val panelArm = path("M664 432 Q712 432 746 468")
  val thinkArm = path("M664 432 L812 372 L728 224")
  val wrenchArm = path("M664 432 L800 350")

  val folderBack = path("M890 430 V300 q0 -20 20 -20 h64 l30 34 h106 q20 0 20 20 v96 z")
  val folderFiled = path("M850 340 V210 q0 -20 20 -20 h64 l30 34 h106 q20 0 20 20 v96 z")
  val gaugeTrack = path("M850 520 A110 110 0 0 1 1070 520")
  val gaugeRed = path("M1038 442 A110 110 0 0 1 1070 520")
  val needle = path("M954 520 L960 428 L966 520 Z")
  val wrenchJaw = path("M878 262 A62 62 0 1 0 918 222")
  val nut = path("M1012 392 L1078 430 V506 L1012 544 L946 506 V430 Z")
}

private fun line(width: Float) = Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round)

private fun DrawScope.stroke(p: Path, color: Color, width: Float = 84f) = drawPath(p, color, style = line(width))

private fun DrawScope.dot(x: Float, y: Float, r: Float, color: Color, alpha: Float = 1f) = drawCircle(color, r, Offset(x, y), alpha = alpha)

private fun DrawScope.box(x: Float, y: Float, w: Float, h: Float, radius: Float, color: Color, alpha: Float = 1f, edge: Float? = null) =
  drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(radius), alpha = alpha, style = edge?.let(::line) ?: androidx.compose.ui.graphics.drawscope.Fill)

private val Ink = PiCodeColors.MarkBody
private val Blue = PiCodeColors.MarkAccent

private fun DrawScope.drawScene(scene: Scene, mood: SceneMood, ms: Long?) {
  val (x, y, w, h) = scene.box
  val unit = minOf(size.width / w, size.height / h)
  withTransform({
    translate((size.width - w * unit) / 2f, (size.height - h * unit) / 2f)
    scale(unit, unit, Offset.Zero)
    translate(-x, 70f - y)
  }) {
    val breathe = cycle(ms, 3600, 0f, 0f to 0f, 0.5f to -14f, 1f to 0f)
    when (scene) {
      Scene.Wave -> wave(ms, breathe)
      Scene.Filing -> filing(ms, breathe)
      Scene.Panel -> panel(ms, breathe, mood)
      Scene.Thinking -> thinking(ms, breathe)
      Scene.Wrench -> wrench(ms, breathe)
    }
  }
}

/** Head, legs, antenna and eyes: what every scene shares. */
private fun DrawScope.robot(ms: Long?, lift: Float, eyes: Offset = Offset.Zero) {
  withTransform({ translate(0f, lift) }) {
    stroke(Shapes.antenna, Ink, 60f)
    dot(512f, 112f, 48f, Blue, cycle(ms, 2400, 1f, 0f to 1f, 0.5f to 0.4f, 1f to 1f))
    stroke(Shapes.head, Ink)
    stroke(Shapes.chevronLeft, Blue)
    stroke(Shapes.chevronRight, Blue)
    val blink = cycle(ms, 5000, 1f, 0f to 1f, 0.92f to 1f, 0.95f to 0.12f, 0.98f to 1f, 1f to 1f)
    for (cx in floatArrayOf(452f, 572f)) {
      withTransform({
        translate(eyes.x, eyes.y)
        scale(1f, blink, Offset(cx, 316f))
      }) { dot(cx, 316f, 34f, Blue) }
    }
  }
}

/** Hello: the raised hand waves. */
private fun DrawScope.wave(ms: Long?, lift: Float) {
  robot(ms, lift)
  withTransform({ translate(0f, lift) }) {
    stroke(Shapes.leftBar, Ink)
    val swing = cycle(ms, 4000, 0f, 0f to 0f, 0.08f to 14f, 0.16f to -8f, 0.24f to 14f, 0.32f to -8f, 0.4f to 0f, 1f to 0f)
    withTransform({ rotate(swing, Offset(664f, 432f)) }) {
      stroke(Shapes.waveArm, Ink, 72f)
      dot(790f, 232f, 54f, Ink)
    }
  }
}

/** The robot takes a folder down into the open drawer, then brings the next one. */
private fun DrawScope.filing(ms: Long?, lift: Float) {
  robot(ms, lift)
  withTransform({ translate(0f, lift) }) {
    stroke(Shapes.leftBar, Ink)
    box(780f, 330f, 360f, 460f, 36f, Blue, edge = 34f)
    drawer(810f, 520f, 300f, 110f)
    drawer(810f, 650f, 300f, 110f)
    drawPath(Shapes.folderBack, PiCodeColors.Added)
    // Behind the open drawer's front, so the folder goes into it.
    val dx = cycle(ms, 3200, 0f, 0f to 0f, 0.25f to 0f, 0.55f to 50f, 0.7f to 50f, 0.71f to 0f, 1f to 0f)
    val dy = cycle(ms, 3200, 0f, 0f to 0f, 0.25f to 0f, 0.55f to 130f, 0.7f to 130f, 0.71f to 0f, 1f to 0f)
    val shown = cycle(ms, 3200, 1f, 0f to 1f, 0.7f to 1f, 0.71f to 0f, 0.8f to 0f, 0.95f to 1f, 1f to 1f)
    withTransform({
      translate(dx, dy)
      rotate(-8f, Offset(930f, 240f))
    }) { drawPath(Shapes.folderFiled, PiCodeColors.Warning, alpha = shown) }
    drawer(742f, 370f, 350f, 120f)
    val reach = cycle(ms, 3200, 0f, 0f to 0f, 0.25f to 0f, 0.55f to 20f, 0.7f to 20f, 0.95f to 0f, 1f to 0f)
    withTransform({ rotate(reach, Offset(664f, 432f)) }) {
      stroke(Shapes.filingArm, Ink)
      dot(820f, 258f, 54f, Ink)
    }
  }
}

private fun DrawScope.drawer(x: Float, y: Float, w: Float, h: Float) {
  box(x, y, w, h, 24f, PiCodeColors.Selection)
  box(x, y, w, h, 24f, Blue, edge = 30f)
  drawLine(PiCodeColors.Foreground, Offset(x + w / 2 - 48f, y + h / 2), Offset(x + w / 2 + 48f, y + h / 2), 30f, StrokeCap.Round)
}

/** Reading a dashboard: the needle and bars idle, sweep when the PC is busy and sit in the red near its limit. */
private fun DrawScope.panel(ms: Long?, lift: Float, mood: SceneMood) {
  val shake = if (mood == SceneMood.Alert) cycle(ms, 500, 0f, 0f to 0f, 0.25f to -12f, 0.75f to 12f, 1f to 0f) else 0f
  val glance = cycle(ms, if (mood == SceneMood.Calm) 6000 else 2400, 0f, 0f to 0f, 0.4f to 0f, 0.55f to 18f, 0.85f to 18f, 1f to 0f)
  withTransform({ translate(shake, 0f) }) {
    robot(ms, if (mood == SceneMood.Alert) 0f else lift, Offset(glance, 0f))
    stroke(Shapes.leftBar, Ink)
    val tapPeriod = if (mood == SceneMood.Calm) 3000 else 900
    val tap = cycle(ms, tapPeriod, 0f, 0f to 0f, 0.6f to 0f, 0.75f to -9f, 1f to 0f)
    withTransform({ rotate(tap, Offset(664f, 450f)) }) {
      stroke(Shapes.panelArm, Ink, 72f)
      dot(756f, 478f, 42f, Ink)
    }
  }
  box(770f, 300f, 400f, 440f, 40f, Blue, edge = 34f)
  drawPath(Shapes.gaugeTrack, Blue, alpha = 0.3f, style = line(30f))
  val red = if (mood == SceneMood.Alert) cycle(ms, 700, 1f, 0f to 1f, 0.5f to 0.4f, 1f to 1f) else 0.55f
  drawPath(Shapes.gaugeRed, PiCodeColors.Danger, alpha = red, style = line(30f))
  val angle = when (mood) {
    SceneMood.Calm -> cycle(ms, 5000, -57f, 0f to -62f, 0.5f to -52f, 1f to -62f)
    SceneMood.Busy -> cycle(ms, 2400, 0f, 0f to -30f, 0.3f to 18f, 0.55f to -8f, 0.8f to 34f, 1f to -30f)
    SceneMood.Alert -> cycle(ms, 350, 62f, 0f to 58f, 0.5f to 66f, 1f to 58f)
  }
  withTransform({ rotate(angle, Offset(960f, 520f)) }) {
    drawPath(Shapes.needle, Ink)
    stroke(Shapes.needle, Ink, 10f)
  }
  dot(960f, 520f, 28f, Ink)
  val period = when (mood) { SceneMood.Calm -> 3200; SceneMood.Busy -> 1000; SceneMood.Alert -> 600 }
  listOf(820f to 110f, 920f to 170f, 1020f to 80f).forEachIndexed { index, (bx, full) ->
    val delayed = ms?.let { it + period - index * period / 8 }
    val tall = full * cycle(delayed, period, 1f, 0f to 0.55f, 0.5f to 1f, 1f to 0.55f)
    box(bx, 700f - tall, 64f, tall, 18f, Blue)
  }
}

/** Scratching its head, eyes up, while the thought rises into a cloud. */
private fun DrawScope.thinking(ms: Long?, lift: Float) {
  val eyeX = cycle(ms, 5000, 30f, 0f to 0f, 0.15f to 0f, 0.3f to 30f, 0.55f to 30f, 0.7f to -24f, 0.85f to -24f, 1f to 0f)
  val eyeY = cycle(ms, 5000, -26f, 0f to 0f, 0.15f to 0f, 0.3f to -26f, 0.55f to -26f, 0.7f to -22f, 0.85f to -22f, 1f to 0f)
  robot(ms, lift, Offset(eyeX, eyeY))
  withTransform({ translate(0f, lift) }) {
    stroke(Shapes.leftBar, Ink)
    val sx = cycle(ms, 2400, 0f, 0f to 0f, 0.1f to -24f, 0.2f to 8f, 0.3f to -24f, 0.4f to 8f, 0.5f to -24f, 0.6f to 0f, 1f to 0f)
    withTransform({ translate(sx, -sx / 4f) }) {
      stroke(Shapes.thinkArm, Ink, 72f)
      dot(722f, 212f, 50f, Ink)
    }
  }
  thought(ms, 0) { a -> dot(812f, 150f, 28f, Blue, a) }
  thought(ms, 300) { a -> dot(872f, 76f, 42f, Blue, a) }
  thought(ms, 600) { a ->
    dot(950f, -30f, 66f, Blue, a)
    dot(1040f, -62f, 84f, Blue, a)
    dot(1130f, -28f, 66f, Blue, a)
    box(884f, -46f, 312f, 98f, 49f, Blue, a)
    listOf(970f, 1040f, 1110f).forEachIndexed { index, cx ->
      val at = ms?.let { it + 1200 - index * 200 }
      val up = cycle(at, 1200, 0f, 0f to 0f, 0.5f to -18f, 1f to 0f)
      dot(cx, -8f + up, 23f, PiCodeColors.Foreground, a * cycle(at, 1200, 1f, 0f to 0.35f, 0.5f to 1f, 1f to 0.35f))
    }
  }
}

/** One step of the thought: it fades in from below, stays, and leaves upwards, [delay] after the previous one. */
private fun DrawScope.thought(ms: Long?, delay: Int, draw: DrawScope.(Float) -> Unit) {
  val at = ms?.let { it + 4000 - delay }
  val alpha = cycle(at, 4000, 1f, 0f to 0f, 0.2f to 1f, 0.85f to 1f, 1f to 0f)
  val rise = cycle(at, 4000, 0f, 0f to 40f, 0.2f to 0f, 0.85f to 0f, 1f to -20f)
  withTransform({ translate(0f, rise) }) { draw(alpha) }
}

/** Tightening things up: the wrench turns back and forth while a nut spins beside it. */
private fun DrawScope.wrench(ms: Long?, lift: Float) {
  val glance = cycle(ms, 4000, 16f, 0f to 0f, 0.2f to 16f, 0.8f to 16f, 1f to 0f)
  robot(ms, lift, Offset(glance, 0f))
  withTransform({ translate(0f, lift) }) {
    stroke(Shapes.leftBar, Ink)
    stroke(Shapes.wrenchArm, Ink, 72f)
    val turn = cycle(ms, 2000, 0f, 0f to 0f, 0.35f to 22f, 0.55f to -10f, 0.75f to 0f, 1f to 0f)
    withTransform({ rotate(turn, Offset(800f, 350f)) }) {
      drawLine(Blue, Offset(800f, 350f), Offset(886f, 274f), 52f, StrokeCap.Round)
      stroke(Shapes.wrenchJaw, Blue, 44f)
      dot(800f, 350f, 50f, Ink)
    }
  }
  withTransform({ rotate(cycle(ms, 6000, 0f, 0f to 0f, 1f to 360f), Offset(1012f, 468f)) }) {
    stroke(Shapes.nut, PiCodeColors.Warning, 36f)
    drawCircle(PiCodeColors.Warning, 26f, Offset(1012f, 468f), style = line(30f))
  }
}
