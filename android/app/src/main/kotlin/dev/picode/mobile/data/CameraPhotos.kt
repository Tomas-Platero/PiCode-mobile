package dev.picode.mobile.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/** Photos taken from a chat. They only pass through: once read into the message the file is deleted. */
object CameraPhotos {
  private fun folder(context: Context) = File(context.cacheDir, "camera")

  /** An empty file for the camera app to write to; a photo that was never read goes away here. */
  fun next(context: Context): Uri {
    val folder = folder(context)
    folder.deleteRecursively()
    folder.mkdirs()
    return FileProvider.getUriForFile(context, "${context.packageName}.files", File(folder, "photo-${System.currentTimeMillis()}.jpg"))
  }

  fun discard(context: Context, uri: Uri) {
    if (uri.authority == "${context.packageName}.files") context.contentResolver.delete(uri, null, null)
  }
}
