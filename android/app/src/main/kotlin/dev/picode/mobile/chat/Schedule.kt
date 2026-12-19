package dev.picode.mobile.chat

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

data class ScheduledMessage(val id: String, val message: String, val at: Long)

data class ScheduledState(
  val items: List<ScheduledMessage> = emptyList(),
  val loading: Boolean = false,
  val adding: Boolean = false,
  /** Id of the item being cancelled, while its answer is on the way. */
  val cancelling: String? = null,
  val error: String? = null,
  /** Set once when a message was just scheduled; the chat clears the draft and confirms it. */
  val justAdded: ScheduledMessage? = null,
)

object ScheduleTimes {
  const val TEN_MINUTES_MS = 10 * 60_000L
  const val ONE_HOUR_MS = 60 * 60_000L

  fun inTenMinutes(now: Long): Long = now + TEN_MINUTES_MS
  fun inOneHour(now: Long): Long = now + ONE_HOUR_MS

  /** Tomorrow at 09:00 in [zone]. */
  fun tomorrowAtNine(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1)
    return date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
  }

  fun format(at: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
      .withLocale(locale)
      .withZone(zone)
      .format(Instant.ofEpochMilli(at))
}

fun scheduledMessageFromJson(obj: JsonObject): ScheduledMessage? {
  val id = (obj["id"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
  val message = (obj["message"] as? JsonPrimitive)?.contentOrNull ?: return null
  val at = (obj["at"] as? JsonPrimitive)?.longOrNull ?: return null
  return ScheduledMessage(id, message, at)
}
