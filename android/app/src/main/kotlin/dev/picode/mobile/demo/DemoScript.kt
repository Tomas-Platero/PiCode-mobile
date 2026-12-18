package dev.picode.mobile.demo

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** A step of the offline demo: the recorded pi run, paced like a real one, with one question for the user. */
sealed interface DemoStep {
  data class Emit(val event: JsonObject, val delayMs: Long) : DemoStep

  /** Show the question and wait for the user; nothing runs on any machine. */
  data class AskUser(val event: JsonObject) : DemoStep
}

fun parseDemoEvents(jsonl: String): List<JsonObject> =
  jsonl.lineSequence().filter { it.isNotBlank() }.mapNotNull { runCatching { Json.parseToJsonElement(it).jsonObject }.getOrNull() }.toList()

fun demoScript(events: List<JsonObject>): List<DemoStep> {
  val steps = mutableListOf<DemoStep>()
  var asked = false
  for (event in events) {
    val type = (event["type"] as? kotlinx.serialization.json.JsonPrimitive)?.content
    if (type == "extension_ui_request") continue // the recording's own status lines are noise in a demo
    if (type == "tool_execution_start" && !asked) {
      asked = true
      steps += DemoStep.AskUser(
        buildJsonObject {
          put("type", "extension_ui_request")
          put("id", "demo-approval")
          put("method", "confirm")
          put("title", "Let PiCode read notes.txt?")
          put("message", "This is a demo: nothing on your PC is touched. On a real session, PiCode asks before it acts.")
        },
      )
    }
    val delay = when (type) {
      "message_update" -> 35L
      "tool_execution_start" -> 350L
      "tool_execution_end" -> 800L
      "agent_start" -> 400L
      else -> 90L
    }
    steps += DemoStep.Emit(event, delay)
  }
  return steps
}
