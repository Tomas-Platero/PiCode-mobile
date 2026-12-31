package dev.picode.mobile.chat

import dev.picode.mobile.protocol.stringList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Pure function from pi's RPC event stream to what the screen shows.
 *
 * Shapes were taken from a recorded run of pi 1.10.0 (see `pi-read-tool-run.jsonl`):
 * `message_end` is authoritative for a message, `message_update` deltas only drive the live
 * typing effect, and tool progress comes from `tool_execution_*`. Unknown events are ignored,
 * so a newer pi never breaks the screen.
 */
fun ChatState.apply(seq: Long, event: JsonObject): ChatState {
  if (seq <= lastSeq) return this // replay of something already applied
  val next = reduce(event)
  return next.copy(lastSeq = seq)
}

/** The user answered (or dismissed) the pending question locally. */
fun ChatState.approvalResolved(id: String): ChatState =
  if (approval?.id == id) copy(approval = null) else this

private fun ChatState.reduce(event: JsonObject): ChatState =
  when (event.str("type")) {
    "agent_start" -> copy(running = true)
    "agent_settled" -> copy(running = false, approval = null, items = items.map(::stopStreaming))
    "bridge_session_exit" -> onExit(event["code"]?.let { (it as? JsonPrimitive)?.longOrNull })
    "bridge_approval_resolved" -> if (approval?.id == event.str("id")) copy(approval = null) else this

    "message_start" -> onMessageStart(event.obj("message"))
    "message_update" -> onMessageUpdate(event.obj("assistantMessageEvent"))
    "message_end" -> onMessageEnd(event.obj("message"))

    "tool_execution_start" -> onToolStart(event)
    "tool_execution_end" -> onToolEnd(event)

    "extension_ui_request" -> onUiRequest(event)
    "queue_update" -> copy(queued = event.texts("steering") + event.texts("followUp"))
    // extension_error: a plug-in failing on the PC is for whoever sits at the PC, not for the chat on the phone.
    "compaction_start" -> withNotice("Compacting context…", NoticeLevel.Info)
    "auto_retry_start" -> withNotice("Retrying…", NoticeLevel.Warning)
    else -> this
  }

private fun ChatState.onExit(code: Long?): ChatState {
  val clean = code == 0L
  // Windows reports -1 as 4294967295; show the signed value people recognise.
  val shown = code?.let { if (it > Int.MAX_VALUE) it - (1L shl 32) else it }
  val text = if (clean) "Session ended." else "Session ended unexpectedly (exit code ${shown ?: "unknown"})."
  val (key, state) = allocate("n")
  return state.copy(
    running = false,
    approval = null,
    queued = emptyList(),
    ended = true,
    loadingHistory = false,
    items = state.items.map(::stopStreaming) + Notice(key, text, if (clean) NoticeLevel.Info else NoticeLevel.Error),
  )
}

/**
 * Rebuild a conversation from pi's `get_messages` (used when reopening a stored session, whose past pi does not
 * replay as events). Each stored message is applied as if it had just ended, so tool calls and results line up.
 */
fun ChatState.withHistory(messages: JsonArray): ChatState =
  messages.fold(copy(loadingHistory = false)) { state, message ->
    val obj = message as? JsonObject ?: return@fold state
    if (obj.str("role") == "system") state else state.onMessageEnd(obj)
  }

/**
 * Opening a session from the list: pi's stored history is the whole truth, the replayed events are only its tail.
 * A run in progress cannot be merged with it, so that case keeps the replayed state.
 */
fun ChatState.replaceWithHistory(messages: JsonArray): ChatState =
  if (running) copy(loadingHistory = false)
  else ChatState().withHistory(messages).copy(lastSeq = lastSeq, approval = approval, ended = ended, tasks = tasks, queued = queued)

private fun JsonObject.texts(key: String): List<String> =
  (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

/** The phone was away longer than the bridge keeps history: say so rather than pretend the chat is complete. */
fun ChatState.withGapNotice(): ChatState = withNotice("You missed some earlier activity while this phone was away.", NoticeLevel.Warning)

private fun ChatState.onMessageStart(message: JsonObject?): ChatState {
  return when (message?.str("role")) {
    "assistant" -> {
      val (key, state) = allocate("m")
      state.copy(items = state.items + AssistantMessage(key, text = "", thinking = "", streaming = true))
    }
    else -> this // user/toolResult render at message_end; system is never shown
  }
}

private fun ChatState.onMessageUpdate(update: JsonObject?): ChatState {
  val delta = update?.str("delta") ?: return this
  val index = items.indexOfLast { it is AssistantMessage && it.streaming }
  if (index < 0) return this
  val current = items[index] as AssistantMessage
  val updated =
    when (update.str("type")) {
      "text_delta" -> current.copy(text = current.text + delta)
      "thinking_delta" -> current.copy(thinking = current.thinking + delta)
      else -> return this
    }
  return copy(items = items.toMutableList().also { it[index] = updated })
}

private fun ChatState.onMessageEnd(message: JsonObject?): ChatState {
  message ?: return this
  return when (message.str("role")) {
    "user" -> {
      val blocks = message.blocks()
      val parsed = parseUserFiles(blocks.joinText("text"))
      val images = blocks.images()
      if (parsed.text.isBlank() && images.isEmpty() && parsed.files.isEmpty() && parsed.issues.isEmpty()) return this
      val (key, state) = allocate("m")
      state.copy(items = state.items + UserMessage(key, parsed.text, images, parsed.files, parsed.issues))
    }
    "assistant" -> finishAssistant(message)
    "toolResult" -> {
      val id = message.str("toolCallId") ?: return this
      val blocks = message.blocks()
      val images = blocks.images()
      updateTool(id) {
        it.copy(
          status = if (message.bool("isError") == true) ToolStatus.Failed else ToolStatus.Done,
          output = blocks.joinText("text").ifEmpty { it.output },
          durationMs = message.long("durationMs") ?: it.durationMs,
          images = images.ifEmpty { it.images },
        )
      }
    }
    else -> this
  }
}

private fun ChatState.finishAssistant(message: JsonObject): ChatState {
  val blocks = message.blocks()
  val text = blocks.joinText("text")
  val thinking = blocks.joinText("thinking", "text")
  val images = blocks.images()

  var state = this
  val index = state.items.indexOfLast { it is AssistantMessage && it.streaming }
  val items = state.items.toMutableList()
  if (index >= 0) {
    val streamed = items[index] as AssistantMessage
    val finalText = text.ifEmpty { streamed.text }
    val finalThinking = thinking.ifEmpty { streamed.thinking }
    val finalImages = images.ifEmpty { streamed.images }
    if (finalText.isBlank() && finalThinking.isBlank() && finalImages.isEmpty()) items.removeAt(index) // tool-call-only turn: no empty bubble
    else items[index] = streamed.copy(text = finalText, thinking = finalThinking, streaming = false, images = finalImages)
    state = state.copy(items = items)
  } else if (text.isNotBlank() || thinking.isNotBlank() || images.isNotEmpty()) {
    val (key, allocated) = state.allocate("m")
    state = allocated.copy(items = allocated.items + AssistantMessage(key, text, thinking, streaming = false, images = images))
  }

  // A failed request (bad key, rate limit, network) ends with an empty message: say so, or the chat just sits there.
  if (message.str("stopReason") == "error") {
    val raw = message.str("errorMessage")?.takeIf { it.isNotBlank() }
    val friendly = raw?.let { modelErrorMessage(it) ?: it } ?: "The model returned an error."
    state = state.withNotice(friendly, NoticeLevel.Error)
  }

  // Tool calls announced by the model, in case tool_execution_start was not seen (e.g. after a replay gap).
  for (block in blocks) {
    if (block.str("type") != "toolCall") continue
    val id = block.str("id") ?: continue
    state = state.upsertTool(id) { existing ->
      existing ?: ToolCall("t:$id", id, block.str("name") ?: "tool", summarize(block.obj("arguments")), ToolStatus.Running, null, null)
    }
  }
  return state
}

private fun ChatState.onToolStart(event: JsonObject): ChatState {
  val id = event.str("toolCallId") ?: return this
  return upsertTool(id) { existing ->
    (existing ?: ToolCall("t:$id", id, "tool", "", ToolStatus.Running, null, null)).copy(
      name = event.str("toolName") ?: existing?.name ?: "tool",
      args = summarize(event.obj("args")),
      status = ToolStatus.Running,
    )
  }
}

private fun ChatState.onToolEnd(event: JsonObject): ChatState {
  val id = event.str("toolCallId") ?: return this
  val resultBlocks = event.obj("result")?.blocks().orEmpty()
  val output = resultBlocks.joinText("text")
  val images = resultBlocks.images()
  return updateTool(id) {
    it.copy(
      status = if (event.bool("isError") == true) ToolStatus.Failed else ToolStatus.Done,
      output = output.ifEmpty { null } ?: it.output,
      durationMs = event.long("durationMs") ?: it.durationMs,
      images = images.ifEmpty { it.images },
    )
  }
}

private fun ChatState.onUiRequest(event: JsonObject): ChatState {
  return when (val method = event.str("method")) {
    "confirm", "select", "input", "editor" ->
      copy(
        approval =
          Approval(
            id = event.str("id") ?: return this,
            method = method,
            title = event.str("title") ?: "PiCode needs your input",
            message = event.str("message"),
            options = event["options"].stringList(),
            timeoutMs = event.long("timeout"),
          ),
      )
    "notify" ->
      when (event.str("notifyType")) {
        "error" -> withNotice(event.str("message") ?: return this, NoticeLevel.Error)
        // Warnings ("MCP servers need attention", install paths) and info toasts are editor chrome that only
        // the person at the PC can act on; they would just clutter a chat on the phone.
        else -> this
      }
    else -> this
  }
}

// ---- helpers ----

private fun ChatState.allocate(prefix: String): Pair<String, ChatState> = "$prefix${nextKey}" to copy(nextKey = nextKey + 1)

private fun ChatState.withNotice(text: String, level: NoticeLevel): ChatState {
  val (key, state) = allocate("n")
  return state.copy(items = state.items + Notice(key, text, level))
}

/** The run is over: nothing may keep animating, so a tool still "running" was cut short. */
private fun stopStreaming(item: ChatItem): ChatItem =
  when {
    item is AssistantMessage && item.streaming -> item.copy(streaming = false)
    item is ToolCall && item.status == ToolStatus.Running -> item.copy(status = ToolStatus.Failed)
    else -> item
  }

private fun ChatState.upsertTool(toolCallId: String, change: (ToolCall?) -> ToolCall): ChatState {
  val index = items.indexOfFirst { it is ToolCall && it.toolCallId == toolCallId }
  val items = items.toMutableList()
  if (index >= 0) items[index] = change(items[index] as ToolCall) else items.add(change(null))
  return copy(items = items)
}

private fun ChatState.updateTool(toolCallId: String, change: (ToolCall) -> ToolCall): ChatState {
  val index = items.indexOfFirst { it is ToolCall && it.toolCallId == toolCallId }
  if (index < 0) return this
  return copy(items = items.toMutableList().also { it[index] = change(it[index] as ToolCall) })
}

private fun summarize(args: JsonObject?): String {
  args ?: return ""
  for (key in listOf("command", "path", "file_path", "pattern", "query")) args.str(key)?.let { return it }
  return args.toString()
}

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

/** A pi message's `content` is either a plain string or an array of typed blocks. */
private fun JsonObject.blocks(): List<JsonObject> =
  when (val content = this["content"]) {
    is JsonArray -> content.filterIsInstance<JsonObject>()
    is JsonPrimitive -> if (content.isString && content.content.isNotEmpty()) listOf(JsonObject(mapOf("type" to JsonPrimitive("text"), "text" to content))) else emptyList()
    else -> emptyList()
  }

private fun List<JsonObject>.joinText(type: String, field: String = type): String =
  filter { it.str("type") == type }.joinToString("") { it.str(field) ?: "" }

/** Image blocks of a pi message: `{type:"image", data: base64, mimeType}`. */
private fun List<JsonObject>.images(): List<ChatImage> =
  mapNotNull { block ->
    if (block.str("type") != "image") return@mapNotNull null
    val data = block.str("data")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
    ChatImage(data, block.str("mimeType") ?: block.str("mime") ?: "image/jpeg")
  }
