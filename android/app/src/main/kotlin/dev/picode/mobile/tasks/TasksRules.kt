package dev.picode.mobile.tasks

import androidx.annotation.StringRes
import dev.picode.mobile.R

/** What sort of work a task is: a chat answering, a command the agent launched, or an agent. */
enum class TaskKind {
  Chat, Job, Agent;

  companion object {
    fun fromWire(value: String?): TaskKind = when (value) {
      "chat" -> Chat
      "agent" -> Agent
      else -> Job
    }
  }
}

/** How a task stands; unknown values from a newer bridge read as queued/stopped. */
enum class TaskState {
  Queued, Running, Waiting, Done, Failed, Stopped;

  companion object {
    fun fromWire(value: String?): TaskState = when (value) {
      "queued" -> Queued
      "running" -> Running
      "waiting" -> Waiting
      "done" -> Done
      "failed" -> Failed
      "stopped" -> Stopped
      else -> Queued
    }
  }
}

data class PiTask(
  val id: String,
  val kind: TaskKind,
  val state: TaskState,
  val title: String,
  /** The command or current step; may be empty. */
  val activity: String,
  val startedAt: Long = 0,
  val endedAt: Long = 0,
)

/** What the Tasks screens know. Read only: nothing here can change or stop a task. */
data class TasksState(
  /** True once the PC answered at least once. */
  val loaded: Boolean = false,
  val running: List<PiTask> = emptyList(),
  val finished: List<PiTask> = emptyList(),
  val error: String? = null,
) {
  fun withSnapshot(running: List<PiTask>, finished: List<PiTask>) =
    copy(loaded = true, running = running, finished = finished, error = null)

  fun failed(message: String) = copy(error = message)

  fun cleared() = TasksState()
}

/** One task opened from the conversation's panel: its live output or transcript. */
data class TaskDetailState(
  val taskId: String,
  val title: String,
  val kind: TaskKind,
  val loading: Boolean = true,
  val available: Boolean = true,
  val content: String = "",
) {
  fun withAnswer(available: Boolean, content: String) =
    copy(loading = false, available = available, content = if (available) content else this.content)

  fun failed() = copy(loading = false, available = false)
}

enum class DurationUnit { Seconds, Minutes, Hours }

/** A task's clock on the phone, in the phone's language. */
data class TaskDuration(val unit: DurationUnit, val first: Long, val second: Long = 0)

/** How long a task has been (or was) out; null when the PC gave no start time. */
fun durationOf(startedAt: Long, endedAt: Long, now: Long): TaskDuration? {
  if (startedAt <= 0) return null
  val end = if (endedAt > 0) endedAt else now
  val seconds = ((end - startedAt).coerceAtLeast(0)) / 1000
  return when {
    seconds < 60 -> TaskDuration(DurationUnit.Seconds, seconds)
    seconds < 3600 -> TaskDuration(DurationUnit.Minutes, seconds / 60)
    else -> {
      val hours = seconds / 3600
      TaskDuration(DurationUnit.Hours, hours, (seconds % 3600) / 60)
    }
  }
}

@StringRes
fun stateLabelRes(state: TaskState): Int = when (state) {
  TaskState.Queued -> R.string.tasks_state_queued
  TaskState.Running -> R.string.tasks_running
  TaskState.Waiting -> R.string.tasks_state_waiting
  TaskState.Done -> R.string.tasks_state_done
  TaskState.Failed -> R.string.tasks_state_failed
  TaskState.Stopped -> R.string.tasks_state_stopped
}

@StringRes
fun kindLabelRes(kind: TaskKind): Int = when (kind) {
  TaskKind.Chat -> R.string.tasks_kind_chat
  TaskKind.Job -> R.string.tasks_kind_job
  TaskKind.Agent -> R.string.tasks_kind_agent
}
