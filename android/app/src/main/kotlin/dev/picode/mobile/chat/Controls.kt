package dev.picode.mobile.chat

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** A model pi can run. [provider] + [id] identify it; [name] is only a label. */
data class ModelOption(val provider: String, val id: String, val name: String, val reasoning: Boolean)

/** What the phone knows about the open session's model and reasoning effort, as reported by pi. */
data class Controls(
  val model: ModelOption? = null,
  val thinkingLevel: String? = null,
  val models: List<ModelOption> = emptyList(),
  val levels: List<String> = emptyList(),
) {
  fun isCurrent(option: ModelOption) = model?.provider == option.provider && model.id == option.id

  /** `get_state`: keep what we knew when pi leaves a field out. */
  fun withState(data: JsonObject): Controls =
    copy(
      model = (data["model"] as? JsonObject)?.toModel() ?: model,
      thinkingLevel = data.text("thinkingLevel") ?: thinkingLevel,
    )

  /** `get_available_models`: entries without an id or provider are skipped, a missing name falls back to the id. */
  fun withModels(data: JsonObject): Controls =
    copy(models = (data["models"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.toModel() } ?: models)

  fun withLevels(data: JsonObject): Controls =
    copy(levels = (data["levels"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: levels)

  /** `set_model` answers with the model that is now active. */
  fun withModelSet(data: JsonObject): Controls = copy(model = data.toModel() ?: model)
}

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.toModel(): ModelOption? {
  val id = text("id") ?: return null
  val provider = text("provider") ?: return null
  return ModelOption(provider, id, text("name") ?: id, (this["reasoning"] as? JsonPrimitive)?.booleanOrNull ?: false)
}
