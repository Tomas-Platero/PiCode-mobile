package dev.picode.mobile.i18n

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.picode.mobile.R

/** How long ago something happened, as numbers; words and plurals come from the language of the phone. */
sealed interface Ago {
  data object JustNow : Ago
  data class Minutes(val n: Long) : Ago
  data class Hours(val n: Long) : Ago
  data class Days(val n: Long) : Ago
}

/** null when the time is unknown (0); a clock-skewed future time reads as "just now". */
fun agoOf(epochMs: Long, now: Long = System.currentTimeMillis()): Ago? {
  if (epochMs <= 0) return null
  val minutes = ((now - epochMs) / 60_000).coerceAtLeast(0)
  return when {
    minutes < 1 -> Ago.JustNow
    minutes < 60 -> Ago.Minutes(minutes)
    minutes < 24 * 60 -> Ago.Hours(minutes / 60)
    else -> Ago.Days(minutes / (24 * 60))
  }
}

@Composable
fun Ago.text(): String = when (this) {
  Ago.JustNow -> stringResource(R.string.ago_now)
  is Ago.Minutes -> stringResource(R.string.ago_minutes, n.toInt())
  is Ago.Hours -> stringResource(R.string.ago_hours, n.toInt())
  is Ago.Days -> stringResource(R.string.ago_days, n.toInt())
}

/** "5 min ago" in the phone's language; null when unknown. */
@Composable
fun relativeTime(epochMs: Long): String? = agoOf(epochMs)?.text()

/** How long the PC has been on, as numbers. */
sealed interface Uptime {
  data object LessThanMinute : Uptime
  data class Minutes(val m: Long) : Uptime
  data class HoursMinutes(val h: Long, val m: Long) : Uptime
  data class DaysHours(val d: Long, val h: Long) : Uptime
}

fun uptimeOf(seconds: Long): Uptime {
  val minutes = seconds / 60
  val hours = minutes / 60
  val days = hours / 24
  return when {
    minutes < 1 -> Uptime.LessThanMinute
    hours < 1 -> Uptime.Minutes(minutes)
    days < 1 -> Uptime.HoursMinutes(hours, minutes % 60)
    else -> Uptime.DaysHours(days, hours % 24)
  }
}

@Composable
fun Uptime.text(): String = when (this) {
  Uptime.LessThanMinute -> stringResource(R.string.uptime_less)
  is Uptime.Minutes -> stringResource(R.string.uptime_minutes, m.toInt())
  is Uptime.HoursMinutes -> stringResource(R.string.uptime_hours, h.toInt(), m.toInt())
  is Uptime.DaysHours -> pluralStringResource(R.plurals.uptime_days, d.toInt(), d.toInt(), h.toInt())
}
