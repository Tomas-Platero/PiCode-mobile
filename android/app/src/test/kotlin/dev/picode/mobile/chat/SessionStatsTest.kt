package dev.picode.mobile.chat

import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionStatsTest {
  private fun parse(text: String) = sessionStats(Json.parseToJsonElement(text).jsonObject)

  @Test
  fun readsWhatPiReports() {
    val stats = parse("""{"totalMessages":22,"tokens":{"total":105000},"cost":0.45,"contextUsage":{"tokens":60000,"contextWindow":200000,"percent":30}}""")
    assertEquals(SessionStats(60_000, 200_000, 30, 105_000, 0.45, 22), stats)
  }

  @Test
  fun thePercentageIsUnknownRightAfterCompacting() {
    val stats = parse("""{"tokens":{"total":5},"contextUsage":{"tokens":null,"contextWindow":200000,"percent":null}}""")
    assertNull(stats.contextTokens)
    assertNull(stats.percent)
    assertNull(parse("{}").percent)
  }

  @Test
  fun aPercentageOutOfRangeIsClamped() {
    assertEquals(100, parse("""{"contextUsage":{"tokens":9,"contextWindow":3,"percent":300.4}}""").percent)
  }

  @Test
  fun largeCountsAreShortened() {
    assertEquals(listOf("950", "12.3k", "200k", "1.2M"), listOf(950L, 12_340L, 200_000L, 1_200_000L).map { shortCount(it, Locale.US) })
    assertEquals("12,3k", shortCount(12_340, Locale.GERMANY))
  }
}
