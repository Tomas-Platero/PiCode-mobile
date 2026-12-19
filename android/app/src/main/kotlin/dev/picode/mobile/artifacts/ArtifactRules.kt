package dev.picode.mobile.artifacts

import dev.picode.mobile.R
import androidx.annotation.StringRes
import dev.picode.mobile.protocol.ArtifactFile
import dev.picode.mobile.protocol.ArtifactItem

/** What PiCode on the PC calls the type of a file it made in a session. */
enum class ArtifactKind(@StringRes val label: Int) {
  Image(R.string.kind_image), Page(R.string.kind_page), Document(R.string.kind_document), Pdf(R.string.kind_pdf), Sheet(R.string.kind_sheet),
  Slides(R.string.kind_slides), Video(R.string.kind_video), Audio(R.string.kind_audio), Other(R.string.kind_other);

  companion object {
    fun fromWire(value: String?): ArtifactKind = when (value) {
      "image" -> Image
      "page" -> Page
      "document" -> Document
      "pdf" -> Pdf
      "sheet" -> Sheet
      "slides" -> Slides
      "video" -> Video
      "audio" -> Audio
      else -> Other
    }
  }
}

/** How the app shows an opened file. Everything it cannot show safely goes to another app. */
enum class ArtifactView { Image, Markdown, Text, Pdf, External }

private val BITMAP_MIMES = setOf("image/png", "image/jpeg", "image/gif", "image/webp", "image/bmp")
private val TEXT_MIMES = setOf("application/json", "application/xml", "application/x-yaml", "application/yaml")

/**
 * Chooses by MIME first (the PC sets it), by file name only when the MIME says nothing useful. HTML is never
 * drawn inside the app: a page can run scripts, so it goes to the system like any other file we do not own.
 */
fun viewFor(mime: String, name: String): ArtifactView {
  val type = mime.substringBefore(';').trim().lowercase()
  val ext = name.substringAfterLast('.', "").lowercase()
  return when {
    type in BITMAP_MIMES -> ArtifactView.Image
    type == "application/pdf" -> ArtifactView.Pdf
    type == "text/markdown" || type == "text/x-markdown" -> ArtifactView.Markdown
    type == "text/html" || type == "application/xhtml+xml" -> ArtifactView.External
    type.startsWith("text/") || type in TEXT_MIMES -> ArtifactView.Text
    type.startsWith("image/") || type.startsWith("video/") || type.startsWith("audio/") -> ArtifactView.External
    type == "application/octet-stream" || type.isEmpty() -> when (ext) {
      "md", "markdown" -> ArtifactView.Markdown
      "txt", "csv", "tsv", "json", "log", "yaml", "yml", "xml" -> ArtifactView.Text
      else -> ArtifactView.External
    }
    else -> ArtifactView.External
  }
}

private const val MAX_NAME = 100

/** A file name that is safe to create in our own cache folder: no folders, no control characters, bounded. */
fun safeFileName(name: String): String {
  val last = name.substringAfterLast('/').substringAfterLast('\\')
  val cleaned = last.map { if (it.code < 32 || it == ':' || it == '*' || it == '?' || it == '"' || it == '<' || it == '>' || it == '|') '_' else it }.joinToString("").trim()
  if (cleaned.isEmpty() || cleaned.all { it == '.' }) return "file"
  if (cleaned.length <= MAX_NAME) return cleaned
  val ext = cleaned.substringAfterLast('.', "").takeIf { it.isNotEmpty() && it.length <= 10 }?.let { ".$it" } ?: ""
  return cleaned.take(MAX_NAME - ext.length) + ext
}

/** The folder name only: the person never sees a path on the phone. */
fun projectLabel(project: String): String =
  project.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { "No project" }

fun formatSize(bytes: Long, locale: java.util.Locale = java.util.Locale.US): String = when {
  bytes < 1024 -> "$bytes B"
  bytes < 1024L * 1024 -> String.format(locale, "%.1f KB", bytes / 1024.0)
  else -> String.format(locale, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/** The distinct projects of [items], the one with the newest file first. */
fun projectsOf(items: List<ArtifactItem>): List<String> =
  items.sortedByDescending { it.createdAt }.map { it.project }.distinct()

/** Newest first; [project] null means all. */
fun filterByProject(items: List<ArtifactItem>, project: String?): List<ArtifactItem> =
  items.filter { project == null || it.project == project }.sortedByDescending { it.createdAt }

/** The PC's one-line errors, said a little more kindly ("that file is not available" → "That file is not available."). */
fun friendlyError(message: String): String {
  val text = message.trim().ifEmpty { "Something went wrong." }
  val sentence = text.replaceFirstChar { it.uppercase() }
  return if (sentence.last() in ".!?") sentence else "$sentence."
}

/** Where a tapped file goes: the phone's default app, our own viewer, or the system share sheet. */
enum class OpenMode { Default, Here, Share }

/** Kinds worth offering "View here" for; the rest only make sense in another app. */
val ArtifactKind.viewableHere: Boolean
  get() = this == ArtifactKind.Image || this == ArtifactKind.Pdf || this == ArtifactKind.Document || this == ArtifactKind.Sheet

/** What the artifacts screens know. */
data class ArtifactsState(
  /** null until the PC has answered. */
  val items: List<ArtifactItem>? = null,
  val loading: Boolean = false,
  /** Folder filter of the list; null = all projects. */
  val project: String? = null,
  /** Id of the file being fetched. */
  val opening: String? = null,
  val opened: ArtifactFile? = null,
  val mode: OpenMode = OpenMode.Default,
  /** A gentle explanation shown inside the viewer, e.g. when no app could open the file. */
  val notice: String? = null,
  val error: String? = null,
) {
  /** Our own viewer is only on screen when the person asked for it or no other app could take the file. */
  val showViewer: Boolean get() = mode == OpenMode.Here && (opening != null || opened != null)
}

fun ArtifactsState.requesting(id: String, mode: OpenMode) = copy(opening = id, opened = null, error = null, notice = null, mode = mode)

/** Another app has the file now (or the share sheet did): back to the plain list. */
fun ArtifactsState.launched() = copy(opening = null, opened = null, mode = OpenMode.Default)

/** No app on the phone could take the file: warn on the list and drop the pending open. */
fun ArtifactsState.shareFailed() =
  copy(opening = null, opened = null, mode = OpenMode.Default, error = "No app on this phone can take this file.")

/** No installed app could open it: fall back to our viewer, which can still share it or show what it knows. */
fun ArtifactsState.noAppFound() = copy(mode = OpenMode.Here, notice = "No app on this phone can open this kind of file.")

fun ArtifactsState.closed() = copy(opening = null, opened = null, notice = null, error = null, mode = OpenMode.Default)
