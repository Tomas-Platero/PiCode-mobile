package dev.picode.mobile.chat

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/** A model pi can run. [provider] + [id] identify it; [name] is only a label. */
data class ModelOption(val provider: String, val id: String, val name: String, val reasoning: Boolean)

/** A slash command pi offers (extensions, skills, prompt templates). [name] has no leading slash. */
data class SlashCommand(val name: String, val description: String)

/** What the phone knows about the open session's model and reasoning effort, as reported by pi. */
data class Controls(
  val model: ModelOption? = null,
  val thinkingLevel: String? = null,
  val models: List<ModelOption> = emptyList(),
  val levels: List<String> = emptyList(),
  val commands: List<SlashCommand> = emptyList(),
) {
  /** pi has no provider logged in: it reports a placeholder model whose provider is "unknown". */
  val noProvider: Boolean get() = model?.provider == "unknown"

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

  fun withCommands(data: JsonObject): Controls =
    copy(
      commands = (data["commands"] as? JsonArray)?.mapNotNull {
        val obj = it as? JsonObject ?: return@mapNotNull null
        SlashCommand(obj.text("name") ?: return@mapNotNull null, obj.text("description") ?: "")
      } ?: commands,
    )

  /** `set_model` answers with the model that is now active. */
  fun withModelSet(data: JsonObject): Controls = copy(model = data.toModel() ?: model)
}

/** Commands to offer while the draft is still just "/prefix"; once there is a space it is an argument. */
fun slashSuggestions(draft: String, commands: List<SlashCommand>, limit: Int = 6): List<SlashCommand> {
  if (!draft.startsWith("/") || draft.any { it.isWhitespace() }) return emptyList()
  val prefix = draft.drop(1)
  return commands.filter { it.name.startsWith(prefix, ignoreCase = true) }.sortedBy { it.name.lowercase() }.take(limit)
}

private val PROVIDER_NAMES = mapOf(
  "openai" to "OpenAI",
  "anthropic" to "Anthropic",
  "google" to "Google",
  "deepseek" to "DeepSeek",
  "openrouter" to "OpenRouter",
  "opencode" to "OpenCode",
  "xai" to "xAI",
  "groq" to "Groq",
  "mistral" to "Mistral",
  "ollama" to "Ollama",
  "nan" to "NaN",
  "unknown" to "Unknown",
)

/** A provider id made presentable: known brands keep their capitalization, other ids get title case. */
fun providerLabel(provider: String): String {
  val clean = provider.trim()
  PROVIDER_NAMES[clean.lowercase()]?.let { return it }
  return clean.split('-', '_', ' ', '.')
    .filter { it.isNotEmpty() }
    .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    .ifEmpty { clean }
}

/** Models filtered by provider; null means every provider. */
fun modelsForProvider(models: List<ModelOption>, provider: String?): List<ModelOption> =
  if (provider == null) models else models.filter { it.provider == provider }

/** Models filtered by provider and a free-text search over name, id and provider; a blank query keeps all. */
fun filterModels(models: List<ModelOption>, provider: String?, query: String): List<ModelOption> {
  val pool = modelsForProvider(models, provider)
  val needle = query.trim().lowercase()
  if (needle.isEmpty()) return pool
  return pool.filter { option ->
    option.name.lowercase().contains(needle) ||
      option.id.lowercase().contains(needle) ||
      option.provider.lowercase().contains(needle) ||
      providerLabel(option.provider).lowercase().contains(needle)
  }
}

/** Filter chips for the model sheet: the current model's provider first, then the rest alphabetically. */
fun providerFilters(models: List<ModelOption>, current: ModelOption?): List<String> {
  val providers = models.map { it.provider }.distinct()
  val currentProvider = current?.provider?.takeIf { it in providers }
  return listOfNotNull(currentProvider) + providers.filter { it != currentProvider }.sortedBy { it.lowercase() }
}

private fun JsonObject.text(key: String) = (this[key] as? JsonPrimitive)?.contentOrNull

private fun JsonObject.toModel(): ModelOption? {
  val id = text("id") ?: return null
  val provider = text("provider") ?: return null
  return ModelOption(provider, id, text("name") ?: id, (this["reasoning"] as? JsonPrimitive)?.booleanOrNull ?: false)
}
