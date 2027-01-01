package dev.picode.mobile.artifacts

import dev.picode.mobile.R
import androidx.annotation.StringRes
import dev.picode.mobile.protocol.ArtifactFile
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.ui.components.PiGlyph
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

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
      "png", "jpg", "jpeg", "gif", "webp", "bmp" -> ArtifactView.Image
      "pdf" -> ArtifactView.Pdf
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

private val MARKS = Regex("\\p{M}+")

private fun plain(text: String) = MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

/**
 * What the library shows, newest first. [project] and [kind] null mean all. Every word of [query] must be in the
 * name, the session or the project folder, whatever its case and accents.
 */
fun visibleItems(items: List<ArtifactItem>, project: String?, kind: ArtifactKind?, query: String): List<ArtifactItem> {
  val words = plain(query).split(' ', '\t', '\n').filter { it.isNotEmpty() }
  return items.filter { item ->
    (project == null || item.project == project) && (kind == null || item.kind == kind) &&
      (words.isEmpty() || plain("${item.name} ${item.sessionTitle} ${if (item.project.isBlank()) "" else projectLabel(item.project)}").let { text -> words.all { it in text } })
  }.sortedByDescending { it.createdAt }
}

/** How many files of each type there are, the most common first. */
fun kindCounts(items: List<ArtifactItem>): List<Pair<ArtifactKind, Int>> =
  items.groupingBy { it.kind }.eachCount().toList().sortedWith(compareByDescending<Pair<ArtifactKind, Int>> { it.second }.thenBy { it.first })

/** The headings of the library. */
enum class AgeGroup(@StringRes val label: Int) {
  Today(R.string.lib_today), Yesterday(R.string.lib_yesterday), Week(R.string.lib_week), Month(R.string.lib_month), Older(R.string.lib_older)
}

/** Splits [items] by the calendar day they were made on, keeping their order; empty groups are left out. */
fun groupByAge(items: List<ArtifactItem>, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): List<Pair<AgeGroup, List<ArtifactItem>>> {
  fun day(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
  val today = day(now)
  return items.groupBy {
    val days = if (it.createdAt <= 0) Long.MAX_VALUE else ChronoUnit.DAYS.between(day(it.createdAt), today)
    when {
      days <= 0 -> AgeGroup.Today
      days == 1L -> AgeGroup.Yesterday
      days < 7 -> AgeGroup.Week
      days < 30 -> AgeGroup.Month
      else -> AgeGroup.Older
    }
  }.toList().sortedBy { it.first }
}

/** The icon of a file: one per type, and Markdown and Word apart from plain documents. */
fun fileGlyph(name: String, kind: ArtifactKind): PiGlyph = when (kind) {
  ArtifactKind.Document -> when (name.substringAfterLast('.', "").lowercase()) {
    "md", "markdown" -> PiGlyph.Markdown
    "docx" -> PiGlyph.Word
    else -> PiGlyph.File
  }
  ArtifactKind.Image -> PiGlyph.Image
  ArtifactKind.Page -> PiGlyph.Globe
  ArtifactKind.Pdf -> PiGlyph.Pdf
  ArtifactKind.Sheet -> PiGlyph.Sheet
  ArtifactKind.Slides -> PiGlyph.Slides
  ArtifactKind.Video -> PiGlyph.Video
  ArtifactKind.Audio -> PiGlyph.Audio
  ArtifactKind.Other -> PiGlyph.BlankFile
}

/** The PC's one-line errors, said a little more kindly ("that file is not available" → "That file is not available."). */
fun friendlyError(message: String): String {
  val text = message.trim().ifEmpty { "Something went wrong." }
  val sentence = text.replaceFirstChar { it.uppercase() }
  return if (sentence.last() in ".!?") sentence else "$sentence."
}

/** Where a tapped file goes: the phone's default app, our own viewer, or the system share sheet. */
enum class OpenMode { Default, Here, Share }

/** Whether our own viewer can show a file called [name]; the rest only make sense in another app. */
fun canViewHere(name: String): Boolean = viewFor("", name) != ArtifactView.External

/** What the library screens know. */
data class ArtifactsState(
  /** null until the PC has answered. */
  val items: List<ArtifactItem>? = null,
  val loading: Boolean = false,
  /** Folder filter of the list; null = all projects. */
  val project: String? = null,
  /** Type filter of the list; null = all types. */
  val kind: ArtifactKind? = null,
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

/** Shows one project; a type filter it has no files for would only show an empty list, so it goes. */
fun ArtifactsState.inProject(project: String?) =
  copy(project = project, kind = kind?.takeIf { k -> items.orEmpty().any { it.kind == k && (project == null || it.project == project) } }, error = null)

/** The PC's list arrived: filters pointing at nothing any more are dropped. */
fun ArtifactsState.withItems(items: List<ArtifactItem>) =
  copy(items = items, loading = false).inProject(project?.takeIf { p -> items.any { it.project == p } })

fun ArtifactsState.requesting(id: String, mode: OpenMode) = copy(opening = id, opened = null, error = null, notice = null, mode = mode)

/** Another app has the file now (or the share sheet did): back to the plain list. */
fun ArtifactsState.launched() = copy(opening = null, opened = null, mode = OpenMode.Default)

/** No app on the phone could take the file: warn on the list and drop the pending open. */
fun ArtifactsState.shareFailed() =
  copy(opening = null, opened = null, mode = OpenMode.Default, error = "No app on this phone can take this file.")

/** No installed app could open it: our viewer takes it, and only warns when it cannot show it either. */
fun ArtifactsState.noAppFound() = copy(
  mode = OpenMode.Here,
  notice = "No app on this phone can open this kind of file.".takeIf { opened == null || viewFor(opened.mime, opened.name) == ArtifactView.External },
)

fun ArtifactsState.closed() = copy(opening = null, opened = null, notice = null, error = null, mode = OpenMode.Default)
