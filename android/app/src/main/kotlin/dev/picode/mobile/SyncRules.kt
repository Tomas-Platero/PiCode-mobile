package dev.picode.mobile

import dev.picode.mobile.chat.Approval
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.chat.sessionStats
import dev.picode.mobile.sessions.Rename
import dev.picode.mobile.sessions.stillNeeded
import dev.picode.mobile.sessions.withRenames
import dev.picode.mobile.artifacts.friendlyError
import dev.picode.mobile.artifacts.withItems
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.modelErrorMessage
import dev.picode.mobile.chat.replaceWithHistory
import dev.picode.mobile.chat.scheduledMessageFromJson
import dev.picode.mobile.chat.withGapNotice
import dev.picode.mobile.connectors.IssuePrompt
import dev.picode.mobile.connectors.IssuesStatus
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.ServerMessage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * How the screen state follows what the bridge says. Pure, so every "what if the PC side
 * closes / restarts / forgets the session" case is unit-tested without a socket.
 */
fun UiState.applyServer(message: ServerMessage): UiState =
  when (message) {
    // Whatever failed for lack of a connection is asked again now, so its error is out of date.
    is ServerMessage.Authed ->
      copy(
        authed = true,
        bridgeStopped = false,
        linkLost = false,
        artifacts = artifacts.copy(error = null),
        memory = memory.copy(error = null),
        error = error.takeUnless { currentSession == null && it == "Not connected." },
      )
    is ServerMessage.Sessions -> {
      val needed = renames.stillNeeded(message.sessions)
      val running = message.sessions.filter { it.running && !it.exited }.map { it.sessionId }.toSet()
      copy(sessions = message.sessions.withRenames(needed), renames = needed, waiting = waiting.filterKeys { it in running })
    }
    is ServerMessage.SessionCreated ->
      copy(
        sessions = sessions.filterNot { it.sessionId == message.session.sessionId } + message.session,
        currentSession = message.session.sessionId,
        chat = ChatState(loadingHistory = resumeRequested),
        controls = Controls(),
        providerHint = null,
        pickingFolder = false,
        showNewSession = false,
        workspacesLoaded = false,
        openingWorkspaceId = null,
        resumeRequested = false,
        transcripts = resumeId?.let { transcripts + (message.session.sessionId to it) } ?: transcripts,
        resumeId = null,
        workspaceNotice = false,
      ).clearSessionExtras()
    is ServerMessage.HostActionResult -> {
      val hint = if (message.handled) ProviderHint.OpenedOnPc else ProviderHint.DoItOnPc
      when (message.action) {
        "open_providers" -> copy(providerHint = hint)
        "open_connectors" -> copy(connectors = connectors.copy(hint = hint))
        else -> this
      }
    }
    is ServerMessage.Connectors ->
      copy(connectors = connectors.copy(items = message.items, available = message.available, loading = false, unsupported = false, failed = false))
    is ServerMessage.Issues -> {
      val picker = issuePicker
      if (picker == null || message.id != picker.requestId) this
      else copy(issuePicker = picker.copy(loading = false, status = message.status, items = message.items, stale = message.stale))
    }
    is ServerMessage.Folders -> copy(folders = message.listing)
    is ServerMessage.History -> copy(history = message.items)
    is ServerMessage.Workspaces -> {
      val before = workspaces.firstOrNull { it.current }
      val after = message.workspaces.firstOrNull { it.current }
      val moved = workspacesLoaded && currentSession != null && before != null && after != null && before.id != after.id
      copy(workspaces = message.workspaces, workspacesLoaded = true, workspaceNotice = workspaceNotice || moved)
    }
    is ServerMessage.MobileSettings -> {
      // When PiCode turns voice off, anything being recorded or transcribed stops right away.
      val voiceOn = message.settings.voiceEnabled
      copy(
        mobileSettings = message.settings,
        voiceListening = if (voiceOn) voiceListening else false,
        voiceTranscribing = if (voiceOn) voiceTranscribing else false,
        voiceRequestId = if (voiceOn) voiceRequestId else null,
        voiceTranscript = if (voiceOn) voiceTranscript else null,
        voiceNotice = if (voiceOn) voiceNotice else null,
      )
    }
    is ServerMessage.SessionUpdated -> {
      val needed = renames.stillNeeded(listOf(message.session))
      val session = listOf(message.session).withRenames(needed).single()
      copy(
        renames = needed,
        waiting = if (session.running && !session.exited) waiting else waiting - session.sessionId,
        sessions = if (sessions.any { it.sessionId == session.sessionId }) {
          sessions.map { if (it.sessionId == session.sessionId) session else it }
        } else {
          sessions + session
        },
      )
    }
    is ServerMessage.SessionClosed -> {
      val wasOpen = currentSession == message.sessionId
      val closed = copy(
        waiting = waiting - message.sessionId,
        sessions = sessions.filterNot { it.sessionId == message.sessionId },
        currentSession = if (wasOpen) null else currentSession,
        chat = if (wasOpen) ChatState() else chat,
        error = if (wasOpen) "This session was closed." else error,
      )
      if (wasOpen) closed.clearSessionExtras() else closed
    }
    is ServerMessage.Attached -> {
      val updated = if (message.owner == null) sessions else sessions.map {
        if (it.sessionId == message.sessionId) it.copy(owner = message.owner) else it
      }
      copy(
        sessions = updated,
        chat = if (message.gap && message.sessionId == currentSession) chat.withGapNotice() else chat,
      )
    }
    is ServerMessage.Event ->
      if (message.sessionId == currentSession) {
        copy(chat = chat.apply(message.seq, message.event))
      } else {
        // Of a chat that is not open only one thing matters: whether it is waiting for an answer.
        val before = waiting[message.sessionId]
        val after = ChatState(approval = before).apply(1, message.event).approval
        when {
          after == before -> this
          after == null -> copy(waiting = waiting - message.sessionId)
          else -> copy(waiting = waiting + (message.sessionId to after))
        }
      }
    is ServerMessage.Transcript ->
      if (message.id == voiceRequestId) {
        val final = message.id.startsWith("transcribe:final:")
        copy(
          voiceTranscribing = if (final) false else voiceTranscribing,
          voiceRequestId = null,
          voiceTranscript = message.text,
          voiceTranscriptFinal = final,
          voiceNotice = null,
        )
      } else {
        this
      }
    is ServerMessage.ServerClosing -> copy(bridgeStopped = true)
    is ServerMessage.Artifacts -> copy(artifacts = artifacts.withItems(message.items))
    is ServerMessage.MemoryOverview -> copy(memory = memory.withSummary(message.summary))
    is ServerMessage.MemoryList -> copy(memory = memory.withList(message.project, message.query, message.available, message.items))
    is ServerMessage.MemoryOpened -> copy(memory = memory.opened(message.memory))
    is ServerMessage.Processes -> copy(performance = performance.withProcesses(message.items, message.available))
    is ServerMessage.Performance -> copy(performance = performance.plus(message.reading))
    is ServerMessage.Tasks ->
      if (message.sessionId == currentSession) copy(chat = chat.copy(tasks = chat.tasks.withSnapshot(message.running, message.finished))) else this
    is ServerMessage.TaskDetail -> {
      val detail = chat.taskDetail
      if (message.sessionId == currentSession && detail != null && detail.taskId == message.taskId) {
        copy(chat = chat.copy(taskDetail = detail.withAnswer(message.available, message.content)))
      } else this
    }
    is ServerMessage.ArtifactOpened ->
      if (artifacts.opening == message.file.id) copy(artifacts = artifacts.copy(opening = null, opened = message.file, error = null)) else this
    is ServerMessage.Error ->
      if (message.id?.startsWith("connectors:") == true) {
        // Asked for in the background: an older PiCode must not greet the person with an error.
        val unknown = message.message.startsWith("unknown message type")
        copy(connectors = connectors.copy(loading = false, unsupported = unknown, failed = !unknown))
      } else if (message.id == "open_connectors") {
        copy(connectors = connectors.copy(hint = ProviderHint.DoItOnPc))
      } else if (message.id?.startsWith("issues:") == true) {
        if (issuePicker?.requestId != message.id) this
        else copy(issuePicker = issuePicker.copy(loading = false, status = IssuesStatus.Failed, items = emptyList()))
      } else if (issuePrompt != null && message.id == issuePrompt.requestId) {
        issuePromptFailed(issuePrompt, friendlyError(message.message))
      } else if (message.id != null && message.id == voiceRequestId) {
        // A failed transcription belongs to the microphone button, not to the chat banner.
        // Interim sketches fail quietly; only the final answer is worth telling the person about.
        val final = message.id.startsWith("transcribe:final:")
        copy(
          voiceTranscribing = if (final) false else voiceTranscribing,
          voiceRequestId = null,
          voiceNotice = if (final) message.message else voiceNotice,
        )
      } else if (showNewSession && openingWorkspaceId != null) {
        copy(error = message.message, openingWorkspaceId = null)
      } else if (showMemory && (memory.opening != null || memory.loading)) {
        // A failed open or search belongs to the Memory screens; the list stays as it was.
        copy(memory = memory.copy(opening = null, loading = false, error = friendlyError(message.message)))
      } else if (artifacts.opening != null || artifacts.loading) {
        // A failed open or list belongs to the artifacts screens, which are the only ones waiting for it.
        copy(artifacts = artifacts.copy(opening = null, loading = false, error = friendlyError(message.message)))
      } else if (message.message == "unknown session" && currentSession != null) {
        // The bridge restarted (sessions live in its memory) or the session was closed elsewhere.
        copy(
          sessions = sessions.filterNot { it.sessionId == currentSession },
          currentSession = null,
          chat = ChatState(),
          error = "That session no longer exists on your PC. Start a new one.",
          pairing = false,
        ).clearSessionExtras()
      } else copy(error = message.message, pairing = false)
    is ServerMessage.Response -> {
      val response = message.response
      val data = response["data"] as? JsonObject
      val ok = (response["success"] as? JsonPrimitive)?.booleanOrNull != false
      val id = message.id
      val stored = if (ok && id == "state:${message.sessionId}") data?.str("sessionId") else null
      if (stored != null && transcripts[message.sessionId] != stored) {
        copy(transcripts = transcripts + (message.sessionId to stored)).applyServer(message)
      } else if (id == "rename:${message.sessionId}") {
        if (ok) this else renameRefused(message.sessionId, responseError(response))
      } else if (id == null || message.sessionId != currentSession) {
        this
      } else if (!ok) {
        val error = responseError(response)
        when (id) {
          "history:${message.sessionId}" -> copy(chat = chat.copy(loadingHistory = false))
          "enhance:${message.sessionId}" -> copy(enhancePending = false, error = error)
          issuePrompt?.requestId -> issuePromptFailed(issuePrompt!!, error)
          "plan:${message.sessionId}", "steer:${message.sessionId}", "unqueue:${message.sessionId}" -> copy(error = error)
          "model:${message.sessionId}" -> copy(error = modelErrorMessage(error) ?: error)
          "schedule:list:${message.sessionId}" -> copy(scheduled = scheduled.copy(loading = false, error = error))
          "schedule:add:${message.sessionId}" -> copy(scheduled = scheduled.copy(adding = false, error = error))
          "schedule:cancel:${message.sessionId}" -> copy(scheduled = scheduled.copy(cancelling = null, error = error))
          else -> this
        }
      } else {
        val messages = data?.get("messages") as? JsonArray
        when {
          id == "history:${message.sessionId}" && messages != null -> copy(chat = chat.replaceWithHistory(messages))
          id == issuePrompt?.requestId -> copy(issuePrompt = null)
          data == null -> this
          id == "state:${message.sessionId}" -> {
            val next = controls.withState(data)
            // Once a model shows up, the "connect a provider" hint has done its job.
            copy(controls = next, providerHint = if (next.noProvider) providerHint else null)
          }
          id == "stats:${message.sessionId}" -> copy(stats = sessionStats(data))
          id == "unqueue:${message.sessionId}" -> {
            val waiting = listOf("steering", "followUp").flatMap { key ->
              (data[key] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            }
            copy(
              chat = chat.copy(queued = emptyList()),
              enhancedDraft = if (waiting.isEmpty()) enhancedDraft
              else (listOfNotNull(takeBackOnto) + waiting).filter { it.isNotBlank() }.joinToString("\n\n"),
              takeBackOnto = null,
            )
          }
          id == "models:${message.sessionId}" -> copy(controls = controls.withModels(data))
          id == "levels:${message.sessionId}" -> copy(controls = controls.withLevels(data))
          id == "commands:${message.sessionId}" -> copy(controls = controls.withCommands(data))
          id == "model:${message.sessionId}" -> copy(controls = controls.withModelSet(data))
          id == "plan:${message.sessionId}" -> {
            val on = (data["on"] as? JsonPrimitive)?.booleanOrNull
            if (on == null) this else copy(sessions = sessions.map {
              if (it.sessionId == message.sessionId) it.copy(planMode = on) else it
            })
          }
          id == "enhance:${message.sessionId}" -> {
            val text = data.str("text")
            if (text.isNullOrEmpty()) copy(enhancePending = false) else copy(enhancePending = false, enhancedDraft = text)
          }
          id == "schedule:list:${message.sessionId}" -> {
            val items = (data["items"] as? JsonArray)
              ?.mapNotNull { (it as? JsonObject)?.let(::scheduledMessageFromJson) }
              ?: emptyList()
            copy(scheduled = scheduled.copy(items = items.sortedBy { it.at }, loading = false, error = null))
          }
          id == "schedule:add:${message.sessionId}" -> {
            val item = (data["item"] as? JsonObject)?.let(::scheduledMessageFromJson)
            if (item == null) copy(scheduled = scheduled.copy(adding = false))
            else copy(
              scheduled = scheduled.copy(
                items = (scheduled.items.filterNot { it.id == item.id } + item).sortedBy { it.at },
                adding = false,
                error = null,
                justAdded = item,
              ),
            )
          }
          id == "schedule:cancel:${message.sessionId}" -> {
            val cancelled = (data["cancelled"] as? JsonPrimitive)?.booleanOrNull == true
            val target = scheduled.cancelling
            if (cancelled) copy(scheduled = scheduled.copy(items = scheduled.items.filterNot { it.id == target }, cancelling = null, error = null))
            else copy(scheduled = scheduled.copy(cancelling = null, error = "Something went wrong."))
          }
          else -> this
        }
      }
    }
    is ServerMessage.Hello, is ServerMessage.Paired, is ServerMessage.Unknown -> this
  }

/**
 * The link changed. The PC sends nothing to the agent when the phone leaves while it is still reading the issues, so a
 * prompt still waiting for them goes back to the composer instead of being lost.
 */
fun UiState.withLink(link: LinkState): UiState {
  if (link is LinkState.Connected) return copy(link = link)
  val lost = linkLost || link is LinkState.Failed || (link is LinkState.Disconnected && authed)
  val offline = copy(link = link, authed = false, linkLost = lost)
  return issuePrompt?.let { offline.issuePromptFailed(it, "Not connected.") } ?: offline
}

/** Nothing was sent: the text, the issues and the files go back to the composer. */
/** Every running chat with a question for the person, and that question. */
fun UiState.questions(): Map<String, Approval> {
  val open = currentSession ?: return waiting
  return waiting - open + (chat.approval?.let { mapOf(open to it) } ?: emptyMap())
}

fun UiState.waitingSessions(): Set<String> = questions().keys

/** Running chats the phone follows while they are not open, to know when they ask something. PiCode's own chats never ask the phone. */
fun UiState.sessionsToWatch(): Set<String> =
  sessions.filter { it.running && !it.exited && it.sessionId != currentSession && it.owner != SessionOwner.Editor }.map { it.sessionId }.toSet()

/**
 * A chat PiCode holds on the PC is renamed by PiCode itself, which only newer versions do. They are
 * the same ones that answer how full its context is, so that answer tells them apart.
 */
fun UiState.canRenameOpenChat(): Boolean {
  val open = sessions.firstOrNull { it.sessionId == currentSession } ?: return false
  return open.owner != SessionOwner.Editor || stats != null
}

/** The open chat belongs to PiCode and just finished an answer. Those chats never say they settled, so this stands for it. */
fun UiState.endsTurnOnPc(event: ServerMessage.Event): Boolean {
  if (event.sessionId != currentSession || sessions.none { it.sessionId == currentSession && it.owner == SessionOwner.Editor }) return false
  val message = event.event["message"] as? JsonObject ?: return false
  return event.event.str("type") == "message_end" && message.str("role") == "assistant" && message.str("stopReason") != "toolUse"
}

/** Shows the new name at once; the PC may take a while to send it, or never do. */
fun UiState.renamed(sessionId: String, name: String): UiState {
  val session = sessions.firstOrNull { it.sessionId == sessionId } ?: return this
  val earlier = renames[sessionId]
  val from = if (earlier != null) earlier.from else session.name
  return copy(
    renames = renames + (sessionId to Rename(from, name)),
    sessions = sessions.map { if (it.sessionId == sessionId) it.copy(name = name) else it },
  )
}

private fun UiState.renameRefused(sessionId: String, reason: String): UiState {
  val rename = renames[sessionId] ?: return copy(error = reason)
  return copy(
    renames = renames - sessionId,
    sessions = sessions.map { if (it.sessionId == sessionId) it.copy(name = rename.from) else it },
    error = reason,
  )
}

private fun UiState.issuePromptFailed(prompt: IssuePrompt, reason: String): UiState =
  copy(issuePrompt = null, enhancedDraft = prompt.text, attachedIssues = prompt.issues, attachments = prompt.attachments, error = reason)

private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

private fun responseError(response: JsonObject): String =
  (response["error"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let(::friendlyError)
    ?: "Something went wrong."
