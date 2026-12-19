package dev.picode.mobile.chat

import androidx.annotation.StringRes
import dev.picode.mobile.R

/** What Pi, the mascot, is doing. Always a pure function of app state, so it is testable and never out of sync. */
enum class PiMood(@StringRes val label: Int) {
  Idle(R.string.mood_idle),
  Greeting(R.string.mood_greeting),
  Thinking(R.string.mood_thinking),
  Working(R.string.mood_working),
  NeedsYou(R.string.mood_needs_you),
  Success(R.string.mood_success),
  Error(R.string.mood_error),
  Sleeping(R.string.mood_sleeping),
  Ended(R.string.mood_ended),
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
