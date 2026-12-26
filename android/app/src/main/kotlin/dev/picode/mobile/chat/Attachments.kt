package dev.picode.mobile.chat

import dev.picode.mobile.protocol.PromptFile
import dev.picode.mobile.protocol.PromptImage

enum class AttachmentKind { Image, File }

/** One pending attachment in the composer. [data] is base64; [size] is the decoded byte count. */
data class PendingAttachment(
  val key: String,
  val kind: AttachmentKind,
  val name: String,
  val mime: String,
  val data: String,
  val size: Long,
) {
  override fun toString() = "PendingAttachment(key=$key, kind=$kind, name=$name, mime=$mime, size=$size)"
}

fun PendingAttachment.asPromptImage(): PromptImage? =
  if (kind == AttachmentKind.Image) PromptImage(data, mime) else null

fun PendingAttachment.asPromptFile(): PromptFile? =
  if (kind == AttachmentKind.File) PromptFile(name, mime, data) else null

/** Limits the PC bridge enforces for prompt attachments (decoded sizes). */
object AttachmentRules {
  const val MAX_IMAGES = 8
  const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
  const val TARGET_IMAGE_BYTES = 2L * 1024 * 1024
  const val MAX_FILES = 4
  const val MAX_FILE_BYTES = 10L * 1024 * 1024
  /** One WebSocket text frame must stay under OkHttp's 16 MiB limit, so 10 MiB of raw bytes at most. */
  const val TOTAL_ATTACHMENT_BYTES = 10L * 1024 * 1024

  /** Why [size] bytes of [kind] cannot be added to [existing], or null when it fits. */
  fun reject(existing: List<PendingAttachment>, kind: AttachmentKind, size: Long): AttachmentError? {
    if (size > if (kind == AttachmentKind.Image) MAX_IMAGE_BYTES else MAX_FILE_BYTES) {
      return if (kind == AttachmentKind.Image) AttachmentError.ImageTooLarge else AttachmentError.FileTooLarge
    }
    val sameKind = existing.count { it.kind == kind }
    if (sameKind >= if (kind == AttachmentKind.Image) MAX_IMAGES else MAX_FILES) {
      return if (kind == AttachmentKind.Image) AttachmentError.TooManyImages else AttachmentError.TooManyFiles
    }
    if (existing.sumOf { it.size } + size > TOTAL_ATTACHMENT_BYTES) return AttachmentError.TotalTooLarge
    return null
  }
}

enum class AttachmentError(val message: String) {
  TooManyImages("You can attach up to 8 images."),
  TooManyFiles("You can attach up to 4 files."),
  ImageTooLarge("That image is too large (max 8 MB)."),
  FileTooLarge("That file is too large (max 10 MB)."),
  TotalTooLarge("Those attachments are too large together (max 10 MB)."),
  ImageUnreadable("That image could not be read."),
  FileUnreadable("That file could not be read."),
}

data class ParsedUserText(val text: String, val files: List<AttachedFile>, val issues: List<AttachedIssue> = emptyList())

/** A whole block the PC adds for an issue. It disarms these markers inside the issue, so the first end is the real one. */
private val ISSUE_BLOCK = Regex("""(?:^|\r?\n\r?\n)\[Issue attached: ([^\]\r\n]+)\] ?([^\r\n]*)\r?\n[\s\S]*?\r?\n?\[End of issue \1\](?=\r?\n|$)""")

private val FILE_BLOCK = Regex("""\n\n\[File attached: ([^\]\r\n]+)\]\r?\nPath on this computer: ([^\r\n]*)""")

private val EDITOR_FRAME = Regex("""^You are pi, (?:the coding agent that runs inside the PiCode editor|the machine's own coding agent, answering through the PiCode editor)\.[^\n]*(\r?\n|$)""")

/**
 * A PiCode chat saves the prompt behind the agent's frame, the editor's context and a `---` divider.
 * The phone shows only what the person wrote: drop everything up to that divider, skipping code fences
 * so a `---` inside attached code or markdown is never mistaken for it.
 */
fun stripEditorFrame(raw: String): String {
  if (!EDITOR_FRAME.containsMatchIn(raw)) return raw
  val lines = raw.split('\n')
  var fence = false
  for ((index, line) in lines.withIndex()) {
    val trimmed = line.trim()
    if (trimmed.startsWith("```")) {
      fence = !fence
      continue
    }
    if (!fence && trimmed == "---") {
      val prompt = lines.subList(index + 1, lines.size).joinToString("\n").trim()
      if (prompt.isNotEmpty()) return prompt
      break
    }
  }
  return raw
}

/**
 * The bridge appends `[File attached: NAME]` / `Path on this computer: PATH` blocks to the user's text.
 * Pull them out, and the editor's own frame from a PiCode conversation, so the chat can show clean text plus file cards.
 */
fun parseUserFiles(raw: String): ParsedUserText {
  val framed = stripEditorFrame(raw)
  // Issues first: their text is somebody else's and could carry a fake file block.
  val issues = ISSUE_BLOCK.findAll(framed).map { AttachedIssue(it.groupValues[1].trim(), it.groupValues[2].trim()) }.toList()
  val cleaned = if (issues.isEmpty()) framed else framed.replace(ISSUE_BLOCK, "").trim()
  val files = FILE_BLOCK.findAll(cleaned).map { AttachedFile(it.groupValues[1].trim(), it.groupValues[2].trim()) }.toList()
  if (files.isEmpty()) return ParsedUserText(cleaned, emptyList(), issues)
  return ParsedUserText(cleaned.replace(FILE_BLOCK, "").trim(), files, issues)
}

/** Voice recognition fills the draft: keep what was typed and append what was said. */
fun mergeVoiceDraft(base: String, spoken: String): String {
  val before = base.trimEnd()
  val said = spoken.trim()
  return when {
    said.isEmpty() -> base
    before.isEmpty() -> said
    else -> "$before $said"
  }
}
