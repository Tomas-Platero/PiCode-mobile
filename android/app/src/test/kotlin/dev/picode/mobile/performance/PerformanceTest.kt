package dev.picode.mobile.performance

import dev.picode.mobile.i18n.Uptime
import dev.picode.mobile.i18n.uptimeOf
import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.parseServerMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceTest {
  private val full = """{"type":"performance","at":1700000000000,"cpuPercent":37.5,"cores":8,"memory":{"total":34359738368,"used":13314398618},"picode":{"memory":1288490188,"processes":6},"uptimeSec":273600}"""

  private fun reading(cpu: Double = 10.0, at: Long = 1L) = Reading(at, cpu, 8, 1000, 500, null, null, 60)

  // ---- protocol ----

  @Test
  fun aFullReadingIsParsed() {
    val r = (parseServerMessage(full) as ServerMessage.Performance).reading
    assertEquals(1700000000000, r.at)
    assertEquals(37.5, r.cpuPercent, 0.0)
    assertEquals(8, r.cores)
    assertEquals(34359738368, r.memoryTotal)
    assertEquals(13314398618, r.memoryUsed)
    assertEquals(1288490188L, r.picodeMemory)
    assertEquals(6, r.picodeProcesses)
    assertEquals(273600L, r.uptimeSec)
  }

  @Test
  fun thePiCodeBlockMayBeMissing() {
    val r = (parseServerMessage("""{"type":"performance","at":1,"cpuPercent":5,"cores":4,"memory":{"total":100,"used":50},"uptimeSec":9}""") as ServerMessage.Performance).reading
    assertNull(r.picodeMemory)
    assertNull(r.picodeProcesses)
  }

  @Test
  fun nonsenseNumbersAreRejectedNotDrawn() {
    assertNull(parseServerMessage("""{"type":"performance","at":1,"cpuPercent":5,"cores":4,"memory":{"total":100,"used":500},"uptimeSec":9}"""))
    assertNull(parseServerMessage("""{"type":"performance","at":1,"cpuPercent":5,"cores":4,"memory":{"total":0,"used":0},"uptimeSec":9}"""))
    assertNull(parseServerMessage("""{"type":"performance","at":1,"cores":4,"memory":{"total":100,"used":5},"uptimeSec":9}"""))
  }

  @Test
  fun cpuIsKeptBetweenZeroAndAHundred() {
    val r = (parseServerMessage("""{"type":"performance","at":1,"cpuPercent":140,"cores":4,"memory":{"total":100,"used":5},"uptimeSec":9}""") as ServerMessage.Performance).reading
    assertEquals(100.0, r.cpuPercent, 0.0)
  }

  @Test
  fun theRequestHasNoFields() {
    assertEquals("""{"type":"get_performance"}""", ClientMessages.getPerformance())
  }

  // ---- levels and text ----

  @Test
  fun amberAboveEightyAndRedAboveNinetyFive() {
    assertEquals(Level.Normal, levelFor(80.0))
    assertEquals(Level.Warning, levelFor(80.1))
    assertEquals(Level.Warning, levelFor(95.0))
    assertEquals(Level.Critical, levelFor(95.1))
  }

  @Test
  fun memoryPercentIsUsedOverTotal() {
    assertEquals(25.0, reading().copy(memoryTotal = 200, memoryUsed = 50).memoryPercent, 0.0001)
  }

  @Test
  fun bytesAreWrittenInTheRightUnit() {
    assertEquals("512 MB", formatMemory(512L * 1024 * 1024))
    assertEquals("1.5 GB", formatMemory(1536L * 1024 * 1024))
    assertEquals("31.8 GB", formatMemory(34_146_000_000L))
    assertEquals("0 MB", formatMemory(0))
  }

  @Test
  fun uptimeReadsLikeAPerson() {
    assertEquals(Uptime.LessThanMinute, uptimeOf(30))
    assertEquals(Uptime.Minutes(5), uptimeOf(300))
    assertEquals(Uptime.HoursMinutes(3, 20), uptimeOf(3 * 3600 + 20 * 60))
    assertEquals(Uptime.DaysHours(3, 4), uptimeOf(3 * 86400 + 4 * 3600 + 120))
    assertEquals(Uptime.DaysHours(1, 0), uptimeOf(86400 + 59))
    assertEquals("1,5 GB", formatMemory(1536L * 1024 * 1024, java.util.Locale.GERMANY))
  }

  // ---- history ----

  @Test
  fun onlyTheLastSixtyReadingsAreKept() {
    var s = PerformanceState()
    repeat(75) { s = s.plus(reading(at = it.toLong())) }
    assertEquals(60, s.readings.size)
    assertEquals(15L, s.readings.first().at)
    assertEquals(74L, s.latest!!.at)
  }

  @Test
  fun aReadingFillsTheStateAndClearsTheError() {
    val s = UiState().applyServer(ServerMessage.Performance(reading()))
    assertEquals(1, s.performance.readings.size)
    assertNull(s.performance.error)
  }

  @Test
  fun theHistoryRestartsWhenTheScreenIsLeft() {
    val s = PerformanceState().plus(reading())
    assertTrue(s.cleared().readings.isEmpty())
  }
}
