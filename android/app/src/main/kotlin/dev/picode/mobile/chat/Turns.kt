package dev.picode.mobile.chat

import java.util.Locale
import kotlin.math.roundToLong

/** One row of the conversation on screen; see [displayRows]. */
sealed interface DisplayRow {
  val key: String

  data class One(val item: ChatItem) : DisplayRow {
    override val key: String get() = item.key
  }

  /** Tool calls in a row, while their turn is still open. */
  data class Tools(val tools: List<ToolCall>) : DisplayRow {
    override val key: String get() = "tools:" + tools.first().key
  }

  /** Everything the agent did before the answer of a finished turn. */
  data class Work(val items: List<ChatItem>) : DisplayRow {
    override val key: String get() = "work:" + items.first().key
  }
}

/**
 * What the chat shows for [items]. A finished turn that used tools folds its steps into one [DisplayRow.Work], leaving the
 * question and the answer; [foldLatest] says whether the newest turn is finished too. Notices and pictures never fold.
 */
fun displayRows(items: List<ChatItem>, foldLatest: Boolean): List<DisplayRow> {
  val rows = ArrayList<DisplayRow>()
  var start = 0
  while (start < items.size) {
    var end = start + 1
    while (end < items.size && items[end] !is UserMessage) end++
    val turn = items.subList(start, end)
    val work = if (end < items.size || foldLatest) foldedTurn(turn) else null
    rows += work ?: openRows(turn)
    start = end
  }
  return rows
}

private fun foldedTurn(turn: List<ChatItem>): List<DisplayRow>? {
  val answerAt = turn.indexOfLast { it is AssistantMessage && it.text.isNotBlank() }
  if (answerAt < 0) return null
  val before = turn.subList(0, answerAt)
  if (before.none { it is ToolCall }) return null
  val answer = turn[answerAt] as AssistantMessage
  val (steps, kept) = before.partition { it is ToolCall || (it is AssistantMessage && it.images.isEmpty()) }
  val reasoning = answer.takeIf { it.thinking.isNotBlank() }?.copy(key = answer.key + ":thinking", text = "", images = emptyList())
  val (question, visible) = kept.partition { it is UserMessage }
  return question.map(DisplayRow::One) +
    DisplayRow.Work(steps + listOfNotNull(reasoning)) +
    visible.map(DisplayRow::One) +
    DisplayRow.One(answer.copy(thinking = "")) +
    openRows(turn.subList(answerAt + 1, turn.size))
}

/** Consecutive tool calls share a row; an isolated call keeps its own. */
private fun openRows(items: List<ChatItem>): List<DisplayRow> {
  val rows = ArrayList<DisplayRow>()
  var i = 0
  while (i < items.size) {
    var j = i
    while (j < items.size && items[j] is ToolCall) j++
    if (j - i >= 2) {
      rows.add(DisplayRow.Tools(items.subList(i, j).filterIsInstance<ToolCall>()))
      i = j
    } else {
      rows.add(DisplayRow.One(items[i]))
      i++
    }
  }
  return rows
}

enum class ToolKind { Read, Ran, Edited, Searched, Other }

private fun kindOf(tool: ToolCall): ToolKind =
  when (tool.name) {
    "read" -> ToolKind.Read
    "bash" -> ToolKind.Ran
    "write", "edit" -> ToolKind.Edited
    "grep", "find", "ls" -> ToolKind.Searched
    else -> ToolKind.Other
  }

/** How much of each kind of work was done, in the order it first happened. Files are counted once however often they were touched. */
fun summarizeTools(tools: List<ToolCall>): List<Pair<ToolKind, Int>> =
  tools.groupBy(::kindOf).map { (kind, calls) ->
    val files = kind == ToolKind.Read || kind == ToolKind.Edited
    kind to if (files) calls.distinctBy { it.args.ifBlank { it.key } }.size else calls.size
  }

/** "158 ms", "4.2 s", "17 s", "2 min 5 s". */
fun durationText(ms: Long, locale: Locale): String {
  if (ms < 1_000) return "$ms ms"
  if (ms < 9_950) return String.format(locale, "%.1f s", ms / 1000.0)
  val seconds = (ms / 1000.0).roundToLong()
  if (seconds < 60) return "$seconds s"
  val rest = seconds % 60
  return "${seconds / 60} min" + if (rest > 0) " $rest s" else ""
}

/** The written question that led to the answer [answerKey]; null when that turn had none. */
fun promptBefore(items: List<ChatItem>, answerKey: String): String? {
  val at = items.indexOfFirst { it.key == answerKey }
  if (at < 0) return null
  return items.subList(0, at).filterIsInstance<UserMessage>().lastOrNull()?.text?.takeIf { it.isNotBlank() }
}
