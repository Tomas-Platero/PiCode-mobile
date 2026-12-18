package dev.picode.mobile.data

import android.content.Context

/** Remembers that the intro was seen, so it never blocks a returning user. Holds no secrets. */
class OnboardingStore(context: Context) {
  private val prefs = context.getSharedPreferences("onboarding", Context.MODE_PRIVATE)

  var done: Boolean
    get() = prefs.getBoolean("done", false)
    set(value) = prefs.edit().putBoolean("done", value).apply()
}
