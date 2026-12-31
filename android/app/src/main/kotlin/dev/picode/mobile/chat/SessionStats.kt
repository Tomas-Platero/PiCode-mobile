package dev.picode.mobile.chat

import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** What pi's `get_session_stats` says about a conversation. Null fields are ones it does not know yet. */
data class SessionStats(
  val contextTokens: Long? = null,
  val contextWindow: Long? = null,
  /** How full the context is, 0 to 100; unknown right after compacting. */
  val percent: Int? = null,
  val totalTokens: Long? = null,
  val cost: Double? = null,
  val messages: Long? = null,
)

fun sessionStats(data: JsonObject): SessionStats {
  val context = data["contextUsage"] as? JsonObject
  return SessionStats(
    contextTokens = context?.number("tokens")?.longOrNull,
    contextWindow = context?.number("contextWindow")?.longOrNull,
    percent = context?.number("percent")?.doubleOrNull?.roundToInt()?.coerceIn(0, 100),
    totalTokens = (data["tokens"] as? JsonObject)?.number("total")?.longOrNull,
    cost = data.number("cost")?.doubleOrNull,
    messages = data.number("totalMessages")?.longOrNull,
  )
}

/** 950, 12.3k, 200k, 1.2M. */
fun shortCount(count: Long, locale: Locale): String {
  val (value, unit) = when {
    count < 1_000 -> return count.toString()
    count < 1_000_000 -> count / 1_000.0 to "k"
    else -> count / 1_000_000.0 to "M"
  }
  val digits = if (value >= 100 || value == value.toLong().toDouble()) 0 else 1
  return String.format(locale, "%.${digits}f%s", value, unit)
}

private fun JsonObject.number(key: String) = this[key] as? JsonPrimitive
