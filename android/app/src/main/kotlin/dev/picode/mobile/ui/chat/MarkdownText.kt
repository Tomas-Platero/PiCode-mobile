package dev.picode.mobile.ui.chat

import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.picode.mobile.chat.CodeBlock
import dev.picode.mobile.chat.ColumnAlign
import dev.picode.mobile.chat.TableBlock
import dev.picode.mobile.chat.Heading
import dev.picode.mobile.chat.ListBlock
import dev.picode.mobile.chat.MdBlock
import dev.picode.mobile.chat.Paragraph
import dev.picode.mobile.chat.Quote
import dev.picode.mobile.chat.Rule
import dev.picode.mobile.chat.Span
import dev.picode.mobile.chat.parseMarkdown
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.launch

/** Renders model output. Re-parsed on every streamed delta: the parser is cheap and never throws. */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
  val blocks = remember(text) { parseMarkdown(text) }
  Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
    blocks.forEach { Block(it) }
  }
}

@Composable
private fun Block(block: MdBlock) {
  when (block) {
    is Paragraph -> Text(inline(block.spans), style = MaterialTheme.typography.bodyLarge)
    is Heading ->
      Text(
        inline(block.spans),
        style = when (block.level) {
          1 -> MaterialTheme.typography.titleLarge
          2 -> MaterialTheme.typography.titleMedium
          else -> MaterialTheme.typography.titleSmall
        },
        fontWeight = FontWeight.SemiBold,
      )
    is CodeBlock -> CodeCard(block)
    is ListBlock ->
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        block.items.forEachIndexed { index, item ->
          Row {
            Text(if (block.ordered) "${index + 1}." else "•", color = PiCodeColors.Muted, modifier = Modifier.width(26.dp))
            Text(inline(item), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
          }
        }
      }
    is Quote ->
      Row(Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(PiCodeColors.Selection))
        Text(
          inline(block.spans),
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.bodyLarge,
          modifier = Modifier.padding(start = 12.dp),
        )
      }
    is TableBlock -> TableCard(block)
    Rule -> HorizontalDivider(color = PiCodeColors.Border)
  }
}

/** A pipe table: columns share the width, or scroll sideways when they would get too narrow to read. */
@Composable
private fun TableCard(block: TableBlock) {
  val shape = RoundedCornerShape(10.dp)
  BoxWithConstraints(Modifier.fillMaxWidth().clip(shape).border(1.dp, PiCodeColors.Border, shape)) {
    val columns = block.header.size.coerceAtLeast(1)
    val cellWidth = maxOf(120.dp, maxWidth / columns)
    Column(Modifier.horizontalScroll(rememberScrollState())) {
      TableRow(block.header, block.align, cellWidth, header = true)
      block.rows.forEach {
        HorizontalDivider(color = PiCodeColors.Border)
        TableRow(it, block.align, cellWidth, header = false)
      }
    }
  }
}

@Composable
private fun TableRow(cells: List<List<Span>>, align: List<ColumnAlign>, cellWidth: androidx.compose.ui.unit.Dp, header: Boolean) {
  Row(Modifier.background(if (header) PiCodeColors.Sidebar else PiCodeColors.Surface).height(IntrinsicSize.Min)) {
    cells.forEachIndexed { c, spans ->
      Text(
        inline(spans),
        style = MaterialTheme.typography.bodyMedium,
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
  val shape = RoundedCornerShape(10.dp)
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  var copied by remember { mutableStateOf(false) }

  Column(Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)) {
    Row(
      Modifier.fillMaxWidth().background(PiCodeColors.Sidebar).padding(start = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        block.language.ifBlank { "code" },
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.weight(1f),
      )
      TextButton(
        onClick = {
          scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("code", block.code))) }
          copied = true
        },
      ) {
        Text(if (copied) stringResource(R.string.action_copied) else stringResource(R.string.action_copy), color = PiCodeColors.Accent, style = MaterialTheme.typography.labelMedium)
      }
    }
    // Code never wraps: a horizontal scroll keeps columns aligned, like in the editor.
    Text(
      block.code,
      style = CodeTextStyle,
      color = PiCodeColors.Foreground,
      softWrap = false,
      modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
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
        background = if (span.code) PiCodeColors.Selection else androidx.compose.ui.graphics.Color.Unspecified,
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
