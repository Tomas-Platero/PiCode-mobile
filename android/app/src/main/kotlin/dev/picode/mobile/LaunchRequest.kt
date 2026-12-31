package dev.picode.mobile

import dev.picode.mobile.nav.Section

/** What the person asked for from outside the app: a notification, a shortcut, the widget or the quick settings tile. */
sealed interface LaunchRequest {
  data class OpenSession(val id: String) : LaunchRequest

  data object NewSession : LaunchRequest

  data class Show(val section: Section) : LaunchRequest

  companion object {
    const val ACTION_OPEN = "dev.picode.mobile.OPEN"
    const val ACTION_NEW = "dev.picode.mobile.NEW_SESSION"
    const val ACTION_ARTIFACTS = "dev.picode.mobile.ARTIFACTS"
    const val ACTION_PERFORMANCE = "dev.picode.mobile.PERFORMANCE"
    const val EXTRA_SESSION = "session"

    fun of(action: String?, sessionId: String?): LaunchRequest? = when (action) {
      ACTION_OPEN -> sessionId?.takeIf { it.isNotBlank() }?.let(::OpenSession)
      ACTION_NEW -> NewSession
      ACTION_ARTIFACTS -> Show(Section.Artifacts)
      ACTION_PERFORMANCE -> Show(Section.Performance)
      else -> null
    }
  }
}
