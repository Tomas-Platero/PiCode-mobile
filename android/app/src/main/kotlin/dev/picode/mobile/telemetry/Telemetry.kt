package dev.picode.mobile.telemetry

import android.content.Context
import android.os.Build
import dev.picode.mobile.data.PreferencesStore
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Where the phone sends anonymous usage events. The dashboard on picode-web is not deployed yet;
 * until that endpoint answers, events stay in the bounded local queue and nothing is lost.
 */
object TelemetryConfig {
  const val ENDPOINT = "https://www.getpicode.app/api/mobile/telemetry"
}

/** The fixed list of events the app may report. Anything else is dropped. */
object TelemetryEvents {
  const val APP_OPENED = "app_opened"
  const val SESSION_OPENED = "session_opened"
  const val PROMPT_SENT = "prompt_sent"
  const val VOICE_USED = "voice_used"
  const val MODEL_CHANGED = "model_changed"
  const val THEME_CHANGED = "theme_changed"
  const val SESSION_STYLE_CHANGED = "session_style_changed"
  const val SETTINGS_CHANGED = "settings_changed"

  val all: Set<String> = setOf(
    APP_OPENED,
    SESSION_OPENED,
    PROMPT_SENT,
    VOICE_USED,
    MODEL_CHANGED,
    THEME_CHANGED,
    SESSION_STYLE_CHANGED,
    SETTINGS_CHANGED,
  )
}

/** Only these property names are allowed, and only short identifier-like values; no user content can ride along. */
private val ALLOWED_PROPERTY_KEYS = setOf("setting", "value")
private val SAFE_VALUE = Regex("^[a-zA-Z0-9_.-]{1,32}$")

fun sanitizedTelemetryProperties(properties: Map<String, String>): Map<String, String> =
  properties
    .filterKeys { it in ALLOWED_PROPERTY_KEYS }
    .filterValues { it.isNotEmpty() && it.length <= 32 && SAFE_VALUE.matches(it) }

/** One event as a compact JSON object; null when [name] is not in the allowlist. */
fun telemetryEventJson(name: String, time: Long, properties: Map<String, String> = emptyMap()): String? {
  if (name !in TelemetryEvents.all) return null
  val safe = sanitizedTelemetryProperties(properties)
  return buildJsonObject {
    put("name", name)
    put("time", time)
    if (safe.isNotEmpty()) {
      put(
        "properties",
        buildJsonObject { safe.forEach { (key, value) -> put(key, value) } },
      )
    }
  }.toString()
}

/** The batch uploaded to the telemetry dashboard; null when there is nothing to send. */
fun telemetryBatchJson(installId: String, appVersion: String, locale: String, sdk: Int, events: List<String>): String? {
  val parsed = events.mapNotNull { raw ->
    runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
  }
  if (parsed.isEmpty()) return null
  return buildJsonObject {
    put("installationId", installId)
    put("app", "picode-mobile")
    put("version", appVersion)
    put("platform", "android")
    put("sdk", sdk)
    put("locale", locale)
    put("events", JsonArray(parsed))
  }.toString()
}

/** Bounded FIFO queue of event JSON strings, kept as a JSON array of strings in preferences. */
object TelemetryQueue {
  const val LIMIT = 200

  fun append(queue: List<String>, event: String, limit: Int = LIMIT): List<String> = (queue + event).takeLast(limit)

  fun encode(queue: List<String>): String = JsonArray(queue.map(::JsonPrimitive)).toString()

  fun decode(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
      (Json.parseToJsonElement(raw) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
    }.getOrNull() ?: emptyList()
  }
}

private class TelemetryStore(context: Context) {
  private val prefs = context.getSharedPreferences("telemetry", Context.MODE_PRIVATE)

  fun installId(): String {
    prefs.getString(KEY_INSTALL_ID, null)?.let { return it }
    val id = UUID.randomUUID().toString()
    prefs.edit().putString(KEY_INSTALL_ID, id).apply()
    return id
  }

  fun pending(): List<String> = TelemetryQueue.decode(prefs.getString(KEY_QUEUE, null))

  fun enqueue(event: String) {
    prefs.edit().putString(KEY_QUEUE, TelemetryQueue.encode(TelemetryQueue.append(pending(), event))).apply()
  }

  fun replace(events: List<String>) {
    prefs.edit().putString(KEY_QUEUE, TelemetryQueue.encode(events)).apply()
  }

  fun clear() {
    prefs.edit().remove(KEY_QUEUE).apply()
  }

  private companion object {
    const val KEY_INSTALL_ID = "install_id"
    const val KEY_QUEUE = "queue"
  }
}

/**
 * Opt-in anonymous usage telemetry. It never carries conversations, prompts, file paths, model names
 * or any account detail; turning it off clears whatever was still waiting to be sent.
 */
class Telemetry(private val context: Context, private val preferences: PreferencesStore) {
  private val store = TelemetryStore(context)
  private val http = OkHttpClient()
  private val flushing = AtomicBoolean(false)
  private val lock = Any()
  @Volatile private var lastAttempt = 0L

  fun track(name: String, properties: Map<String, String> = emptyMap()) {
    if (!preferences.telemetry) return
    val event = telemetryEventJson(name, System.currentTimeMillis(), properties) ?: return
    synchronized(lock) { store.enqueue(event) }
  }

  fun clear() = synchronized(lock) { store.clear() }

  /** Uploads the queued events in one batch; failures keep the queue for later and are never shown to the person. */
  fun flush(scope: CoroutineScope, force: Boolean = false) {
    if (!preferences.telemetry) return
    val now = System.currentTimeMillis()
    if (!force && now - lastAttempt < FLUSH_INTERVAL_MS) return
    if (!flushing.compareAndSet(false, true)) return
    lastAttempt = now
    scope.launch(Dispatchers.IO) {
      try {
        val events = synchronized(lock) { store.pending() }
        if (events.isEmpty()) return@launch
        val batch = telemetryBatchJson(store.installId(), versionName(), Locale.getDefault().toLanguageTag(), Build.VERSION.SDK_INT, events) ?: return@launch
        val request = Request.Builder()
          .url(TelemetryConfig.ENDPOINT)
          .post(batch.toRequestBody(JSON))
          .build()
        http.newCall(request).execute().use { response ->
          if (response.isSuccessful) {
            synchronized(lock) {
              val left = store.pending().drop(events.size)
              store.replace(left)
            }
          }
        }
      } catch (_: Exception) {
        // Offline, or the dashboard is not deployed yet: keep the queue and try again later.
      } finally {
        flushing.set(false)
      }
    }
  }

  private fun versionName(): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }.getOrDefault("")

  private companion object {
    const val FLUSH_INTERVAL_MS = 60_000L
    val JSON = "application/json; charset=utf-8".toMediaType()
  }
}
