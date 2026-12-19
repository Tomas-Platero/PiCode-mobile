package dev.picode.mobile.ui.chat

import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.chat.CodeBlock
import dev.picode.mobile.chat.ColumnAlign
import dev.picode.mobile.chat.Heading
import dev.picode.mobile.chat.ListBlock
import dev.picode.mobile.chat.MdBlock
import dev.picode.mobile.chat.Paragraph
import dev.picode.mobile.chat.Quote
import dev.picode.mobile.chat.Rule
import dev.picode.mobile.chat.Span
import dev.picode.mobile.chat.TableBlock
import dev.picode.mobile.chat.parseMarkdown
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.launch

/** Renders model output with the chat's reading styles. Re-parsed on every streamed delta. */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier, textStyle: TextStyle? = null) {
  val blocks = remember(text) { parseMarkdown(text) }
  val body = textStyle ?: MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp, letterSpacing = 0.1.sp)
  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    blocks.forEach { Block(it, body) }
  }
}

@Composable
private fun Block(block: MdBlock, body: TextStyle) {
  when (block) {
    is Paragraph -> Text(inline(block.spans), style = body, color = PiCodeColors.Foreground)
    is Heading ->
      Text(
        inline(block.spans),
        style = when (block.level) {
          1 -> MaterialTheme.typography.titleLarge
          2 -> MaterialTheme.typography.titleMedium
          else -> MaterialTheme.typography.titleSmall
        }.copy(lineHeight = when (block.level) { 1 -> 30.sp; 2 -> 24.sp; else -> 21.sp }),
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
      )
    is CodeBlock -> CodeCard(block)
    is ListBlock ->
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        block.items.forEachIndexed { index, item ->
          Row(verticalAlignment = Alignment.Top) {
            Text(
              if (block.ordered) "${index + 1}." else "•",
              color = PiCodeColors.Accent,
              fontWeight = FontWeight.SemiBold,
              style = body,
              modifier = Modifier.width(24.dp),
            )
            Text(inline(item), style = body, color = PiCodeColors.Foreground, modifier = Modifier.weight(1f))
          }
        }
      }
    is Quote -> {
      val shape = RoundedCornerShape(12.dp)
      Row(
        Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Accent.copy(alpha = 0.06f))
          .height(IntrinsicSize.Min),
      ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(PiCodeColors.Accent.copy(alpha = 0.75f)))
        Text(
          inline(block.spans),
          color = PiCodeColors.Muted,
          style = body,
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
      }
    }
    is TableBlock -> TableCard(block, body)
    Rule -> HorizontalDivider(color = PiCodeColors.GlassBorder)
  }
}

/** A pipe table: columns share the width, or scroll sideways when they would get too narrow to read. */
@Composable
private fun TableCard(block: TableBlock, body: TextStyle) {
  val shape = RoundedCornerShape(14.dp)
  BoxWithConstraints(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
      .border(1.dp, PiCodeColors.GlassBorder, shape),
  ) {
    val columns = block.header.size.coerceAtLeast(1)
    val cellWidth = maxOf(120.dp, maxWidth / columns)
    Column(Modifier.horizontalScroll(rememberScrollState())) {
      TableRow(block.header, block.align, cellWidth, header = true, body = body)
      block.rows.forEach {
        HorizontalDivider(color = PiCodeColors.GlassBorder)
        TableRow(it, block.align, cellWidth, header = false, body = body)
      }
    }
  }
}

@Composable
private fun TableRow(cells: List<List<Span>>, align: List<ColumnAlign>, cellWidth: androidx.compose.ui.unit.Dp, header: Boolean, body: TextStyle) {
  Row(
    Modifier.background(if (header) PiCodeColors.OverlaySurface else Color.Transparent).height(IntrinsicSize.Min),
  ) {
    cells.forEachIndexed { c, spans ->
      Text(
        inline(spans),
        style = body.copy(fontSize = 14.sp, lineHeight = 20.sp),
        color = if (header) PiCodeColors.Foreground else PiCodeColors.Foreground.copy(alpha = 0.92f),
        fontWeight = if (header) FontWeight.SemiBold else null,
        textAlign = when (align.getOrNull(c)) {
          ColumnAlign.Center -> TextAlign.Center
          ColumnAlign.End -> TextAlign.End
          else -> TextAlign.Start
        },
        modifier = Modifier.width(cellWidth).padding(horizontal = 12.dp, vertical = 8.dp),
      )
    }
  }
}

@Composable
private fun CodeCard(block: CodeBlock) {
  val shape = RoundedCornerShape(16.dp)
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  var copied by remember { mutableStateOf(false) }
  val pillShape = RoundedCornerShape(50)

  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.CodePanel)
      .border(1.dp, PiCodeColors.GlassBorder, shape),
  ) {
    Row(
      Modifier.fillMaxWidth().background(PiCodeColors.OverlaySurface.copy(alpha = 0.04f)).padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        block.language.ifBlank { "code" },
        color = PiCodeColors.Accent,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.clip(pillShape).background(PiCodeColors.Accent.copy(alpha = 0.12f))
          .border(1.dp, PiCodeColors.Accent.copy(alpha = 0.25f), pillShape)
          .padding(horizontal = 9.dp, vertical = 3.dp),
      )
      Box(Modifier.weight(1f))
      Box(
        Modifier.clip(pillShape).background(PiCodeColors.OverlaySurface)
          .border(1.dp, PiCodeColors.GlassBorder, pillShape)
          .clickable {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("code", block.code))) }
            copied = true
          }
          .padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Text(
          if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy),
          color = PiCodeColors.Accent,
          style = MaterialTheme.typography.labelSmall,
        )
      }
    }
    // Code never wraps: a horizontal scroll keeps columns aligned, like in the editor.
    Text(
      block.code,
      style = CodeTextStyle,
      color = PiCodeColors.Foreground,
      softWrap = false,
      modifier = Modifier.horizontalScroll(rememberScrollState()).padding(14.dp),
    )
  }
}

private fun inline(spans: List<Span>): AnnotatedString =
  buildAnnotatedString {
    for (span in spans) {
      val style = SpanStyle(
        fontWeight = if (span.bold) FontWeight.Bold else null,
        fontStyle = if (span.italic) FontStyle.Italic else null,
        fontFamily = if (span.code) FontFamily.Monospace else null,
        background = if (span.code) PiCodeColors.Accent.copy(alpha = 0.12f) else Color.Unspecified,
        color = if (span.code) PiCodeColors.InlineCode else Color.Unspecified,
      )
      val link = span.link
      if (link != null) {
        withLink(LinkAnnotation.Url(link, TextLinkStyles(SpanStyle(color = PiCodeColors.Accent, textDecoration = TextDecoration.Underline)))) {
          withStyle(style) { append(span.text) }
        }
      } else {
        withStyle(style) { append(span.text) }
      }
    }
  }
