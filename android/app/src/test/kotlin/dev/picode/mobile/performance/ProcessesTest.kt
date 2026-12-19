package dev.picode.mobile.performance

import dev.picode.mobile.UiState
import dev.picode.mobile.applyServer
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.parseServerMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProcessesTest {
  private fun p(pid: Long, kind: ProcessKind, cpu: Double, mem: Long, label: String = "Program $pid", brand: String? = null, detail: String? = null) =
    ProcessInfo(pid, kind, label, cpu, mem, brand, detail)

  private val sample = listOf(
    p(1, ProcessKind.Editor, 12.0, 800L shl 20, "Window"),
    p(2, ProcessKind.Agent, 40.0, 300L shl 20, "Agent"),
    p(3, ProcessKind.Mcp, 1.5, 120L shl 20, "Connected tool", brand = "sentry", detail = "Sentry"),
    p(4, ProcessKind.Memory, 0.5, 2000L shl 20, "Memory engine", brand = "engram"),
    p(5, ProcessKind.Job, 6.0, 50L shl 20, "Background work"),
    p(6, ProcessKind.Terminal, 0.0, 10L shl 20, "Terminal"),
    p(7, ProcessKind.Other, 2.0, 30L shl 20, "Helper"),
  )

  // ---- protocol ----

  @Test
  fun aListOfProgramsIsParsed() {
    val m = parseServerMessage("""{"type":"processes","at":1,"available":true,"items":[{"pid":10,"kind":"mcp","label":"Connected tool","cpu":1.5,"memory":125829120,"brand":"sentry","detail":"Sentry"},{"pid":11,"kind":"editor","label":"Window","cpu":12,"memory":838860800}]}""") as ServerMessage.Processes
    assertTrue(m.available)
    assertEquals(listOf(p(10, ProcessKind.Mcp, 1.5, 125829120, "Connected tool", "sentry", "Sentry"), p(11, ProcessKind.Editor, 12.0, 838860800, "Window")), m.items)
  }

  @Test
  fun anUnknownKindIsJustOther() {
    val m = parseServerMessage("""{"type":"processes","at":1,"available":true,"items":[{"pid":1,"kind":"spaceship","label":"X","cpu":1,"memory":1}]}""") as ServerMessage.Processes
    assertEquals(ProcessKind.Other, m.items.single().kind)
  }

  @Test
  fun nonsenseIsClampedOrSkipped() {
    val m = parseServerMessage("""{"type":"processes","at":1,"available":true,"items":[{"label":"no pid","cpu":1,"memory":1},{"pid":2,"kind":"job","label":"hot","cpu":250,"memory":-5}]}""") as ServerMessage.Processes
    assertEquals(1, m.items.size)
    assertEquals(100.0, m.items.single().cpu, 0.0)
    assertEquals(0L, m.items.single().memory)
  }

  @Test
  fun anUnreadableSystemIsNotAnEmptyOne() {
    val m = parseServerMessage("""{"type":"processes","at":1,"available":false,"items":[]}""") as ServerMessage.Processes
    assertFalse(m.available)
  }

  @Test
  fun theRequestHasNoFields() {
    assertEquals("""{"type":"get_processes"}""", ClientMessages.getProcesses())
  }

  // ---- filters, sort, totals ----

  @Test
  fun allShowsEverything() {
    assertEquals(7, visible(sample, ProcessFilter.All, ProcessSort.Processor).size)
  }

  @Test
  fun eachFilterKeepsItsKinds() {
    fun ids(f: ProcessFilter) = visible(sample, f, ProcessSort.Processor).map { it.pid }.toSet()
    assertEquals(setOf(1L), ids(ProcessFilter.Window))
    assertEquals(setOf(2L), ids(ProcessFilter.Agents))
    assertEquals(setOf(3L, 4L), ids(ProcessFilter.Tools))
    assertEquals(setOf(5L), ids(ProcessFilter.Background))
    assertEquals(setOf(6L), ids(ProcessFilter.Terminals))
    assertEquals(setOf(7L), ids(ProcessFilter.Other))
  }

  @Test
  fun processorOrderPutsTheBusiestFirstAndMemoryTheBiggest() {
    assertEquals(listOf(2L, 1L, 5L), visible(sample, ProcessFilter.All, ProcessSort.Processor).take(3).map { it.pid })
    assertEquals(listOf(4L, 1L, 2L), visible(sample, ProcessFilter.All, ProcessSort.Memory).take(3).map { it.pid })
  }

  @Test
  fun equalValuesKeepAStableOrder() {
    val twins = listOf(p(9, ProcessKind.Job, 5.0, 1), p(3, ProcessKind.Job, 5.0, 1))
    assertEquals(listOf(3L, 9L), visible(twins, ProcessFilter.All, ProcessSort.Processor).map { it.pid })
  }

  @Test
  fun onlyProgramsThatLookAlikeNeedTheirNumber() {
    val items = listOf(
      p(1, ProcessKind.Editor, 1.0, 1, label = "Helper"),
      p(2, ProcessKind.Editor, 1.0, 1, label = "Helper"),
      p(3, ProcessKind.Editor, 1.0, 1, label = "Language server", detail = "Python"),
      p(4, ProcessKind.Editor, 1.0, 1, label = "Language server", detail = "Go"),
      p(5, ProcessKind.Editor, 1.0, 1, label = "Window"),
    )
    assertEquals(setOf(1L, 2L), lookAlikes(items))
  }

  @Test
  fun totalsAddUpTheShownPrograms() {
    val t = totalsOf(sample)
    assertEquals(62.0, t.cpu, 0.0001)
    assertEquals((800L + 300 + 120 + 2000 + 50 + 10 + 30) shl 20, t.memory)
    assertEquals(7, t.count)
  }

  @Test
  fun totalCpuNeverPassesAHundred() {
    assertEquals(100.0, totalsOf(listOf(p(1, ProcessKind.Job, 80.0, 1), p(2, ProcessKind.Job, 70.0, 1))).cpu, 0.0)
  }

  @Test
  fun heavyProgramsAreColoured() {
    assertEquals(Level.Normal, programCpuLevel(50.0))
    assertEquals(Level.Warning, programCpuLevel(50.1))
    assertEquals(Level.Warning, programCpuLevel(80.0))
    assertEquals(Level.Critical, programCpuLevel(80.1))
    assertEquals(Level.Normal, programMemoryLevel(1L shl 30))
    assertEquals(Level.Warning, programMemoryLevel((1L shl 30) + 1))
  }

  @Test
  fun aBrandIsShownAsItsInitial() {
    assertEquals("S", badgeLetter(p(1, ProcessKind.Mcp, 0.0, 0, brand = "sentry")))
    assertNull(badgeLetter(p(1, ProcessKind.Mcp, 0.0, 0)))
  }

  @Test
  fun processorUseReadsLikeAPerson() {
    assertEquals("0%", formatCpu(0.0))
    assertEquals("<1%", formatCpu(0.4))
    assertEquals("1%", formatCpu(0.6))
    assertEquals("12%", formatCpu(12.4))
    assertEquals("100%", formatCpu(100.0))
  }

  // ---- state ----

  @Test
  fun programsFillTheStateAndSurviveFilterChanges() {
    val s = UiState().applyServer(ServerMessage.Processes(1, true, sample))
    assertEquals(7, s.performance.processes!!.size)
    val f = s.performance.copy(filter = ProcessFilter.Agents).withProcesses(sample, true)
    assertEquals(ProcessFilter.Agents, f.filter)
  }

  @Test
  fun anUnavailableAnswerIsRemembered() {
    val s = PerformanceState().withProcesses(emptyList(), false)
    assertFalse(s.processesAvailable)
    assertTrue(s.processes!!.isEmpty())
  }

  @Test
  fun leavingTheScreenForgetsTheProgramsAndTheChoices() {
    val s = PerformanceState(filter = ProcessFilter.Tools, sort = ProcessSort.Memory).withProcesses(sample, true).cleared()
    assertNull(s.processes)
    assertEquals(ProcessFilter.All, s.filter)
    assertEquals(ProcessSort.Processor, s.sort)
  }
}
