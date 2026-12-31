package dev.picode.mobile.data

import android.media.ExifInterface
import android.graphics.Matrix
import java.io.ByteArrayInputStream
import java.io.IOException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import dev.picode.mobile.chat.AttachmentError
import dev.picode.mobile.chat.AttachmentKind
import dev.picode.mobile.chat.AttachmentRules
import dev.picode.mobile.chat.PendingAttachment
import java.io.ByteArrayOutputStream

sealed interface AttachmentReadResult {
  data class Ready(val attachment: PendingAttachment) : AttachmentReadResult
  data class Failed(val error: AttachmentError) : AttachmentReadResult
}

/** Reads a picked image or document into a base64 pending attachment, staying inside the bridge limits. */
object AttachmentReader {
  private const val MAX_IMAGE_SOURCE_BYTES = 32L * 1024 * 1024
  private val IMAGE_MIMES = setOf("image/jpeg", "image/png", "image/webp", "image/gif")

  fun readImage(context: Context, uri: Uri, key: String): AttachmentReadResult {
    val bytes = try {
      readLimited(context, uri, MAX_IMAGE_SOURCE_BYTES)
    } catch (_: Exception) {
      return AttachmentReadResult.Failed(AttachmentError.ImageUnreadable)
    } ?: return AttachmentReadResult.Failed(AttachmentError.ImageTooLarge)
    if (!hasImageBounds(bytes)) return AttachmentReadResult.Failed(AttachmentError.ImageUnreadable)
    val name = displayName(context, uri) ?: "image"
    val declared = context.contentResolver.getType(uri)?.lowercase()?.substringBefore(';')?.trim()
    var mime = declared?.takeIf { it in IMAGE_MIMES } ?: guessImageMime(bytes, name)
    var output = bytes
    if (mime !in IMAGE_MIMES || output.size > AttachmentRules.TARGET_IMAGE_BYTES) {
      output = compressImage(bytes) ?: return AttachmentReadResult.Failed(AttachmentError.ImageTooLarge)
      mime = "image/jpeg"
    }
    if (output.size > AttachmentRules.MAX_IMAGE_BYTES) return AttachmentReadResult.Failed(AttachmentError.ImageTooLarge)
    val data = Base64.encodeToString(output, Base64.NO_WRAP)
    return AttachmentReadResult.Ready(PendingAttachment(key, AttachmentKind.Image, name, mime, data, output.size.toLong()))
  }

  fun readFile(context: Context, uri: Uri, key: String): AttachmentReadResult {
    val bytes = try {
      readLimited(context, uri, AttachmentRules.MAX_FILE_BYTES)
    } catch (_: Exception) {
      return AttachmentReadResult.Failed(AttachmentError.FileUnreadable)
    } ?: return AttachmentReadResult.Failed(AttachmentError.FileTooLarge)
    val name = displayName(context, uri) ?: "file"
    val mime = context.contentResolver.getType(uri)?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream"
    val data = Base64.encodeToString(bytes, Base64.NO_WRAP)
    return AttachmentReadResult.Ready(PendingAttachment(key, AttachmentKind.File, name, mime, data, bytes.size.toLong()))
  }

  private fun displayName(context: Context, uri: Uri): String? = try {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) cursor.getString(0)?.takeIf { it.isNotBlank() } else null
    }
  } catch (_: Exception) {
    null
  }

  /** The bytes, or null when the stream is bigger than [maxBytes]. */
  private fun readLimited(context: Context, uri: Uri, maxBytes: Long): ByteArray? {
    val input = context.contentResolver.openInputStream(uri) ?: throw java.io.IOException("cannot open stream")
    input.use { stream ->
      val out = ByteArrayOutputStream()
      val buffer = ByteArray(64 * 1024)
      var total = 0L
      while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) return null
        out.write(buffer, 0, read)
      }
      return out.toByteArray()
    }
  }

  private fun hasImageBounds(bytes: ByteArray): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    return bounds.outWidth > 0 && bounds.outHeight > 0
  }

  private fun guessImageMime(bytes: ByteArray, name: String): String {
    if (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8) return "image/jpeg"
    if (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0x89 && bytes[1].toInt() == 0x50) return "image/png"
    if (bytes.size >= 12 && String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WEBP") return "image/webp"
    if (bytes.size >= 3 && String(bytes, 0, 3, Charsets.US_ASCII) == "GIF") return "image/gif"
    return when (name.substringAfterLast('.', "").lowercase()) {
      "jpg", "jpeg" -> "image/jpeg"
      "png" -> "image/png"
      "webp" -> "image/webp"
      "gif" -> "image/gif"
      else -> "image/jpeg"
    }
  }

  /** Re-encodes and downscales until the JPEG fits in the target size, or null when it cannot. */
  /** Cameras store the photo as the sensor saw it plus a note on how to turn it; re-encoding loses the note. */
  private fun upright(bitmap: Bitmap, bytes: ByteArray): Bitmap {
    val orientation = try {
      ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    } catch (_: IOException) {
      ExifInterface.ORIENTATION_NORMAL
    }
    val degrees = when (orientation) {
      ExifInterface.ORIENTATION_ROTATE_90 -> 90f
      ExifInterface.ORIENTATION_ROTATE_180 -> 180f
      ExifInterface.ORIENTATION_ROTATE_270 -> 270f
      else -> return bitmap
    }
    val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
    if (turned !== bitmap) bitmap.recycle()
    return turned
  }

  private fun compressImage(bytes: ByteArray): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
    var current: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    current = upright(current, bytes)
    try {
      var quality = 85
      repeat(8) {
        if (current.width > 2048 || current.height > 2048) {
          val factor = 2048f / maxOf(current.width, current.height)
          val next = Bitmap.createScaledBitmap(current, (current.width * factor).toInt().coerceAtLeast(1), (current.height * factor).toInt().coerceAtLeast(1), true)
          if (next !== current) {
            current.recycle()
            current = next
          }
        }
        val out = ByteArrayOutputStream()
        current.compress(Bitmap.CompressFormat.JPEG, quality, out)
        val result = out.toByteArray()
        if (result.size <= AttachmentRules.TARGET_IMAGE_BYTES) return result
        if (quality > 45) {
          quality -= 10
        } else {
          val factor = 0.75f
          val next = Bitmap.createScaledBitmap(current, (current.width * factor).toInt().coerceAtLeast(64), (current.height * factor).toInt().coerceAtLeast(64), true)
          if (next !== current) {
            current.recycle()
            current = next
          }
        }
      }
      return null
    } finally {
      if (!current.isRecycled) current.recycle()
    }
  }
}
