package dev.picode.mobile.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlsTest {
  private fun obj(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

  @Test
  fun stateGivesTheCurrentModelAndThinkingLevel() {
    val controls = Controls().withState(
      obj("""{"model":{"id":"claude-haiku-5-5","name":"Claude Haiku 5.5","provider":"nan","reasoning":true},"thinkingLevel":"medium","isStreaming":false}"""),
    )
    assertEquals(ModelOption("nan", "claude-haiku-5-5", "Claude Haiku 5.5", reasoning = true), controls.model)
    assertEquals("medium", controls.thinkingLevel)
  }

  @Test
  fun aStateWithoutAModelKeepsWhatWasKnown() {
    val known = Controls(model = ModelOption("nan", "a", "A", false), thinkingLevel = "low")
    val next = known.withState(obj("""{"isStreaming":false}"""))
    assertEquals(known, next)
  }

  @Test
  fun availableModelsAreListedAndMalformedEntriesSkipped() {
    val controls = Controls().withModels(
      obj(
        """{"models":[
          {"id":"a","name":"Model A","provider":"p1","reasoning":true},
          {"name":"no id","provider":"p1"},
          {"id":"b","provider":"p2","reasoning":false}
        ]}""",
      ),
    )
    assertEquals(
      listOf(ModelOption("p1", "a", "Model A", true), ModelOption("p2", "b", "b", false)),
      controls.models,
    )
  }

  @Test
  fun thinkingLevelsComeInTheOrderPiGivesThem() {
    assertEquals(listOf("off", "low", "high"), Controls().withLevels(obj("""{"levels":["off","low","high"]}""")).levels)
  }

  @Test
  fun settingAModelReplacesTheCurrentOne() {
    val controls = Controls(model = ModelOption("p", "old", "Old", false))
      .withModelSet(obj("""{"id":"new","name":"New","provider":"p","reasoning":true}"""))
    assertEquals("new", controls.model?.id)
  }

  @Test
  fun selectionIsRecognisedByProviderAndId() {
    val controls = Controls(model = ModelOption("p1", "a", "A", false))
    assertEquals(true, controls.isCurrent(ModelOption("p1", "a", "A (other label)", true)))
    assertEquals(false, controls.isCurrent(ModelOption("p2", "a", "A", false)))
    assertNull(Controls().model)
  }

  @Test
  fun slashCommandsAreListedWithoutTheLeadingSlash() {
    val controls = Controls().withCommands(
      obj("""{"commands":[{"name":"nan","description":"Credits","source":"extension"},{"description":"no name"},{"name":"review"}]}"""),
    )
    assertEquals(listOf(SlashCommand("nan", "Credits"), SlashCommand("review", "")), controls.commands)
  }

  private val commands = listOf(SlashCommand("review", "Review"), SlashCommand("nan", "Credits"), SlashCommand("Name-it", ""))

  @Test
  fun typingASlashSuggestsCommandsByPrefixIgnoringCase() {
    assertEquals(listOf("Name-it", "nan", "review"), slashSuggestions("/", commands).map { it.name })
    assertEquals(listOf("Name-it", "nan"), slashSuggestions("/N", commands).map { it.name })
    assertEquals(listOf("review"), slashSuggestions("/rev", commands).map { it.name })
  }

  @Test
  fun suggestionsStopOnceThereIsAnArgumentOrNoSlash() {
    assertEquals(emptyList<SlashCommand>(), slashSuggestions("/review now", commands))
    assertEquals(emptyList<SlashCommand>(), slashSuggestions("review", commands))
    assertEquals(emptyList<SlashCommand>(), slashSuggestions("", commands))
    assertEquals(emptyList<SlashCommand>(), slashSuggestions("/zzz", commands))
  }

  @Test
  fun suggestionsAreCapped() {
    val many = (1..20).map { SlashCommand("c$it", "") }
    assertEquals(6, slashSuggestions("/c", many).size)
  }

  @Test
  fun piWithoutAProviderReportsAnUnknownPlaceholderModel() {
    val state = obj("""{"model":{"id":"unknown","name":"unknown","api":"unknown","provider":"unknown","reasoning":false},"thinkingLevel":"off"}""")
    assertTrue(Controls().withState(state).noProvider)
  }

  @Test
  fun aRealModelOrNoStateYetIsNotReportedAsMissingProvider() {
    assertFalse("nothing is known before get_state answers", Controls().noProvider)
    assertFalse(Controls().withState(obj("""{"model":{"id":"a","provider":"nan"},"thinkingLevel":"low"}""")).noProvider)
  }

  @Test
  fun choosingARealModelClearsTheNoProviderNotice() {
    val state = obj("""{"model":{"id":"unknown","name":"unknown","provider":"unknown"},"thinkingLevel":"off"}""")
    assertFalse(Controls().withState(state).withModelSet(obj("""{"id":"a","provider":"nan"}""")).noProvider)
  }

  @Test
  fun providerFiltersPutTheCurrentProviderFirstThenAlphabetical() {
    val models = listOf(
      ModelOption("zeta", "1", "Z", false),
      ModelOption("beta", "2", "B", false),
      ModelOption("alpha", "3", "A", false),
      ModelOption("beta", "4", "B2", false),
    )
    assertEquals(listOf("beta", "alpha", "zeta"), providerFilters(models, ModelOption("beta", "2", "B", false)))
    assertEquals(listOf("alpha", "beta", "zeta"), providerFilters(models, null))
    assertEquals(listOf("alpha", "beta", "zeta"), providerFilters(models, ModelOption("missing", "x", "X", false)))
  }

  @Test
  fun providerLabelsArePresentable() {
    assertEquals("OpenAI", providerLabel("openai"))
    assertEquals("DeepSeek", providerLabel("deepseek"))
    assertEquals("My Provider", providerLabel("my-provider"))
    assertEquals("Open Router", providerLabel("open_router"))
    assertEquals("NaN", providerLabel("nan"))
    assertEquals("NaN", providerLabel("NaN"))
  }

  @Test
  fun modelsAreFilteredBySearchAndProvider() {
    val models = listOf(
      ModelOption("openai", "gpt-5", "GPT-5", true),
      ModelOption("deepseek", "deepseek-chat", "DeepSeek Chat", false),
      ModelOption("nan", "glm-5", "GLM 5.3", true),
    )
    assertEquals(listOf("gpt-5"), filterModels(models, null, "  gPt ").map { it.id })
    assertEquals(listOf("deepseek-chat"), filterModels(models, null, "deepseek-chat").map { it.id })
    assertEquals(listOf("glm-5"), filterModels(models, null, "NaN").map { it.id })
    assertEquals(listOf("gpt-5"), filterModels(models, "openai", "gpt").map { it.id })
    assertEquals(emptyList<ModelOption>(), filterModels(models, "openai", "deepseek"))
    assertEquals(3, filterModels(models, null, "   ").size)
  }

  @Test
  fun modelsAreFilteredByProvider() {
    val models = listOf(
      ModelOption("alpha", "1", "A", false),
      ModelOption("beta", "2", "B", false),
      ModelOption("alpha", "3", "C", false),
    )
    assertEquals(listOf("1", "3"), modelsForProvider(models, "alpha").map { it.id })
    assertEquals(listOf("2"), modelsForProvider(models, "beta").map { it.id })
    assertEquals(3, modelsForProvider(models, null).size)
  }
}
