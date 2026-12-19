package dev.picode.mobile.chat

import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduleTest {
  private val zone = ZoneId.of("UTC")
  private fun instant(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
    LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

  @Test
  fun quickOffsetsAddTheExpectedTime() {
    val now = instant(2026, 2, 10, 14, 30)
    assertEquals(instant(2026, 2, 10, 14, 40), ScheduleTimes.inTenMinutes(now))
    assertEquals(instant(2026, 2, 10, 15, 30), ScheduleTimes.inOneHour(now))
  }

  @Test
  fun tomorrowAtNineUsesTheNextCalendarDay() {
    val morning = instant(2026, 2, 10, 8, 0)
    val evening = instant(2026, 2, 10, 23, 59)
    assertEquals(instant(2026, 2, 11, 9, 0), ScheduleTimes.tomorrowAtNine(morning, zone))
    assertEquals(instant(2026, 2, 11, 9, 0), ScheduleTimes.tomorrowAtNine(evening, zone))
  }

  @Test
  fun scheduledMessagesAreParsedAndMalformedEntriesSkipped() {
    val json = Json.parseToJsonElement("""{"id":"a","message":"later","at":1700000000000}""").jsonObject
    assertEquals(ScheduledMessage("a", "later", 1700000000000), scheduledMessageFromJson(json))
    assertNull(scheduledMessageFromJson(Json.parseToJsonElement("""{"id":"a","message":"later"}""").jsonObject))
    assertNull(scheduledMessageFromJson(Json.parseToJsonElement("""{"id":"","message":"later","at":1}""").jsonObject))
  }
}
