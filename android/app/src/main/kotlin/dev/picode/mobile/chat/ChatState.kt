package dev.picode.mobile.chat

import dev.picode.mobile.tasks.TaskDetailState
import dev.picode.mobile.tasks.TasksState

enum class ToolStatus { Running, Done, Failed }

enum class NoticeLevel { Info, Warning, Error }

/** One image block of a pi message; [data] is base64. */
data class ChatImage(val data: String, val mimeType: String) {
  override fun toString() = "ChatImage(mimeType=$mimeType, bytes=${data.length})"
}

/** A file attached to a user prompt, recovered from pi's `[File attached: ...]` lines. */
data class AttachedFile(val name: String, val path: String)

/** An issue the PC added to a user prompt, recovered from its `[Issue attached: ...]` block. */
data class AttachedIssue(val key: String, val title: String)

/** One row of the conversation. [key] is stable, for lazy-list item identity. */
sealed interface ChatItem {
  val key: String
}

data class UserMessage(
  override val key: String,
  val text: String,
  val images: List<ChatImage> = emptyList(),
  val files: List<AttachedFile> = emptyList(),
  val issues: List<AttachedIssue> = emptyList(),
) : ChatItem

data class AssistantMessage(
  override val key: String,
  val text: String,
  val thinking: String,
  /** True while tokens are still arriving (between `message_start` and `message_end`). */
  val streaming: Boolean,
  val images: List<ChatImage> = emptyList(),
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
  val images: List<ChatImage> = emptyList(),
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
  /** Messages sent while the agent works that it has not picked up yet. */
  val queued: List<String> = emptyList(),
  /** pi exited: nothing more will happen in this session. */
  val ended: Boolean = false,
  /** A stored conversation was reopened and pi has not yet sent its past. */
  val loadingHistory: Boolean = false,
  /** Highest bridge `seq` applied; replays at or below it are ignored. */
  val lastSeq: Long = 0,
  /** The tasks and agents of this conversation as PiCode reports them. */
  val tasks: TasksState = TasksState(),
  /** The task opened from that panel, when its live transcript sheet is showing. */
  val taskDetail: TaskDetailState? = null,
  internal val nextKey: Int = 0,
)
