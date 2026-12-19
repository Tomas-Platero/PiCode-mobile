package dev.picode.mobile.chat

import dev.picode.mobile.protocol.PromptFile
import dev.picode.mobile.protocol.PromptImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AttachmentsTest {
  private fun item(id: String, kind: AttachmentKind, size: Long) =
    PendingAttachment(id, kind, "f$id", if (kind == AttachmentKind.Image) "image/png" else "text/plain", "AAAA", size)

  @Test
  fun limitsCountImagesFilesAndTotalSize() {
    val images = (1..8).map { item("$it", AttachmentKind.Image, 100) }
    assertEquals(AttachmentError.TooManyImages, AttachmentRules.reject(images, AttachmentKind.Image, 100))

    val files = (1..4).map { item("f$it", AttachmentKind.File, 100) }
    assertEquals(AttachmentError.TooManyFiles, AttachmentRules.reject(files, AttachmentKind.File, 100))

    assertEquals(AttachmentError.ImageTooLarge, AttachmentRules.reject(emptyList(), AttachmentKind.Image, 8L * 1024 * 1024 + 1))
    assertNull(AttachmentRules.reject(emptyList(), AttachmentKind.Image, 8L * 1024 * 1024))
    assertEquals(AttachmentError.FileTooLarge, AttachmentRules.reject(emptyList(), AttachmentKind.File, 12L * 1024 * 1024 + 1))
    assertNull(AttachmentRules.reject(emptyList(), AttachmentKind.File, 12L * 1024 * 1024))

    val nearLimit = listOf(item("a", AttachmentKind.File, 12L * 1024 * 1024), item("b", AttachmentKind.File, 8L * 1024 * 1024 - 10))
    assertEquals(AttachmentError.TotalTooLarge, AttachmentRules.reject(nearLimit, AttachmentKind.Image, 11))
    assertNull(AttachmentRules.reject(nearLimit, AttachmentKind.Image, 10))
  }

  @Test
  fun pendingAttachmentsBecomeTheBridgePayloads() {
    val image = item("i", AttachmentKind.Image, 10)
    val file = item("f", AttachmentKind.File, 10)
    assertEquals(PromptImage("AAAA", "image/png"), image.asPromptImage())
    assertNull(image.asPromptFile())
    assertEquals(PromptFile("ff", "text/plain", "AAAA"), file.asPromptFile())
    assertNull(file.asPromptImage())
  }

  @Test
  fun attachedFileLinesArePulledOutOfTheVisibleText() {
    val parsed = parseUserFiles(
      "Please review\n\n[File attached: notes.pdf]\nPath on this computer: C:\\work\\notes.pdf\n\n[File attached: data.csv]\nPath on this computer: C:\\work\\data.csv",
    )
    assertEquals("Please review", parsed.text)
    assertEquals(
      listOf(AttachedFile("notes.pdf", "C:\\work\\notes.pdf"), AttachedFile("data.csv", "C:\\work\\data.csv")),
      parsed.files,
    )
  }

  @Test
  fun aMessageWithOnlyAttachedFilesHasNoVisibleText() {
    val parsed = parseUserFiles("\n\n[File attached: a.txt]\nPath on this computer: /tmp/a.txt")
    assertEquals("", parsed.text)
    assertEquals(listOf(AttachedFile("a.txt", "/tmp/a.txt")), parsed.files)
  }

  @Test
  fun plainTextWithoutFilesIsUntouched() {
    val parsed = parseUserFiles("hello\n\nworld")
    assertEquals("hello\n\nworld", parsed.text)
    assertTrue(parsed.files.isEmpty())
  }

  @Test
  fun voiceTextAppendsToWhatWasAlreadyTyped() {
    assertEquals("", mergeVoiceDraft("", " "))
    assertEquals("hello", mergeVoiceDraft("", "hello"))
    assertEquals("hello", mergeVoiceDraft("hello", ""))
    assertEquals("fix the bug", mergeVoiceDraft("fix ", "the bug "))
  }
}
