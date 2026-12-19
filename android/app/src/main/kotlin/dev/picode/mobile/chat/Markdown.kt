package dev.picode.mobile.chat

/**
 * A deliberately small markdown dialect: what coding agents actually write.
 * It never throws and is safe to run on half-received text while streaming:
 * an unclosed ``` fence is already a code block, and an unclosed `**`, `*` or backtick stays literal.
 */
sealed interface MdBlock

data class Paragraph(val spans: List<Span>) : MdBlock
data class Heading(val level: Int, val spans: List<Span>) : MdBlock
data class CodeBlock(val language: String, val code: String, val closed: Boolean) : MdBlock
data class ListBlock(val ordered: Boolean, val items: List<List<Span>>) : MdBlock
data class Quote(val spans: List<Span>) : MdBlock
data object Rule : MdBlock

enum class ColumnAlign { Start, Center, End }

/** A pipe table. Every row has exactly as many cells as the header. */
data class TableBlock(val header: List<List<Span>>, val align: List<ColumnAlign>, val rows: List<List<List<Span>>>) : MdBlock

/** [link] is set only for http(s) URLs: model output must never get a clickable intent:/file:/javascript: link. */
data class Span(
  val text: String,
  val bold: Boolean = false,
  val italic: Boolean = false,
  val code: Boolean = false,
  val link: String? = null,
)

private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
private val RULE = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
private val BULLET = Regex("^\\s*[-*+]\\s+(.*)$")
private val NUMBERED = Regex("^\\s*\\d+[.)]\\s+(.*)$")
private val QUOTE = Regex("^\\s*>\\s?(.*)$")
private val TABLE_DELIMITER_CELL = Regex("^:?-+:?$")

/** `a | b` style row to its cells; `\\|` keeps a pipe inside a cell. */
private fun splitRow(line: String): List<String> {
  val cells = mutableListOf<String>()
  val cell = StringBuilder()
  var i = 0
  val t = line.trim()
  while (i < t.length) {
    val c = t[i]
    when {
      c == '\\' && i + 1 < t.length && t[i + 1] == '|' -> { cell.append('|'); i++ }
      c == '|' -> { cells += cell.toString().trim(); cell.setLength(0) }
      else -> cell.append(c)
    }
    i++
  }
  cells += cell.toString().trim()
  // A leading or trailing pipe makes an empty first/last piece that is not a column.
  if (t.startsWith("|")) cells.removeAt(0)
  if (t.endsWith("|") && !t.endsWith("\\|") && cells.isNotEmpty()) cells.removeAt(cells.size - 1)
  return cells
}

/** The delimiter row `|---|:-:|` of a table, as column alignments; null when the line is not one. */
private fun delimiterRow(line: String): List<ColumnAlign>? {
  if ('-' !in line || !line.contains('|') && !TABLE_DELIMITER_CELL.matches(line.trim())) return null
  val cells = splitRow(line)
  if (cells.isEmpty() || !cells.all { TABLE_DELIMITER_CELL.matches(it) }) return null
  return cells.map {
    when {
      it.startsWith(":") && it.endsWith(":") -> ColumnAlign.Center
      it.endsWith(":") -> ColumnAlign.End
      else -> ColumnAlign.Start
    }
  }
}

fun parseMarkdown(text: String): List<MdBlock> {
  val blocks = mutableListOf<MdBlock>()
  val paragraph = StringBuilder()

  fun flushParagraph() {
    if (paragraph.isNotBlank()) blocks += Paragraph(parseInline(paragraph.toString().trim()))
    paragraph.setLength(0)
  }

  val lines = text.replace("\r\n", "\n").split('\n')
  var i = 0
  while (i < lines.size) {
    val line = lines[i]
    val trimmed = line.trimStart()
    when {
      trimmed.startsWith("```") -> {
        flushParagraph()
        val language = trimmed.removePrefix("```").trim()
        val body = mutableListOf<String>()
        var closed = false
        i++
        while (i < lines.size) {
          if (lines[i].trimStart().startsWith("```")) { closed = true; break }
          body += lines[i]
          i++
        }
        blocks += CodeBlock(language, body.joinToString("\n"), closed)
      }
      line.isBlank() -> flushParagraph()
      RULE.matches(line) -> { flushParagraph(); blocks += Rule }
      HEADING.matches(line) -> {
        flushParagraph()
        val m = HEADING.matchEntire(line)!!
        blocks += Heading(m.groupValues[1].length, parseInline(m.groupValues[2].trim()))
      }
      line.contains('|') && i + 1 < lines.size && delimiterRow(lines[i + 1]) != null && splitRow(line).size == delimiterRow(lines[i + 1])!!.size -> {
        flushParagraph()
        val align = delimiterRow(lines[i + 1])!!
        val columns = align.size
        val fit = { cells: List<String> -> List(columns) { c -> parseInline(cells.getOrElse(c) { "" }) } }
        val header = fit(splitRow(line))
        i += 2
        val rows = mutableListOf<List<List<Span>>>()
        while (i < lines.size && lines[i].isNotBlank() && lines[i].contains('|')) {
          rows += fit(splitRow(lines[i]))
          i++
        }
        blocks += TableBlock(header, align, rows)
        continue
      }
      BULLET.matches(line) || NUMBERED.matches(line) -> {
        flushParagraph()
        val ordered = NUMBERED.matches(line)
        val items = mutableListOf<List<Span>>()
        while (i < lines.size) {
          val m = (if (ordered) NUMBERED else BULLET).matchEntire(lines[i]) ?: break
          items += parseInline(m.groupValues[1].trim())
          i++
        }
        blocks += ListBlock(ordered, items)
        continue // i already points at the first line after the list
      }
      QUOTE.matches(line) -> {
        flushParagraph()
        val quoted = StringBuilder()
        while (i < lines.size) {
          val m = QUOTE.matchEntire(lines[i]) ?: break
          if (quoted.isNotEmpty()) quoted.append(' ')
          quoted.append(m.groupValues[1].trim())
          i++
        }
        blocks += Quote(parseInline(quoted.toString()))
        continue
      }
      else -> {
        if (paragraph.isNotEmpty()) paragraph.append(' ')
        paragraph.append(line.trim())
      }
    }
    i++
  }
  flushParagraph()
  return blocks
}

fun parseInline(s: String, bold: Boolean = false, italic: Boolean = false): List<Span> {
  val spans = mutableListOf<Span>()
  val buffer = StringBuilder()

  fun flush() {
    if (buffer.isNotEmpty()) spans += Span(buffer.toString(), bold = bold, italic = italic)
    buffer.setLength(0)
  }

  var i = 0
  while (i < s.length) {
    val c = s[i]
    when {
      c == '`' -> {
        val end = s.indexOf('`', i + 1)
        if (end > i + 1) {
          flush()
          spans += Span(s.substring(i + 1, end), bold = bold, italic = italic, code = true)
          i = end + 1
          continue
        }
        buffer.append(c)
      }
      s.startsWith("**", i) -> {
        val end = s.indexOf("**", i + 2)
        if (end > i + 2) {
          flush()
          spans += parseInline(s.substring(i + 2, end), bold = true, italic = italic)
          i = end + 2
          continue
        }
        buffer.append("**")
        i += 2
        continue
      }
      (c == '*' || c == '_') && opensEmphasis(s, i, c) -> {
        val end = closingEmphasis(s, i, c)
        if (end > i + 1) {
          flush()
          spans += parseInline(s.substring(i + 1, end), bold = bold, italic = true)
          i = end + 1
          continue
        }
        buffer.append(c)
      }
      c == '[' -> {
        val close = s.indexOf(']', i + 1)
        if (close > i && s.startsWith("](", close)) {
          val end = s.indexOf(')', close + 2)
          if (end > close) {
            flush()
            val label = s.substring(i + 1, close)
            val url = s.substring(close + 2, end).trim()
            if (label.isNotEmpty()) spans += Span(label, bold = bold, italic = italic, link = url.takeIf(::isSafeLink))
            i = end + 1
            continue
          }
        }
        buffer.append(c)
      }
      else -> buffer.append(c)
    }
    i++
  }
  flush()
  return spans
}

private fun isSafeLink(url: String) = url.startsWith("https://") || url.startsWith("http://")

private fun opensEmphasis(s: String, i: Int, marker: Char): Boolean {
  if (i + 1 >= s.length || s[i + 1].isWhitespace() || s[i + 1] == marker) return false
  // snake_case_names and 2*3*4 are not emphasis: a `_` must start a word.
  if (marker == '_' && i > 0 && s[i - 1].isLetterOrDigit()) return false
  return true
}

private fun closingEmphasis(s: String, from: Int, marker: Char): Int {
  var j = from + 1
  while (j < s.length) {
    val j2 = s.indexOf(marker, j)
    if (j2 < 0) return -1
    val before = s[j2 - 1]
    val after = s.getOrNull(j2 + 1)
    val closes = !before.isWhitespace() && (marker == '*' || after == null || !after.isLetterOrDigit())
    if (closes) return j2
    j = j2 + 1
  }
  return -1
}
