package dev.picode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.picode.mobile.chat.PiMood
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The PiCode mark, drawn from the same geometry as the editor's greeting
 * (onboarding.js `ROBOT_SVG`): it floats, blinks, its antenna glows, and it waves
 * hello when it appears and whenever it is tapped. Motion is skipped when the system
 * animation scale is 0.
 */
@Composable
fun PiMark(modifier: Modifier = Modifier, size: Dp = 160.dp, mood: PiMood = PiMood.Idle, waveOnStart: Boolean = true) {
  val context = LocalContext.current
  val animated = rememberMotionAllowed()

  val float = remember { mutableStateOf(0f) }
  val swing = remember { mutableStateOf(0f) }
  val blink = remember { mutableStateOf(1f) }
  val glow = remember { mutableStateOf(0f) }
  if (animated) {
    val transition = rememberInfiniteTransition(label = "mark")
    float.value =
      transition
        .animateFloat(
          0f, -40f,
          infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
          label = "float",
        ).value
    blink.value =
      transition
        .animateFloat(
          1f, 1f,
          infiniteRepeatable(
            keyframes {
              durationMillis = 5000
              1f at 0
              1f at 4600
              0.1f at 4750
              1f at 5000
            },
          ),
          label = "blink",
        ).value
    glow.value =
      transition
        .animateFloat(
          0f, 1f,
          infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
          label = "glow",
        ).value
  }

  if (animated) {
    swing.value =
      rememberInfiniteTransition(label = "swing")
        .animateFloat(-1f, 1f, infiniteRepeatable(tween(450, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "swing").value
  }

  val wave = remember { Animatable(0f) }
  val scope = rememberCoroutineScope()
  val waving = remember { mutableStateOf(false) }
  val startWave: () -> Unit = {
    if (animated && !waving.value) {
      waving.value = true
      scope.launch {
        wave.snapTo(0f)
        wave.animateTo(1f, tween(1900, easing = LinearEasing))
        wave.snapTo(0f)
        waving.value = false
      }
    }
  }
  LaunchedEffect(mood) {
    if (mood == PiMood.Greeting || (mood == PiMood.Idle && waveOnStart)) {
      delay(450)
      startWave()
    }
  }

  val still = mood == PiMood.Sleeping || mood == PiMood.Ended
  val pose =
    when (mood) {
      PiMood.Thinking -> Pose(eyeShift = swing.value * 16f)
      PiMood.Working -> Pose(armBob = swing.value * 14f)
      PiMood.NeedsYou -> Pose(raiseArm = true, ring = glow.value)
      PiMood.Success -> Pose(happy = true, hop = -kotlin.math.abs(swing.value) * 30f)
      PiMood.Error -> Pose(xEyes = true, antennaDrop = 34f)
      PiMood.Sleeping -> Pose(closed = true, z = glow.value)
      PiMood.Ended -> Pose(closed = true, dim = true)
      else -> Pose()
    }

  Canvas(
    modifier =
      modifier
        .size(size)
        .semantics { contentDescription = context.getString(mood.label) }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { startWave() },
  ) {
    drawMark(w = wave.value, floatY = if (still) 0f else float.value + pose.hop, blink = blink.value, glow = glow.value, pose = pose)
  }
}

/** The mark at rest as a quiet avatar: same PiCode face, no motion and no tap target. */
@Composable
fun PiFace(modifier: Modifier = Modifier, size: Dp = 28.dp) {
  Canvas(modifier = modifier.size(size)) {
    drawMark(w = 0f, floatY = 0f, blink = 1f, glow = 0f, pose = Pose())
  }
}

/** Mood-specific deviations from the idle pose. */
private data class Pose(
  val eyeShift: Float = 0f,
  val armBob: Float = 0f,
  val raiseArm: Boolean = false,
  val ring: Float = -1f,
  val happy: Boolean = false,
  val xEyes: Boolean = false,
  val closed: Boolean = false,
  val dim: Boolean = false,
  val z: Float = -1f,
  val hop: Float = 0f,
  val antennaDrop: Float = 0f,
)

private fun path(d: String): Path = PathParser().parsePathString(d).toPath()

private object Geometry {
  val zzz = path("M0 0 H70 L0 90 H70")
  val xA = path("M-28 -28 L28 28")
  val xB = path("M28 -28 L-28 28")
  val closedEye = path("M-32 0 H32")

  val antennaStem = path("M512 200 V152")
  val body = path("M360 640 V262 Q360 200 422 200 H602 Q664 200 664 262 V640")
  val bar = path("M268 432 H664")
  val arm = path("M664 432 H756")
  val forearm = path("M756 432 H852")
  val happyLeft = path("M424 332 Q452 290 480 332")
  val happyRight = path("M544 332 Q572 290 600 332")
  val waveLinesInner = path("M852 250 Q884 286 866 332")
  val waveLinesOuter = path("M902 214 Q952 276 926 352")
  val chevronLeft = path("M424 590 L360 660 L424 730")
  val chevronRight = path("M600 590 L664 660 L600 730")
}

/** Piecewise-linear interpolation over (progress, value) stops, like CSS keyframes. */
private fun keys(p: Float, vararg stops: Pair<Float, Float>): Float {
  if (p <= stops.first().first) return stops.first().second
  for (i in 1 until stops.size) {
    val (p1, v1) = stops[i]
    if (p <= p1) {
      val (p0, v0) = stops[i - 1]
      val t = if (p1 == p0) 1f else (p - p0) / (p1 - p0)
      return v0 + (v1 - v0) * t
    }
  }
  return stops.last().second
}

private fun DrawScope.drawMark(w: Float, floatY: Float, blink: Float, glow: Float, pose: Pose) {
  val unit = size.minDimension / 1024f
  val body = if (pose.dim) PiCodeColors.MarkBody.copy(alpha = 0.45f) else PiCodeColors.MarkBody
  val accent = if (pose.dim) PiCodeColors.MarkAccent.copy(alpha = 0.45f) else PiCodeColors.MarkAccent
  val round = { width: Float -> Stroke(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round) }

  // mark-lean / mark-arm / mark-forearm / eyes / lines / hop, as in the editor's onboarding.css
  val leanX = keys(w, 0f to 1f, 0.10f to 1.03f, 0.26f to 1f, 1f to 1f)
  val leanY = keys(w, 0f to 1f, 0.10f to 0.95f, 0.26f to 1f, 1f to 1f)
  val leanRot = keys(w, 0f to 0f, 0.10f to 0f, 0.26f to 5f, 0.82f to 4f, 1f to 0f)
  val armRot =
    if (pose.raiseArm) -16f else keys(w, 0f to 0f, 0.10f to 10f, 0.24f to -24f, 0.30f to -16f, 0.84f to -16f, 1f to 0f) + pose.armBob
  val foreScale = if (pose.raiseArm) 1f else keys(w, 0f to 0f, 0.14f to 0f, 0.26f to 1f, 0.86f to 1f, 1f to 0f)
  val foreRot =
    if (pose.raiseArm) -62f
    else keys(w, 0f to 0f, 0.14f to 0f, 0.26f to -75f, 0.38f to -45f, 0.50f to -78f, 0.62f to -45f, 0.74f to -75f, 0.86f to -55f, 1f to 0f)
  val standing = pose.happy || pose.xEyes || pose.closed
  val eyesOpen = if (standing) 0f else keys(w, 0f to 1f, 0.12f to 1f, 0.18f to 0f, 0.86f to 0f, 0.92f to 1f, 1f to 1f)
  val eyesHappy = if (pose.happy) 1f else if (standing) 0f else 1f - eyesOpen
  val linesAlpha = keys(w, 0f to 0f, 0.30f to 0f, 0.38f to 1f, 0.70f to 1f, 0.80f to 0f, 1f to 0f)
  val hopY = keys(w, 0f to 0f, 0.20f to 0f, 0.28f to -40f, 0.40f to 0f, 1f to 0f)
  val hopScale = keys(w, 0f to 1f, 0.20f to 1f, 0.28f to 1.15f, 0.40f to 1f, 1f to 1f)
  val glowScale = 1f + 0.25f * glow
  val glowAlpha = 1f - 0.55f * glow

  withTransform({
    scale(unit, unit, Offset.Zero)
    translate(0f, 92f + floatY)
  }) {
    withTransform({
      translate(0f, 0f)
      scale(leanX, leanY, Offset(512f, 650f))
      rotate(leanRot, Offset(512f, 650f))
    }) {
      drawPath(Geometry.antennaStem, body, style = round(60f))
      withTransform({
        translate(0f, hopY)
        scale(hopScale * glowScale, hopScale * glowScale, Offset(512f, 112f))
      }) {
        val center = Offset(512f, 112f + pose.antennaDrop)
        drawCircle(accent.copy(alpha = glowAlpha * (if (pose.antennaDrop > 0f) 0.6f else 1f)), radius = 48f, center = center)
        if (pose.ring >= 0f) {
          drawCircle(accent.copy(alpha = 0.7f * (1f - pose.ring)), radius = 56f + 44f * pose.ring, center = center, style = Stroke(14f))
        }
      }
      drawPath(Geometry.body, body, style = round(84f))
      drawPath(Geometry.bar, body, style = round(84f))

      withTransform({ rotate(armRot, Offset(664f, 432f)) }) {
        drawPath(Geometry.arm, body, style = round(84f))
        if (foreScale > 0.01f) {
          withTransform({
            scale(foreScale, foreScale, Offset(756f, 432f))
            rotate(foreRot, Offset(756f, 432f))
          }) {
            drawPath(Geometry.forearm, body, style = round(84f))
          }
        }
      }

      if (eyesOpen > 0.01f) {
        for (cx in floatArrayOf(452f, 572f)) {
          withTransform({ scale(1f, blink, Offset(cx + pose.eyeShift, 316f)) }) {
            drawCircle(accent.copy(alpha = eyesOpen), radius = 34f, center = Offset(cx + pose.eyeShift, 316f))
          }
        }
      }
      if (pose.closed) {
        for (cx in floatArrayOf(452f, 572f)) withTransform({ translate(cx, 322f) }) { drawPath(Geometry.closedEye, accent, style = round(30f)) }
      }
      if (pose.xEyes) {
        for (cx in floatArrayOf(452f, 572f)) {
          withTransform({ translate(cx, 316f) }) {
            drawPath(Geometry.xA, accent, style = round(28f))
            drawPath(Geometry.xB, accent, style = round(28f))
          }
        }
      }
      if (pose.z >= 0f) {
        withTransform({ translate(700f, 170f - 130f * pose.z) }) { drawPath(Geometry.zzz, accent.copy(alpha = 1f - pose.z), style = round(26f)) }
      }
      if (eyesHappy > 0.01f) {
        val happy = accent.copy(alpha = eyesHappy)
        drawPath(Geometry.happyLeft, happy, style = round(36f))
        drawPath(Geometry.happyRight, happy, style = round(36f))
      }
      drawOval(
        accent,
        topLeft = Offset(512f - 34f, 378f - 16f),
        size = Size(68f, 32f),
      )
      if (linesAlpha > 0.01f) {
        val lines = accent.copy(alpha = linesAlpha)
        drawPath(Geometry.waveLinesInner, lines, style = round(30f))
        drawPath(Geometry.waveLinesOuter, lines, style = round(30f))
      }
      drawPath(Geometry.chevronLeft, accent, style = round(84f))
      drawPath(Geometry.chevronRight, accent, style = round(84f))
    }
  }
}
