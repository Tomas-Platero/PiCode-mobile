package dev.picode.mobile.memory

import androidx.annotation.StringRes
import dev.picode.mobile.R

/** A project and how many memories PiCode keeps for it. */
data class MemoryProject(val name: String, val memories: Int)

/** [ready] is false when the memory engine is switched off on the PC, which is not the same as having nothing. */
data class MemorySummary(val ready: Boolean, val total: Int, val projects: List<MemoryProject>)

data class MemoryItem(val id: Long, val title: String, val kind: String, val project: String, val updatedAt: Long, val preview: String?)

data class MemoryDetail(
  val id: Long,
  val title: String,
  val kind: String,
  val project: String,
  val updatedAt: Long,
  val createdAt: Long,
  /** Markdown, at most 20,000 characters. */
  val content: String,
  val truncated: Boolean,
)

/** What the Memory screens know. Read only: nothing here can change a memory. */
data class MemoryState(
  val summary: MemorySummary? = null,
  val project: String? = null,
  /** The search text last submitted, trimmed. */
  val query: String = "",
  val items: List<MemoryItem>? = null,
  val loading: Boolean = false,
  val opening: Long? = null,
  val opened: MemoryDetail? = null,
  val error: String? = null,
) {
  val stopped: Boolean get() = summary?.ready == false
  val showDetail: Boolean get() = opening != null || opened != null
  /** Something to ask the PC for: a project's latest, or a search. */
  private val hasQuestion: Boolean get() = project != null || query.isNotEmpty()

  /** The overview arrived. A first visit starts on the biggest project so there is something to read at once. */
  fun withSummary(summary: MemorySummary): MemoryState {
    if (!summary.ready) return copy(summary = summary, items = null, loading = false, error = null)
    val pick = if (project == null && query.isEmpty() && items == null) summary.projects.firstOrNull()?.name else project
    return copy(summary = summary, project = pick, loading = hasQuestionFor(pick), error = null)
  }

  private fun hasQuestionFor(pick: String?) = pick != null || query.isNotEmpty()

  /** Tapping the selected project again clears it. */
  fun choosing(name: String): MemoryState {
    val next = if (name == project) null else name
    return copy(project = next, items = null, loading = hasQuestionFor(next), error = null)
  }

  fun searching(text: String): MemoryState {
    val q = text.trim()
    return copy(query = q, items = null, loading = project != null || q.isNotEmpty(), error = null)
  }

  /** An answer only counts for the question still on screen; a late one for an older question is dropped. */
  fun withList(project: String?, query: String?, available: Boolean, list: List<MemoryItem>): MemoryState {
    if (!available) return copy(summary = MemorySummary(false, 0, emptyList()), items = null, loading = false)
    if (project != this.project || (query ?: "") != this.query) return this
    return copy(items = list, loading = false, error = null)
  }

  fun requesting(id: Long) = copy(opening = id, opened = null, error = null)

  fun opened(detail: MemoryDetail): MemoryState = if (opening == detail.id) copy(opening = null, opened = detail, error = null) else this

  fun closed() = copy(opening = null, opened = null)
}

/** The note class as words: "bugfix" reads "Bug fix". */
fun kindLabel(kind: String): String {
  val k = kind.trim().replace('_', ' ')
  if (k.isEmpty()) return "Note"
  if (k.equals("bugfix", ignoreCase = true)) return "Bug fix"
  return k.replaceFirstChar { it.uppercase() }
}

/** The string for a known note class, or null when the PC sent one we have no words for. */
@StringRes
fun kindLabelRes(kind: String): Int? = when (kind.trim().replace('_', ' ').lowercase().replace(" ", "")) {
  "", "note" -> R.string.mem_kind_note
  "bugfix" -> R.string.mem_kind_bugfix
  "decision" -> R.string.mem_kind_decision
  "architecture" -> R.string.mem_kind_architecture
  "discovery" -> R.string.mem_kind_discovery
  "pattern" -> R.string.mem_kind_pattern
  "config" -> R.string.mem_kind_config
  "preference" -> R.string.mem_kind_preference
  else -> null
}
