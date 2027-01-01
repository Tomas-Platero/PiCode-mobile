package dev.picode.mobile.ui.artifacts

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.artifacts.ArtifactView
import dev.picode.mobile.artifacts.formatSize
import dev.picode.mobile.artifacts.viewFor
import dev.picode.mobile.protocol.ArtifactFile
import dev.picode.mobile.ui.chat.MarkdownText
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Longest text shown in full; a 4 MiB log in one text view would freeze the phone. */
private const val TEXT_CAP = 200_000

/** Shows one opened file in the way that is safe for its type; anything else is handed to another app. */
@Composable
fun ArtifactViewer(name: String, file: ArtifactFile?, notice: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  var note by remember(file) { mutableStateOf<Int?>(null) }
  Column(modifier.fillMaxSize().safeDrawingPadding()) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onBack) { Text(stringResource(R.string.action_back), color = PiCodeColors.Accent) }
      Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (file != null) Text(formatSize(file.size, java.util.Locale.getDefault()), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
      }
    }

    if (file == null) {
      Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.status_opening), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyLarge)
      }
      return@Column
    }

    val view = remember(file) { viewFor(file.mime, file.name) }
    Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) { // a zoomed image must not paint over the header
      when (view) {
        ArtifactView.Image -> ImageViewer(file, name)
        ArtifactView.Pdf -> PdfViewer(file)
        ArtifactView.Markdown -> TextViewer(file, markdown = true)
        ArtifactView.Text -> TextViewer(file, markdown = false)
        ArtifactView.External -> Unsupported(stringResource(R.string.art_unsupported))
      }
    }

    val shownNote = note?.let { stringResource(it) } ?: notice?.let { localized(it) }
    if (shownNote != null) Text(shownNote, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 20.dp))
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      OutlinedButton(onClick = { note = if (ArtifactFiles.share(context, file)) null else R.string.art_no_share_app }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_share)) }
      Button(onClick = { note = if (ArtifactFiles.openWith(context, file)) null else R.string.art_no_open_app }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_open_with)) }
    }
  }
}

@Composable
private fun Unsupported(text: String) {
  Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(32.dp))
  }
}

// ---- image: pinch to zoom, drag to move, double tap to toggle ----

@Composable
private fun ImageViewer(file: ArtifactFile, name: String) {
  // null until decoding ends: a large photo takes a moment, and that is not a failure.
  val decoded by produceState<Result<ImageBitmap?>?>(null, file) { value = withContext(Dispatchers.Default) { runCatching { decodeBitmap(file.data)?.asImageBitmap() } } }
  val image = decoded?.getOrNull()
  if (image == null) {
    Unsupported(stringResource(if (decoded == null) R.string.status_opening else R.string.art_image_failed))
    return
  }
  var scale by remember { mutableFloatStateOf(1f) }
  var offset by remember { mutableStateOf(Offset.Zero) }
  Image(
    bitmap = image,
    contentDescription = name,
    contentScale = ContentScale.Fit,
    modifier = Modifier.fillMaxSize()
      .pointerInput(Unit) {
        detectTransformGestures { _, pan, zoom, _ ->
          scale = (scale * zoom).coerceIn(1f, 6f)
          offset = if (scale == 1f) Offset.Zero else offset + pan
        }
      }
      .pointerInput(Unit) {
        detectTapGestures(onDoubleTap = {
          if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
        })
      }
      .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
  )
}

/** Decodes at a size the screen can use: a 4 MiB photo can be tens of megapixels. Null when it is not an image. */
internal fun decodeBitmap(data: ByteArray, maxSide: Int = 2048): Bitmap? {
  val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
  BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
  if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
  var sample = 1
  while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
  return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
}

// ---- text, markdown, csv ----

@Composable
private fun TextViewer(file: ArtifactFile, markdown: Boolean) {
  val (text, cut) = remember(file) {
    val all = String(file.data, Charsets.UTF_8)
    if (all.length > TEXT_CAP) all.take(TEXT_CAP) to true else all to false
  }
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
    SelectionContainer {
      if (markdown) MarkdownText(text)
      else Text(text, style = CodeTextStyle, modifier = Modifier.horizontalScroll(rememberScrollState()))
    }
    if (cut) Text(stringResource(R.string.art_cut), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp))
  }
}

// ---- pdf ----

/** One page is rendered at a time: PdfRenderer allows nothing else. */
private class PdfDocument(private val renderer: PdfRenderer, private val fd: ParcelFileDescriptor) {
  private val mutex = Mutex()
  @Volatile private var closed = false
  val pageCount: Int = renderer.pageCount

  suspend fun render(index: Int, width: Int): Bitmap? = mutex.withLock {
    if (closed) return@withLock null
    withContext(Dispatchers.Default) {
      try {
        renderer.openPage(index).use { page ->
          val height = (width.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
          Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(android.graphics.Color.WHITE) // a PDF page is transparent until painted
            page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
          }
        }
      } catch (_: Exception) {
        null
      }
    }
  }

  fun close() {
    closed = true
    CoroutineScope(Dispatchers.Default).launch { mutex.withLock { runCatching { renderer.close(); fd.close() } } }
  }

  companion object {
    fun open(file: File): PdfDocument? = try {
      val fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
      try { PdfDocument(PdfRenderer(fd), fd) } catch (e: Exception) { fd.close(); null } // encrypted or damaged
    } catch (_: Exception) {
      null
    }
  }
}

@Composable
private fun PdfViewer(file: ArtifactFile) {
  val context = LocalContext.current
  val document = remember(file) { PdfDocument.open(ArtifactFiles.write(context, file)) }
  DisposableEffect(document) { onDispose { document?.close() } }
  if (document == null) {
    Unsupported(stringResource(R.string.art_pdf_failed))
    return
  }
  val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
  LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    items((0 until document.pageCount).toList()) { index -> PdfPage(document, index, widthPx) }
  }
}

@Composable
private fun PdfPage(document: PdfDocument, index: Int, widthPx: Int) {
  val page by produceState<Bitmap?>(null, document, index) { value = document.render(index, widthPx) }
  val bitmap = page
  if (bitmap == null) Box(Modifier.fillMaxWidth().aspectRatio(0.707f).background(PiCodeColors.Surface))
  else Image(bitmap = bitmap.asImageBitmap(), contentDescription = stringResource(R.string.art_page, index + 1), modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
}
