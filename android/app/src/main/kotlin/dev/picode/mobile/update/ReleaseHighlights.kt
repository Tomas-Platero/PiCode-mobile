package dev.picode.mobile.update

import androidx.annotation.StringRes
import dev.picode.mobile.R
import dev.picode.mobile.ui.components.PiGlyph

/** One card on the What's New screen. */
data class WhatsNewItem(
  val icon: PiGlyph,
  @param:StringRes val titleRes: Int,
  @param:StringRes val bodyRes: Int,
)

/** The bundled notes for one version line, shown after an update and from Settings. */
data class WhatsNewEntry(
  val version: String,
  @param:StringRes val introRes: Int,
  val items: List<WhatsNewItem>,
)

/**
 * Notes written by hand with each app release, like the editor's What's New. Add an entry for the
 * new version line here when cutting a release; people see it once after updating.
 */
object ReleaseHighlights {
  private val entries = listOf(
    WhatsNewEntry(
      version = "1.3.0",
      introRes = R.string.whats_new_intro,
      items = listOf(
        WhatsNewItem(PiGlyph.Cards, R.string.whats_new_widgets_title, R.string.whats_new_widgets_body),
        WhatsNewItem(PiGlyph.Chat, R.string.whats_new_messages_title, R.string.whats_new_messages_body),
        WhatsNewItem(PiGlyph.Bell, R.string.whats_new_alerts_title, R.string.whats_new_alerts_body),
        WhatsNewItem(PiGlyph.Library, R.string.whats_new_library_title, R.string.whats_new_library_body),
        WhatsNewItem(PiGlyph.Lock, R.string.whats_new_lock_title, R.string.whats_new_lock_body),
      ),
    ),
    WhatsNewEntry(
      version = "1.2.0",
      introRes = R.string.whats_new_intro,
      items = listOf(
        WhatsNewItem(PiGlyph.Plug, R.string.whats_new_connectors_title, R.string.whats_new_connectors_body),
        WhatsNewItem(PiGlyph.Bug, R.string.whats_new_issues_title, R.string.whats_new_issues_body),
      ),
    ),
    WhatsNewEntry(
      version = "1.1.3",
      introRes = R.string.whats_new_intro,
      items = listOf(
        WhatsNewItem(PiGlyph.Chat, R.string.whats_new_discord_title, R.string.whats_new_discord_body),
      ),
    ),
    WhatsNewEntry(
      version = "1.1.2",
      introRes = R.string.whats_new_intro,
      items = listOf(
        WhatsNewItem(PiGlyph.Sparkle, R.string.whats_new_redesign_title, R.string.whats_new_redesign_body),
        WhatsNewItem(PiGlyph.Terminal, R.string.whats_new_chat_title, R.string.whats_new_chat_body),
        WhatsNewItem(PiGlyph.Plug, R.string.whats_new_connection_title, R.string.whats_new_connection_body),
        WhatsNewItem(PiGlyph.Workspace, R.string.whats_new_tablet_title, R.string.whats_new_tablet_body),
      ),
    ),
    WhatsNewEntry(
      version = "1.1.0",
      introRes = R.string.whats_new_intro,
      items = listOf(
        WhatsNewItem(PiGlyph.Workspace, R.string.whats_new_projects_title, R.string.whats_new_projects_body),
        WhatsNewItem(PiGlyph.Sparkle, R.string.whats_new_updates_title, R.string.whats_new_updates_body),
        WhatsNewItem(PiGlyph.Book, R.string.whats_new_page_title, R.string.whats_new_page_body),
        WhatsNewItem(PiGlyph.Sparkle, R.string.whats_new_texts_title, R.string.whats_new_texts_body),
      ),
    ),
  )

  private fun lineOf(version: String): String? = versionParts(version)?.take(2)?.joinToString(".")

  /** Notes for the installed version's line (1.1.x shares the 1.1 notes), or null when there are none. */
  fun forVersion(version: String): WhatsNewEntry? {
    val line = lineOf(version) ?: return null
    return entries.filter { lineOf(it.version) == line }.maxByOrNull { it.version }
  }

  /**
   * After updating, the notes for the new version open straight away. A fresh install already met
   * the app in the guide, so it does not show them on its own; Settings always has them.
   */
  fun shouldOpenOnLaunch(version: String, seenVersion: String?, onboardingDone: Boolean): Boolean =
    onboardingDone && version.isNotBlank() && seenVersion != version && forVersion(version) != null
}
