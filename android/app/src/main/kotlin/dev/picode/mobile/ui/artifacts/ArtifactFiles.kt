package dev.picode.mobile.ui.artifacts

import dev.picode.mobile.R
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dev.picode.mobile.artifacts.safeFileName
import dev.picode.mobile.protocol.ArtifactFile
import java.io.File

/**
 * An opened artifact lives only in memory until the person asks another app to have it. Then it is written
 * under our cache (never the shared storage) and handed over through [FileProvider], which grants that one
 * file to that one app for that one action.
 */
object ArtifactFiles {
  private fun root(context: Context) = File(context.cacheDir, "artifacts")

  /** The file on disk, written afresh; the folder is the id (24 hex digits from the PC) so names never clash. */
  fun write(context: Context, file: ArtifactFile): File {
    val dir = File(root(context), safeFileName(file.id)).also { it.deleteRecursively(); it.mkdirs() }
    return File(dir, safeFileName(file.name)).also { it.writeBytes(file.data) }
  }

  /** Forget everything we wrote; called when the person leaves the artifacts. */
  fun clear(context: Context) {
    root(context).deleteRecursively()
  }

  /** Bytes of files kept in the open-artifacts cache, for the summary shown in Privacy. */
  fun cacheBytes(context: Context): Long =
    root(context).walkTopDown().filter { it.isFile }.sumOf { it.length() }

  /** Number of cached files, for the same summary. */
  fun cacheFiles(context: Context): Int =
    root(context).walkTopDown().count { it.isFile }

  /**
   * What tapping a file does: the app the person already chose for this type opens it (no chooser, a temporary
   * read grant for that one file). False when no installed app can open it.
   */
  fun openDefault(context: Context, file: ArtifactFile): Boolean {
    val uri = uriFor(context, file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
      context.startActivity(view)
      true
    } catch (_: ActivityNotFoundException) {
      false
    }
  }

  /** "Open with…": the system lists the apps that can show this type. False when there is none. */
  fun openWith(context: Context, file: ArtifactFile): Boolean {
    val uri = uriFor(context, file)
    val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, file.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return launch(context, view, context.getString(R.string.action_open_with))
  }

  fun share(context: Context, file: ArtifactFile): Boolean {
    val uri = uriFor(context, file)
    val send = Intent(Intent.ACTION_SEND).setType(file.mime).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return launch(context, send, context.getString(R.string.action_share))
  }

  private fun uriFor(context: Context, file: ArtifactFile) =
    FileProvider.getUriForFile(context, "${context.packageName}.files", write(context, file))

  private fun launch(context: Context, intent: Intent, title: String): Boolean {
    val chooser = Intent.createChooser(intent, title).apply {
      // The chooser itself needs the grant too, or the app the person picks cannot read the file.
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      intent.data?.let { clipData = ClipData.newRawUri("", it) }
      (intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM))?.let { clipData = ClipData.newRawUri("", it) }
    }
    return try {
      context.startActivity(chooser)
      true
    } catch (_: ActivityNotFoundException) {
      false
    }
  }
}
