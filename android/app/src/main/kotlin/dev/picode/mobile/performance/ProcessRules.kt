package dev.picode.mobile.performance

import androidx.annotation.StringRes
import dev.picode.mobile.R

/** What a program on the PC is for, as PiCode's editor groups them. */
enum class ProcessKind {
  Agent, Memory, Mcp, Job, Terminal, Editor, Other;

  companion object {
    fun fromWire(value: String?): ProcessKind = when (value) {
      "agent" -> Agent
      "memory" -> Memory
      "mcp" -> Mcp
      "job" -> Job
      "terminal" -> Terminal
      "editor" -> Editor
      else -> Other
    }
  }
}

/** One program PiCode's editor started. Only numbers and plain words: never a path or a command line. */
data class ProcessInfo(
  val pid: Long,
  val kind: ProcessKind,
  val label: String,
  /** 0..100, a share of the whole PC. */
  val cpu: Double,
  /** Bytes. */
  val memory: Long,
  /** The service it belongs to (sentry, vercel…), when it has one. */
  val brand: String?,
  /** Tells apart programs that share a label, e.g. the extension's name. */
  val detail: String?,
)

enum class ProcessFilter(@StringRes val label: Int) {
  All(R.string.filter_all),
  Window(R.string.filter_window),
  Agents(R.string.filter_agents),
  Tools(R.string.filter_tools),
  Background(R.string.filter_background),
  Terminals(R.string.filter_terminals),
  Other(R.string.filter_other);

  fun matches(kind: ProcessKind): Boolean = when (this) {
    All -> true
    Window -> kind == ProcessKind.Editor
    Agents -> kind == ProcessKind.Agent
    Tools -> kind == ProcessKind.Mcp || kind == ProcessKind.Memory
    Background -> kind == ProcessKind.Job
    Terminals -> kind == ProcessKind.Terminal
    Other -> kind == ProcessKind.Other
  }
}

enum class ProcessSort(@StringRes val label: Int) { Processor(R.string.sort_processor), Memory(R.string.sort_memory) }

/** The programs to show: the chosen kinds, the busiest (or biggest) first; ties keep a steady order. */
fun visible(items: List<ProcessInfo>, filter: ProcessFilter, sort: ProcessSort): List<ProcessInfo> {
  val shown = items.filter { filter.matches(it.kind) }
  return when (sort) {
    ProcessSort.Processor -> shown.sortedWith(compareByDescending<ProcessInfo> { it.cpu }.thenBy { it.pid })
    ProcessSort.Memory -> shown.sortedWith(compareByDescending<ProcessInfo> { it.memory }.thenBy { it.pid })
  }
}

/** Programs with the same name and detail as another one: only these show their number on the PC. */
fun lookAlikes(items: List<ProcessInfo>): Set<Long> =
  items.groupBy { it.label to it.detail }.values.filter { it.size > 1 }.flatten().map { it.pid }.toSet()

data class Totals(val cpu: Double, val memory: Long, val count: Int)

fun totalsOf(items: List<ProcessInfo>) = Totals(items.sumOf { it.cpu }.coerceAtMost(100.0), items.sumOf { it.memory }, items.size)

/** A single program: amber above half the processor, red above 80 %. */
fun programCpuLevel(cpu: Double): Level = when {
  cpu > 80.0 -> Level.Critical
  cpu > 50.0 -> Level.Warning
  else -> Level.Normal
}

/** Amber above 1 GB. */
fun programMemoryLevel(bytes: Long): Level = if (bytes > (1L shl 30)) Level.Warning else Level.Normal

/** The first letter of the service it belongs to, in place of a logo; null when it has none. */
fun badgeLetter(p: ProcessInfo): String? = p.brand?.trim()?.firstOrNull()?.uppercase()

/** "12%", "<1%" for a trace, "0%" for nothing. */
fun formatCpu(cpu: Double): String = when {
  cpu <= 0.0 -> "0%"
  cpu < 0.5 -> "<1%"
  else -> "${Math.round(cpu)}%"
}
