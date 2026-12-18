package dev.picode.mobile.chat

enum class ToolStatus { Running, Done, Failed }

enum class NoticeLevel { Info, Warning, Error }

/** One row of the conversation. [key] is stable, for lazy-list item identity. */
sealed interface ChatItem {
  val key: String
}

data class UserMessage(override val key: String, val text: String) : ChatItem

data class AssistantMessage(
  override val key: String,
  val text: String,
  val thinking: String,
  /** True while tokens are still arriving (between `message_start` and `message_end`). */
  val streaming: Boolean,
) : ChatItem

data class ToolCall(
  override val key: String,
  val toolCallId: String,
  val name: String,
  /** Short human summary of the arguments (the command, the path, or compact JSON). */
  val args: String,
  val status: ToolStatus,
  val output: String?,
  val durationMs: Long?,
) : ChatItem

data class Notice(override val key: String, val text: String, val level: NoticeLevel) : ChatItem

/** A question pi (via an extension) is waiting on: allow/deny, pick one, or free text. */
data class Approval(
  /** Echo this id in the `ui_response`. */
  val id: String,
  /** `confirm`, `select`, `input` or `editor`. */
  val method: String,
  val title: String,
  val message: String?,
  val options: List<String>,
  val timeoutMs: Long?,
)

data class ChatState(
  val items: List<ChatItem> = emptyList(),
  /** True from `agent_start` until `agent_settled`. */
  val running: Boolean = false,
  val approval: Approval? = null,
  /** pi exited: nothing more will happen in this session. */
  val ended: Boolean = false,
  /** A stored conversation was reopened and pi has not yet sent its past. */
  val loadingHistory: Boolean = false,
  /** Highest bridge `seq` applied; replays at or below it are ignored. */
  val lastSeq: Long = 0,
  internal val nextKey: Int = 0,
)
