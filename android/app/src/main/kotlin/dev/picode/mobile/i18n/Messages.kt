package dev.picode.mobile.i18n

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dev.picode.mobile.R
import dev.picode.mobile.net.LOCAL_NETWORK_OFF

/**
 * Messages that travel through app state as English text, from our own rules or from the PC (whose one-line errors arrive in English),
 * and are put into the phone's language only when they are shown. A text that is not known is shown as it came.
 * Titles of sessions, files and memories belong to the person and never go through here.
 */
object Messages {
  /** English text → its string resource. Every entry is checked against `values/strings.xml` by a test. */
  internal val known: Map<String, Int> = mapOf(
    "That is not a PiCode pairing link." to R.string.err_pair_link,
    "That is not a PiCode pairing code." to R.string.err_pair_code,
    "That QR code is not a PiCode pairing code." to R.string.pair_err_qr,
    "The scanner is not available on this device." to R.string.pair_err_scanner,
    "Not connected." to R.string.err_not_connected,
    "You're not connected to your PC right now." to R.string.err_pc_offline,
    "This session was closed." to R.string.err_session_closed,
    "That session no longer exists on your PC. Start a new one." to R.string.err_session_gone,
    "Something went wrong." to R.string.err_generic,
    "That file is not available." to R.string.err_file_unavailable,
    "That file is too large to open on the phone." to R.string.err_file_too_large,
    "That memory is not available." to R.string.err_memory_unavailable,
    "No app on this phone can open this kind of file." to R.string.art_no_open_app,
    "No app on this phone can take this file." to R.string.art_no_share_app,
    "No project" to R.string.project_none,
    "Compacting context…" to R.string.notice_compacting,
    "Retrying…" to R.string.notice_retrying,
    "Session ended." to R.string.notice_ended,
    "You missed some earlier activity while this phone was away." to R.string.notice_gap,
    "The model returned an error." to R.string.notice_model_error,
    "That model is not available on this provider. Pick another model." to R.string.err_model_not_found,
    "The provider rejected the API key. Check the providers in PiCode on your PC." to R.string.err_provider_auth,
    "PiCode needs your input" to R.string.notice_needs_input,
    "This phone needs to be paired again." to R.string.err_not_authorised,
    "This phone was removed on your PC." to R.string.err_revoked,
    LOCAL_NETWORK_OFF to R.string.err_local_network,
    "Your PC is not reachable. Open PiCode on it and check Remote Mobile is on." to R.string.err_pc_unreachable,
    "Too many phones are connected to this PC." to R.string.err_too_many_phones,
    "You can attach up to 8 images." to R.string.attach_err_images_max,
    "That issue could not be read." to R.string.issue_err_read,
    "Open PiCode on your PC to attach issues." to R.string.issue_no_window,
    "You can attach up to 4 files." to R.string.attach_err_files_max,
    "That image is too large (max 8 MB)." to R.string.attach_err_image_size,
    "That file is too large (max 10 MB)." to R.string.attach_err_file_size,
    "Those attachments are too large together (max 10 MB)." to R.string.attach_err_total,
    "That image could not be read." to R.string.attach_err_image_read,
    "That file could not be read." to R.string.attach_err_file_read,
    "Voice input is not available on this device." to R.string.voice_unavailable,
    "Allow microphone access to use voice input." to R.string.voice_permission_denied,
    "Voice input could not listen. Try again." to R.string.voice_failed,
    "Voice input is turned off on your PC." to R.string.voice_pc_off,
    "Couldn't check for a new version. Try again in a moment." to R.string.update_err_check,
    "You're up to date." to R.string.settings_up_to_date,
    "The update couldn't be downloaded. Try again in a moment." to R.string.update_err_download,
    "The download didn't look right, so it wasn't installed." to R.string.update_err_checksum,
    "The download isn't a valid PiCode Mobile update." to R.string.update_err_invalid,
    "This release doesn't include an app to install." to R.string.update_err_no_app,
    "The installer didn't open. Try again from Settings > About." to R.string.update_err_open,
    "Allow PiCode Mobile to install apps, then come back." to R.string.update_allow_install,
    "Opening the install screen…" to R.string.update_opening,
  )

  private val unexpectedEnd = Regex("""^Session ended unexpectedly \(exit code (.+)\)\.$""")
  private val brokenChannel = Regex("""^Lost the secure connection to your PC \((.*)\)\. Reconnecting[.…]?$""")
  private val closed = Regex("""^Lost the connection \((\d+)\)$""")
  private const val UNREACHABLE = "Could not reach the PC: "

  fun localize(resources: Resources, text: String): String {
    known[text]?.let { return resources.getString(it) }
    unexpectedEnd.matchEntire(text)?.let { m ->
      val code = m.groupValues[1].let { if (it == "unknown") resources.getString(R.string.notice_exit_unknown) else it }
      return resources.getString(R.string.notice_ended_unexpected, code)
    }
    brokenChannel.matchEntire(text)?.let { return resources.getString(R.string.err_channel_broke, it.groupValues[1]) }
    closed.matchEntire(text)?.let { return resources.getString(R.string.err_connection_closed, it.groupValues[1]) }
    // What follows the prefix can itself be one of our messages.
    if (text.startsWith(UNREACHABLE)) return resources.getString(R.string.err_unreachable, localize(resources, text.removePrefix(UNREACHABLE)))
    return text
  }
}

/** [text] in the phone's language (see [Messages]); recomputed when the language changes. */
@Composable
fun localized(text: String): String {
  val context = LocalContext.current
  LocalConfiguration.current
  return Messages.localize(context.resources, text)
}
