package dev.picode.mobile.data

import android.content.Context

/** The look chosen in Settings; [System] follows the phone's dark mode. */
enum class ThemeMode(val stored: String) {
  Dark("dark"),
  Light("light"),
  System("system"),
  ;

  fun resolveDark(systemDark: Boolean): Boolean =
    when (this) {
      Dark -> true
      Light -> false
      System -> systemDark
    }

  companion object {
    fun parse(value: String?): ThemeMode = entries.firstOrNull { it.stored == value } ?: Dark
  }
}

/** How the sessions list is laid out. */
enum class SessionStyle(val stored: String) {
  Cards("cards"),
  List("list"),
  ;

  companion object {
    fun parse(value: String?): SessionStyle = entries.firstOrNull { it.stored == value } ?: Cards
  }
}

/** What the person chose in Settings. Holds no secrets. */
class PreferencesStore(context: Context) {
  private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  var animations: Boolean
    get() = prefs.getBoolean("animations", true)
    set(value) = prefs.edit().putBoolean("animations", value).apply()

  var themeMode: ThemeMode
    get() = ThemeMode.parse(prefs.getString("theme", null))
    set(value) = prefs.edit().putString("theme", value.stored).apply()

  /** Colours and transparency of the home screen widgets. */
  var widgetLook: WidgetLook
    get() = WidgetLook.of(prefs.getString("widget_mode", null), prefs.getString("widget_tone", null), prefs.getInt("widget_transparency", 0))
    set(value) = prefs.edit()
      .putString("widget_mode", value.mode.stored)
      .putString("widget_tone", value.tone.stored)
      .putInt("widget_transparency", value.transparency)
      .apply()

  /** The system has already asked to reach the local network for the paired PC, so it is not brought up again by itself. */
  var localNetworkAsked: Boolean
    get() = prefs.getBoolean("local_network_asked", false)
    set(value) = prefs.edit().putBoolean("local_network_asked", value).apply()

  var voiceInput: Boolean
    get() = prefs.getBoolean("voice_input", true)
    set(value) = prefs.edit().putBoolean("voice_input", value).apply()

  var sessionStyle: SessionStyle
    get() = SessionStyle.parse(prefs.getString("session_style", null))
    set(value) = prefs.edit().putString("session_style", value.stored).apply()

  var notifications: Boolean
    get() = prefs.getBoolean("notifications", true)
    set(value) = prefs.edit().putBoolean("notifications", value).apply()

  /** Ask for the fingerprint or the phone's PIN before showing anything. */
  var appLock: Boolean
    get() = prefs.getBoolean("app_lock", false)
    set(value) = prefs.edit().putBoolean("app_lock", value).apply()

  /** Ids of pinned chats; they name conversations of the paired PC and nothing else. */
  var pins: Set<String>
    get() = prefs.getStringSet("pins", null)?.toSet().orEmpty()
    set(value) = prefs.edit().putStringSet("pins", value).apply()

  /** The last chat opened, for the home screen widget. */
  var lastSession: String?
    get() = prefs.getString("last_session", null)
    set(value) = prefs.edit().putString("last_session", value).apply()

  /** Opt-in: nothing is collected or sent until the person turns it on. */
  var telemetry: Boolean
    get() = prefs.getBoolean("telemetry", false)
    set(value) = prefs.edit().putBoolean("telemetry", value).apply()

  /** When the app last asked GitHub for a release (epoch ms); 0 means never. */
  var lastUpdateCheck: Long
    get() = prefs.getLong("last_update_check", 0L)
    set(value) = prefs.edit().putLong("last_update_check", value).apply()

  /** Version the person chose to skip in the update prompt, so it does not ask again on every launch. */
  var dismissedUpdateVersion: String?
    get() = prefs.getString("dismissed_update_version", null)
    set(value) = prefs.edit().putString("dismissed_update_version", value).apply()

  /** Version whose What's New screen was already shown (or skipped). */
  var seenWhatsNewVersion: String?
    get() = prefs.getString("seen_whats_new_version", null)
    set(value) = prefs.edit().putString("seen_whats_new_version", value).apply()
}
