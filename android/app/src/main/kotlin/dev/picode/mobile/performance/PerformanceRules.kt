package dev.picode.mobile.performance

import java.util.Locale

/** One reading of the PC: only numbers, never process names or paths. */
data class Reading(
  val at: Long,
  /** 0..100 */
  val cpuPercent: Double,
  val cores: Int,
  /** Bytes. */
  val memoryTotal: Long,
  val memoryUsed: Long,
  /** Everything PiCode runs, in bytes; null when the PC did not say. */
  val picodeMemory: Long?,
  val picodeProcesses: Int?,
  val uptimeSec: Long,
) {
  val memoryPercent: Double get() = memoryUsed * 100.0 / memoryTotal
}

enum class Level { Normal, Warning, Critical }

/** Amber above 80 %, red above 95 %: the same limits the usage meters use. */
fun levelFor(percent: Double): Level = when {
  percent > 95.0 -> Level.Critical
  percent > 80.0 -> Level.Warning
  else -> Level.Normal
}

const val HISTORY_SIZE = 60

/** The last readings kept on the phone (a few minutes), newest last. */
data class PerformanceState(
  val readings: List<Reading> = emptyList(),
  val error: String? = null,
  /** The programs running now; null until the PC answers. */
  val processes: List<ProcessInfo>? = null,
  /** False when the PC would not let PiCode read them, which is not the same as nothing running. */
  val processesAvailable: Boolean = true,
  val filter: ProcessFilter = ProcessFilter.All,
  val sort: ProcessSort = ProcessSort.Processor,
) {
  fun withProcesses(items: List<ProcessInfo>, available: Boolean) = copy(processes = items, processesAvailable = available)

  val latest: Reading? get() = readings.lastOrNull()

  fun plus(reading: Reading) = copy(readings = (readings + reading).takeLast(HISTORY_SIZE), error = null)

  /** Leaving the screen forgets the history: the next visit starts a fresh chart. */
  fun cleared() = PerformanceState()
}

fun formatMemory(bytes: Long, locale: Locale = Locale.US): String {
  val mb = bytes / (1024.0 * 1024.0)
  return if (mb < 1024.0) String.format(locale, "%.0f MB", mb) else String.format(locale, "%.1f GB", mb / 1024.0)
}
