package dev.picode.mobile.tasks

import dev.picode.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TasksTest {
  @Test
  fun taskDurationReadsSecondsMinutesAndHours() {
    assertEquals(TaskDuration(DurationUnit.Seconds, 0), durationOf(1000, 0, 1000))
    assertEquals(TaskDuration(DurationUnit.Seconds, 30), durationOf(1000, 0, 31_000))
    assertEquals(TaskDuration(DurationUnit.Minutes, 2), durationOf(0 + 1, 0, 125_000))
    assertEquals(TaskDuration(DurationUnit.Hours, 1, 5), durationOf(1000, 1000 + (65 * 60 + 30) * 1000, 0))
    assertEquals(TaskDuration(DurationUnit.Seconds, 6), durationOf(1_000, 7_000, 99_000))
    assertNull(durationOf(0, 0, 99_000))
  }

  @Test
  fun taskStateAndKindMapFromWireAndHaveLabels() {
    assertEquals(TaskKind.Agent, TaskKind.fromWire("agent"))
    assertEquals(TaskKind.Chat, TaskKind.fromWire("chat"))
    assertEquals(TaskKind.Job, TaskKind.fromWire("something-new"))
    assertEquals(TaskState.Waiting, TaskState.fromWire("waiting"))
    assertEquals(TaskState.Done, TaskState.fromWire("done"))
    assertEquals(TaskState.Queued, TaskState.fromWire("future"))
    assertEquals(R.string.tasks_state_waiting, stateLabelRes(TaskState.Waiting))
    assertEquals(R.string.tasks_kind_job, kindLabelRes(TaskKind.Job))
  }

  @Test
  fun aTasksSnapshotFillsBothListsAndClearsErrors() {
    val running = listOf(PiTask("a", TaskKind.Job, TaskState.Running, "Tarea", "sleep 30", startedAt = 10))
    val finished = listOf(PiTask("b", TaskKind.Agent, TaskState.Done, "Revisor", "", startedAt = 1, endedAt = 2))
    val state = TasksState(error = "offline").withSnapshot(running, finished)
    assertEquals(true, state.loaded)
    assertEquals(running, state.running)
    assertEquals(finished, state.finished)
    assertNull(state.error)
    assertNotNull(state.failed("offline").error)
    assertEquals(TasksState(), state.cleared())
  }
}
