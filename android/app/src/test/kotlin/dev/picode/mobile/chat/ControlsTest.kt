package dev.picode.mobile.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
