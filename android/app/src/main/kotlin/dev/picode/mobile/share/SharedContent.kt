package dev.picode.mobile.share

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import dev.picode.mobile.chat.PendingAttachment

/** Something another app sent here, waiting for the person to choose a chat. Nothing is sent by itself. */
data class SharedContent(val text: String, val attachments: List<PendingAttachment>)

private const val MAX_TEXT = 50_000

/**
 * Whether a shared file may be read. Any app can send an address here, so paths and this app's own
 * provider are refused: they would let it have our private files attached to a chat.
 */
fun isShareable(scheme: String?, authority: String?, ownPackage: String): Boolean =
  scheme == "content" && authority != null && !authority.substringAfterLast('@').startsWith(ownPackage)

fun draftWith(draft: String, shared: String): String =
  listOf(draft, shared).filter { it.isNotBlank() }.joinToString("\n\n")

/** The text and files of a "Share" intent, or null when it is another kind of intent. */
fun sharedFrom(intent: Intent, context: Context): Pair<String, List<Uri>>? {
  val uris = when (intent.action) {
    Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
    Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
    else -> return null
  }
  val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.take(MAX_TEXT).orEmpty()
  return text to uris.filter { isShareable(it.scheme, it.authority, context.packageName) }
}
