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
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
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
  val shape = RoundedCornerShape(14.dp)
  if (bitmap != null) {
    Image(
      bitmap = bitmap.asImageBitmap(),
      contentDescription = stringResource(R.string.kind_image),
      contentScale = ContentScale.Crop,
      modifier = modifier.clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorderStrong, shape),
    )
  } else {
    Box(
      modifier.clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorderStrong, shape),
      contentAlignment = Alignment.Center,
    ) { PiIcon(PiGlyph.Image, PiCodeColors.Muted, 28.dp) }
  }
}

@Composable
fun ChatImages(images: List<ChatImage>, modifier: Modifier = Modifier, size: Dp = 160.dp) {
  if (images.isEmpty()) return
  Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    images.forEach { ChatImageThumb(it, Modifier.size(size)) }
  }
}

/** Files attached to a user message: translucent chips inside the blue bubble; tap to copy the PC path. */
@Composable
fun UserFileCards(files: List<AttachedFile>, modifier: Modifier = Modifier) {
  if (files.isEmpty()) return
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    files.forEach { file ->
      var copied by remember(file.name, file.path) { mutableStateOf(false) }
      val shape = RoundedCornerShape(12.dp)
      Row(
        Modifier.clip(shape).background(Color.White.copy(alpha = 0.10f))
          .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
          .clickable {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("file path", file.path))) }
            copied = true
          }
          .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PiIcon(PiGlyph.File, Color.White.copy(alpha = 0.9f), 18.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          Text(file.name, style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (copied) Text(stringResource(R.string.action_copied), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
fun PendingAttachmentsRow(attachments: List<PendingAttachment>, onRemove: (String) -> Unit, modifier: Modifier = Modifier) {
  if (attachments.isEmpty()) return
  Row(
    modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    attachments.forEach { attachment ->
      when (attachment.kind) {
        AttachmentKind.Image -> Box {
          ChatImageThumb(ChatImage(attachment.data, attachment.mime), Modifier.size(68.dp))
          RemoveButton(onClick = { onRemove(attachment.key) }, modifier = Modifier.align(Alignment.TopEnd).padding(3.dp))
        }
        AttachmentKind.File -> {
          val shape = RoundedCornerShape(14.dp)
          Row(
            Modifier.clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorder, shape)
              .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
          ) {
            Box(
              Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) { PiIcon(PiGlyph.File, PiCodeColors.Accent, 16.dp) }
            Column(Modifier.widthIn(max = 140.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(attachment.name, style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
    modifier.size(22.dp).clip(CircleShape).background(PiCodeColors.GlassStrong)
      .border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape)
      .semantics { contentDescription = label }
      .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { PiIcon(PiGlyph.Close, PiCodeColors.Foreground, 12.dp) }
}
