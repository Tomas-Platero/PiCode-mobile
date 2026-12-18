package dev.picode.mobile.demo

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.approvalResolved
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Plays [DemoScript] through the real chat reducer, so the demo is the real chat UI with no PC involved. */
class DemoSession(private val scope: CoroutineScope, private val script: List<DemoStep>) {
  private val _state = MutableStateFlow(ChatState())
  val state: StateFlow<ChatState> = _state.asStateFlow()

  private var job: Job? = null
  private var answer: CompletableDeferred<Boolean>? = null
  private var seq = 0L

  fun start() {
    stop()
    _state.value = ChatState()
    seq = 0
    job = scope.launch {
      for (step in script) {
        when (step) {
          is DemoStep.Emit -> {
            delay(step.delayMs)
            emit(step.event)
          }
          is DemoStep.AskUser -> {
            emit(step.event)
            val gate = CompletableDeferred<Boolean>().also { answer = it }
            val approved = gate.await()
            _state.value = _state.value.approvalResolved(DEMO_APPROVAL_ID)
            if (!approved) { emit(settled()); return@launch }
          }
        }
      }
    }
  }

  fun respond(approved: Boolean) {
    answer?.complete(approved)
  }

  /** The user pressed stop: end the run like pi's `agent_settled` would. */
  fun stop() {
    job?.cancel()
    answer = null
    if (_state.value.running) emit(settled())
  }

  private fun emit(event: JsonObject) {
    _state.value = _state.value.apply(++seq, event)
  }

  private fun settled() = buildJsonObject { put("type", "agent_settled") }

  private companion object {
    const val DEMO_APPROVAL_ID = "demo-approval"
  }
}
