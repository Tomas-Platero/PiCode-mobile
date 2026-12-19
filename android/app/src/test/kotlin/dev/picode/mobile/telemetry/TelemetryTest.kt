package dev.picode.mobile.telemetry

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryTest {
  @Test
  fun onlyAllowlistedEventsAreSerialised() {
    assertNull(telemetryEventJson("my private prompt", 1))
    assertNull(telemetryEventJson("crash_dump", 1))
    val json = telemetryEventJson(TelemetryEvents.APP_OPENED, 1234)!!
    val obj = Json.parseToJsonElement(json).jsonObject
    assertEquals("app_opened", obj["name"]!!.jsonPrimitive.content)
    assertEquals(1234L, obj["time"]!!.jsonPrimitive.content.toLong())
  }

  @Test
  fun unknownOrUnsafePropertiesNeverRideAlong() {
    val json = telemetryEventJson(
      TelemetryEvents.SETTINGS_CHANGED,
      50,
      mapOf(
        "setting" to "voice",
        "value" to "true",
        "prompt" to "secret prompt text",
        "path" to "C:\\Users\\me",
        "token" to "abc",
      ),
    )!!
    val props = Json.parseToJsonElement(json).jsonObject["properties"]!!.jsonObject
    assertEquals(setOf("setting", "value"), props.keys)
    assertFalse(json.contains("secret"))
    assertFalse(json.contains("token"))
    assertEquals("voice", props["setting"]!!.jsonPrimitive.content)
  }

  @Test
  fun valuesWithSpacesOrLongTextAreDropped() {
    assertTrue(sanitizedTelemetryProperties(mapOf("value" to "a long private phrase here")).isEmpty())
    assertTrue(sanitizedTelemetryProperties(mapOf("value" to "x".repeat(40))).isEmpty())
    assertEquals(mapOf("value" to "system"), sanitizedTelemetryProperties(mapOf("value" to "system")))
  }

  @Test
  fun theBatchCarriesMetadataAndEvents() {
    val events = listOf(
      telemetryEventJson(TelemetryEvents.APP_OPENED, 10)!!,
      telemetryEventJson(TelemetryEvents.PROMPT_SENT, 20)!!,
    )
    val batch = telemetryBatchJson("install-1", "1.0", "es-ES", 37, events)!!
    val obj = Json.parseToJsonElement(batch).jsonObject
    assertEquals("install-1", obj["installationId"]!!.jsonPrimitive.content)
    assertEquals("picode-mobile", obj["app"]!!.jsonPrimitive.content)
    assertEquals("1.0", obj["version"]!!.jsonPrimitive.content)
    assertEquals("android", obj["platform"]!!.jsonPrimitive.content)
    assertEquals("es-ES", obj["locale"]!!.jsonPrimitive.content)
    assertEquals(2, obj["events"]!!.jsonArray.size)
    assertNull(telemetryBatchJson("install-1", "1.0", "es-ES", 37, emptyList()))
  }

  @Test
  fun theQueueKeepsTheNewestEventsWithinItsLimit() {
    val queue = (1..205).map { "e$it" }
    val trimmed = TelemetryQueue.append(queue.take(200), "e201")
    assertEquals(200, trimmed.size)
    assertEquals("e2", trimmed.first())
    assertEquals("e201", trimmed.last())

    val roundTrip = TelemetryQueue.decode(TelemetryQueue.encode(listOf("""{"name":"a"}""", """{"name":"b"}""")))
    assertEquals(listOf("""{"name":"a"}""", """{"name":"b"}"""), roundTrip)
    assertTrue(TelemetryQueue.decode(null).isEmpty())
    assertTrue(TelemetryQueue.decode("not json").isEmpty())
    assertNotNull(TelemetryQueue.encode(emptyList()))
  }
}
