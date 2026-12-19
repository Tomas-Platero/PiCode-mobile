package dev.picode.mobile.ui.chat

import android.content.ClipData
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.artifacts.formatSize
import dev.picode.mobile.chat.AttachedFile
import dev.picode.mobile.chat.AttachmentKind
import dev.picode.mobile.chat.ChatImage
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.ui.theme.PiCodeColors
import java.util.Locale
import kotlinx.coroutines.launch

/** Decodes a base64 image block for a thumbnail, subsampled so a large photo stays light. */
internal fun decodeChatBitmap(base64: String): Bitmap? = try {
  val bytes = Base64.decode(base64, Base64.DEFAULT)
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
  if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
    null
  } else {
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1024) sample *= 2
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
  }
} catch (_: Exception) {
  null
}

@Composable
fun ChatImageThumb(image: ChatImage, modifier: Modifier = Modifier) {
  val bitmap = remember(image.data) { decodeChatBitmap(image.data) }
  val shape = RoundedCornerShape(12.dp)
  if (bitmap != null) {
    Image(
      bitmap = bitmap.asImageBitmap(),
      contentDescription = stringResource(R.string.kind_image),
      contentScale = ContentScale.Crop,
      modifier = modifier.clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape),
    )
  } else {
    Box(
      modifier.clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape),
      contentAlignment = Alignment.Center,
    ) { Text("🖼", style = MaterialTheme.typography.titleLarge) }
  }
}

@Composable
fun ChatImages(images: List<ChatImage>, modifier: Modifier = Modifier, size: Dp = 160.dp) {
  if (images.isEmpty()) return
  Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    images.forEach { ChatImageThumb(it, Modifier.size(size)) }
  }
}

/** Files attached to a user message: tap one to copy its path on the PC. */
@Composable
fun UserFileCards(files: List<AttachedFile>, modifier: Modifier = Modifier) {
  if (files.isEmpty()) return
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    files.forEach { file ->
      var copied by remember(file.name, file.path) { mutableStateOf(false) }
      val shape = RoundedCornerShape(10.dp)
      Row(
        Modifier.clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
          .clickable {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("file path", file.path))) }
            copied = true
          }
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("📄", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.weight(1f)) {
          Text(file.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (copied) Text(stringResource(R.string.action_copied), color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
fun PendingAttachmentsRow(attachments: List<PendingAttachment>, onRemove: (String) -> Unit, modifier: Modifier = Modifier) {
  if (attachments.isEmpty()) return
  Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    attachments.forEach { attachment ->
      when (attachment.kind) {
        AttachmentKind.Image -> Box {
          ChatImageThumb(ChatImage(attachment.data, attachment.mime), Modifier.size(64.dp))
          RemoveButton(onClick = { onRemove(attachment.key) }, modifier = Modifier.align(Alignment.TopEnd))
        }
        AttachmentKind.File -> {
          val shape = RoundedCornerShape(10.dp)
          Row(
            Modifier.clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
              .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text("📄", style = MaterialTheme.typography.titleMedium)
            Column(Modifier.widthIn(max = 150.dp)) {
              Text(attachment.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(formatSize(attachment.size, Locale.getDefault()), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
            }
            RemoveButton(onClick = { onRemove(attachment.key) })
          }
        }
      }
    }
  }
}

@Composable
private fun RemoveButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
  val label = stringResource(R.string.chat_remove_attachment)
  Box(
    modifier.size(24.dp).clip(CircleShape).background(PiCodeColors.Background).border(1.dp, PiCodeColors.Border, CircleShape)
      .semantics { contentDescription = label }
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Text("×", color = PiCodeColors.Foreground, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun ComposerToolbar(
  enabled: Boolean,
  draft: String,
  hasAttachments: Boolean,
  enhancePending: Boolean,
  voiceListening: Boolean,
  onPickImage: () -> Unit,
  onPickFile: () -> Unit,
  onEnhance: () -> Unit,
  onSchedule: () -> Unit,
  onVoice: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier.fillMaxWidth().padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    ToolButton("🖼", stringResource(R.string.chat_attach_image), enabled, onPickImage)
    ToolButton("📎", stringResource(R.string.chat_attach_file), enabled, onPickFile)
    ToolButton(
      emoji = "✨",
      label = stringResource(R.string.chat_enhance),
      enabled = enabled && draft.isNotBlank(),
      onClick = onEnhance,
      loading = enhancePending,
    )
    ToolButton(
      emoji = "🕒",
      label = stringResource(R.string.schedule_title),
      enabled = enabled && (draft.isNotBlank() || hasAttachments),
      onClick = onSchedule,
    )
    ToolButton(
      emoji = if (voiceListening) "⏹" else "🎤",
      label = stringResource(R.string.chat_voice),
      enabled = enabled,
      onClick = onVoice,
      active = voiceListening,
    )
  }
}

@Composable
private fun ToolButton(
  emoji: String,
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  active: Boolean = false,
  loading: Boolean = false,
) {
  val background = if (active) PiCodeColors.Accent.copy(alpha = 0.2f) else Color.Transparent
  Box(
    Modifier.size(38.dp).clip(CircleShape).background(background)
      .semantics { contentDescription = label }
      .clickable(enabled = enabled && !loading, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    if (loading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
    else Text(emoji, color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled, style = MaterialTheme.typography.titleMedium)
  }
}
