package dev.picode.mobile.chat

/** What Pi, the mascot, is doing. Always a pure function of app state, so it is testable and never out of sync. */
enum class PiMood(val label: String) {
  Idle("PiCode is ready"),
  Greeting("PiCode says hello"),
  Thinking("PiCode is thinking"),
  Working("PiCode is working"),
  NeedsYou("PiCode needs your answer"),
  Success("PiCode finished"),
  Error("PiCode hit a problem"),
  Sleeping("PiCode is waiting for your PC"),
  Ended("This session has ended"),
}

/**
 * @param celebrate true for a few seconds after a run settled cleanly (the screen owns that timer).
 */
fun moodFor(state: ChatState, connected: Boolean, celebrate: Boolean = false): PiMood {
  val last = state.items.lastOrNull()
  return when {
    state.ended -> PiMood.Ended
    !connected -> PiMood.Sleeping
    state.approval != null -> PiMood.NeedsYou
    state.running && last is ToolCall && last.status == ToolStatus.Running -> PiMood.Working
    state.running && last is AssistantMessage && last.text.isNotEmpty() -> PiMood.Working
    state.running || state.loadingHistory -> PiMood.Thinking
    last is ToolCall && last.status == ToolStatus.Failed -> PiMood.Error
    celebrate -> PiMood.Success
    else -> PiMood.Idle
  }
}
