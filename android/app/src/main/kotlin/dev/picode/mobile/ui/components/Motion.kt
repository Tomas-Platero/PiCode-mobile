package dev.picode.mobile.ui.components

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** The "Playful animations" switch of Settings, for everything that moves on its own. */
val LocalPlayfulAnimations = compositionLocalOf { true }

/** Nothing moves when the person switched it off here or removed animations in Android. */
fun motionAllowed(playful: Boolean, systemScale: Float): Boolean = playful && systemScale > 0f

@Composable
fun rememberMotionAllowed(): Boolean {
  val context = LocalContext.current
  val scale = remember { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) }
  return motionAllowed(LocalPlayfulAnimations.current, scale)
}

/**
 * The value of a repeating animation at [ms], like CSS keyframes: [stops] are (fraction of [period], value),
 * eased between them. [ms] is null when nothing moves, which gives [rest].
 */
fun cycle(ms: Long?, period: Int, rest: Float, vararg stops: Pair<Float, Float>): Float {
  if (ms == null) return rest
  val p = (ms % period).toFloat() / period
  if (p <= stops.first().first) return stops.first().second
  for (i in 1 until stops.size) {
    val (p1, v1) = stops[i]
    if (p <= p1) {
      val (p0, v0) = stops[i - 1]
      val t = if (p1 == p0) 1f else (p - p0) / (p1 - p0)
      return v0 + (v1 - v0) * t * t * (3f - 2f * t)
    }
  }
  return stops.last().second
}
