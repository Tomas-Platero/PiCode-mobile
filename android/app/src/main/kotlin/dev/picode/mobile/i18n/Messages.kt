package dev.picode.mobile.i18n

import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import dev.picode.mobile.R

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
    "PiCode needs your input" to R.string.notice_needs_input,
  )

  private val unexpectedEnd = Regex("""^Session ended unexpectedly \(exit code (.+)\)\.$""")
  private const val UNREACHABLE = "Could not reach the PC: "

  fun localize(resources: Resources, text: String): String {
    known[text]?.let { return resources.getString(it) }
    unexpectedEnd.matchEntire(text)?.let { m ->
      val code = m.groupValues[1].let { if (it == "unknown") resources.getString(R.string.notice_exit_unknown) else it }
      return resources.getString(R.string.notice_ended_unexpected, code)
    }
    if (text.startsWith(UNREACHABLE)) return resources.getString(R.string.err_unreachable, text.removePrefix(UNREACHABLE))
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
