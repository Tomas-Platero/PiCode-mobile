package dev.picode.mobile.data

import android.content.Context

/** What the person chose in Settings. Holds no secrets. */
class PreferencesStore(context: Context) {
  private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

  var animations: Boolean
    get() = prefs.getBoolean("animations", true)
    set(value) = prefs.edit().putBoolean("animations", value).apply()
}
