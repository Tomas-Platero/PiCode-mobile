package dev.picode.mobile.protocol

import dev.picode.mobile.artifacts.ArtifactKind
import dev.picode.mobile.tasks.PiTask
import dev.picode.mobile.tasks.TaskKind
import dev.picode.mobile.tasks.TaskState

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Bridge protocol v1 (see bridge/src/protocol.ts). pi records travel unmodified inside `event`/`response`. */
const val PROTOCOL_VERSION = 1

/** Who writes a conversation: the PiCode editor on the PC or the phone. Older bridges omit it. */
enum class SessionOwner { Editor, Phone }

data class SessionInfo(
  val sessionId: String,
  val cwd: String,
  val name: String?,
  val createdAt: Long,
  val lastSeq: Long,
  val exited: Boolean,
  /** True while the agent is working (agent_start..agent_settled). Older bridges omit it. */
  val running: Boolean = false,
  /** Epoch ms of the last pi event; 0 when unknown. */
  val lastActivity: Long = 0,
  /** Null when the bridge does not say; treat it like the phone's own session. */
  val owner: SessionOwner? = null,
  /** True while the session is in plan mode. Older bridges omit it. */
  val planMode: Boolean = false,
)

/** One image attached to a prompt; [data] is base64. */
data class PromptImage(val data: String, val mimeType: String) {
  override fun toString() = "PromptImage(mimeType=$mimeType, bytes=${data.length})"
}

/** One document attached to a prompt; [data] is base64. */
data class PromptFile(val name: String, val mime: String, val data: String) {
  override fun toString() = "PromptFile(name=$name, mime=$mime, bytes=${data.length})"
}

/** A stored pi conversation the phone may reopen (the bridge never sends file paths). */
data class HistoryItem(val id: String, val cwd: String, val title: String, val modified: Long)

/** A current or recent PiCode workspace (several folders) or project (one folder). */
/** Settings owned by PiCode's Remote Mobile panel; the phone shows/respects them. */
data class MobileSettings(
  val defaultModel: String? = null,
  val defaultThinking: String? = null,
  val defaultPlan: Boolean = false,
  val voiceEnabled: Boolean = true,
  val voiceLanguage: String? = null,
  val voiceInterim: Boolean = true,
) {
  /** True when the PC has pinned any default worth showing for new sessions. */
  val hasSessionDefaults: Boolean get() = defaultModel != null || defaultThinking != null || defaultPlan
}

data class MobileWorkspace(
  val id: String,
  val name: String,
  val kind: String,
  val folders: List<String>,
  val cwd: String,
  val current: Boolean,
)

data class FolderEntry(val path: String, val name: String)

/** [path] null = the allowed roots; [parent] null = go back to the roots. */
data class FolderListing(val path: String?, val parent: String?, val folders: List<FolderEntry>)

/** A file PiCode made in a session on the PC. The phone only ever refers to it by [id]. */
data class ArtifactItem(
  val id: String,
  val name: String,
  val kind: ArtifactKind,
  val size: Long,
  val createdAt: Long,
  val sessionTitle: String,
  val project: String,
)

/** An opened file. Never prints its bytes. */
class ArtifactFile(val id: String, val name: String, val mime: String, val size: Long, val data: ByteArray) {
  override fun toString() = "ArtifactFile(id=$id, name=$name, mime=$mime, size=$size)"
}

sealed interface ServerMessage {
  data class Hello(val protocol: Int) : ServerMessage

  data class Paired(val deviceId: String, val token: String) : ServerMessage {
    // The device token is the credential: never let it reach a log line.
    override fun toString() = "Paired(deviceId=$deviceId, token=<redacted>)"
  }

  data class Authed(val deviceId: String) : ServerMessage
  data class Sessions(val sessions: List<SessionInfo>) : ServerMessage
  data class SessionCreated(val session: SessionInfo) : ServerMessage
  data class Folders(val listing: FolderListing) : ServerMessage
  data class History(val items: List<HistoryItem>) : ServerMessage
  data class Workspaces(val current: String?, val workspaces: List<MobileWorkspace>) : ServerMessage
  data class MobileSettings(val settings: dev.picode.mobile.protocol.MobileSettings) : ServerMessage
  data class Attached(
    val sessionId: String,
    val lastSeq: Long,
    val oldestSeq: Long,
    val gap: Boolean,
    /** Absent from older bridges. */
    val owner: SessionOwner? = null,
  ) : ServerMessage
  data class Event(val sessionId: String, val seq: Long, val event: JsonObject) : ServerMessage
  data class Response(val sessionId: String, val id: String?, val response: JsonObject) : ServerMessage
  data class SessionClosed(val sessionId: String) : ServerMessage

  /** Answer to a host action: [handled] false means no PiCode window on the PC acted on it. */
  /** PiCode's connectors, asked for or pushed because one changed. */
  data class Connectors(val available: Boolean, val items: List<dev.picode.mobile.connectors.Connector>) : ServerMessage
  data class Issues(val id: String?, val status: dev.picode.mobile.connectors.IssuesStatus, val stale: Boolean, val items: List<dev.picode.mobile.connectors.Issue>) : ServerMessage
  data class HostActionResult(val action: String, val handled: Boolean) : ServerMessage
  data class SessionUpdated(val session: SessionInfo) : ServerMessage

  data class Artifacts(val project: String?, val items: List<ArtifactItem>) : ServerMessage
  data class ArtifactOpened(val file: ArtifactFile) : ServerMessage
  data class MemoryOverview(val summary: dev.picode.mobile.memory.MemorySummary) : ServerMessage
  data class MemoryList(val project: String?, val query: String?, val available: Boolean, val items: List<dev.picode.mobile.memory.MemoryItem>) : ServerMessage
  data class MemoryOpened(val memory: dev.picode.mobile.memory.MemoryDetail) : ServerMessage
  data class Processes(val at: Long, val available: Boolean, val items: List<dev.picode.mobile.performance.ProcessInfo>) : ServerMessage
  data class Performance(val reading: dev.picode.mobile.performance.Reading) : ServerMessage
  data class Tasks(val sessionId: String, val running: List<PiTask>, val finished: List<PiTask>) : ServerMessage

  /** Live output or transcript of one task, answered when its detail view polls for it. */
  data class TaskDetail(val sessionId: String, val taskId: String, val available: Boolean, val content: String) : ServerMessage

  /** Answer to a `transcribe` frame: the model's text, punctuation included. */
  data class Transcript(val id: String, val text: String, val language: String?) : ServerMessage

  /** The bridge is stopping on purpose; the socket closes right after. */
  data object ServerClosing : ServerMessage
  data class Error(val id: String?, val message: String) : ServerMessage

  /** A well-formed message of a type this app version does not know. */
  data class Unknown(val type: String) : ServerMessage
}

private val json = Json { ignoreUnknownKeys = true }

private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
private fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.longOrNull
private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull

private fun JsonObject.owner(): SessionOwner? =
  when (string("owner")) {
    "editor" -> SessionOwner.Editor
    "phone" -> SessionOwner.Phone
    else -> null
  }

private fun JsonObject.toMobileWorkspace(): MobileWorkspace? =
  MobileWorkspace(
    id = string("id") ?: return null,
    name = string("name") ?: return null,
    kind = string("kind") ?: "project",
    folders = (this["folders"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
    cwd = string("cwd") ?: return null,
    current = bool("current") ?: false,
  )

private fun JsonObject.toSessionInfo(): SessionInfo? =
  SessionInfo(
    sessionId = string("sessionId") ?: return null,
    cwd = string("cwd") ?: return null,
    name = string("name"),
    createdAt = long("createdAt") ?: 0L,
    lastSeq = long("lastSeq") ?: 0L,
    exited = bool("exited") ?: false,
    running = bool("running") ?: false,
    lastActivity = long("lastActivity") ?: 0L,
    owner = owner(),
    planMode = bool("planMode") ?: false,
  )

private fun JsonObject.toMemoryItem(): dev.picode.mobile.memory.MemoryItem? =
  dev.picode.mobile.memory.MemoryItem(
    id = long("id") ?: return null,
    title = string("title") ?: return null,
    kind = string("kind") ?: "",
    project = string("project") ?: "",
    updatedAt = long("updatedAt") ?: 0L,
    preview = string("preview"),
  )

private fun JsonObject.toMemorySummary(): dev.picode.mobile.memory.MemorySummary? =
  when (string("state")) {
    "stopped" -> dev.picode.mobile.memory.MemorySummary(false, 0, emptyList())
    "ready" -> dev.picode.mobile.memory.MemorySummary(
      true,
      (long("total") ?: return null).toInt(),
      (this["projects"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull {
        val p = it as? JsonObject ?: return@mapNotNull null
        dev.picode.mobile.memory.MemoryProject(p.string("name") ?: return@mapNotNull null, (p.long("memories") ?: 0L).toInt())
      } ?: return null,
    )
    else -> null
  }

private fun JsonObject.toPiTask(): PiTask? =
  PiTask(
    id = string("id") ?: return null,
    kind = TaskKind.fromWire(string("kind")),
    state = TaskState.fromWire(string("state")),
    title = string("title") ?: return null,
    activity = string("activity") ?: "",
    startedAt = long("startedAt") ?: 0L,
    endedAt = long("endedAt") ?: 0L,
  )

private fun JsonObject.toMemoryDetail(): dev.picode.mobile.memory.MemoryDetail? =
  dev.picode.mobile.memory.MemoryDetail(
    id = long("id") ?: return null,
    title = string("title") ?: return null,
    kind = string("kind") ?: "",
    project = string("project") ?: "",
    updatedAt = long("updatedAt") ?: 0L,
    createdAt = long("createdAt") ?: 0L,
    content = string("content") ?: return null,
    truncated = bool("truncated") ?: false,
  )

private fun JsonObject.toConnector(): dev.picode.mobile.connectors.Connector? =
  dev.picode.mobile.connectors.Connector(
    id = string("id") ?: return null,
    name = string("name") ?: return null,
    kind = if (string("kind") == "issues") dev.picode.mobile.connectors.ConnectorKind.Issues else dev.picode.mobile.connectors.ConnectorKind.App,
    state = dev.picode.mobile.connectors.ConnectorStatus.fromWire(string("state")),
    brand = string("brand"),
    toolPrefixes = (this["toolPrefixes"] as? kotlinx.serialization.json.JsonArray).orEmpty().mapNotNull { p -> (p as? JsonPrimitive)?.takeIf { it.isString }?.content?.ifEmpty { null } },
  )

private fun JsonObject.toIssue(source: dev.picode.mobile.connectors.IssueSource): dev.picode.mobile.connectors.Issue? =
  dev.picode.mobile.connectors.Issue(
    source = source,
    key = string("key") ?: return null,
    title = string("title") ?: return null,
    project = string("project") ?: "",
    updatedAt = string("updatedAt")?.let { text -> runCatching { java.time.OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull() },
    labels = (this["labels"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
    external = bool("external") ?: false,
  )

private fun JsonObject.toProcessInfo(): dev.picode.mobile.performance.ProcessInfo? =
  dev.picode.mobile.performance.ProcessInfo(
    pid = long("pid") ?: return null,
    kind = dev.picode.mobile.performance.ProcessKind.fromWire(string("kind")),
    label = string("label") ?: "Program",
    cpu = ((this["cpu"] as? JsonPrimitive)?.doubleOrNull ?: 0.0).coerceIn(0.0, 100.0),
    memory = (long("memory") ?: 0L).coerceAtLeast(0L),
    brand = string("brand"),
    detail = string("detail"),
  )

private fun JsonObject.toReading(): dev.picode.mobile.performance.Reading? {
  val memory = this["memory"] as? JsonObject ?: return null
  val total = memory.long("total") ?: return null
  val used = memory.long("used") ?: return null
  if (total <= 0 || used < 0 || used > total) return null
  val cpu = (this["cpuPercent"] as? JsonPrimitive)?.doubleOrNull ?: return null
  val picode = this["picode"] as? JsonObject
  return dev.picode.mobile.performance.Reading(
    at = long("at") ?: return null,
    cpuPercent = cpu.coerceIn(0.0, 100.0),
    cores = (long("cores") ?: return null).toInt().coerceAtLeast(1),
    memoryTotal = total,
    memoryUsed = used,
    picodeMemory = picode?.long("memory"),
    picodeProcesses = picode?.long("processes")?.toInt(),
    uptimeSec = long("uptimeSec") ?: 0L,
  )
}

private fun JsonObject.toArtifactItem(): ArtifactItem? =
  ArtifactItem(
    id = string("id")?.takeIf { it.length == 24 } ?: return null,
    name = string("name") ?: return null,
    kind = ArtifactKind.fromWire(string("kind")),
    size = long("size") ?: 0L,
    createdAt = long("createdAt") ?: 0L,
    sessionTitle = string("sessionTitle") ?: "",
    project = string("project") ?: "",
  )

/** Parse one text frame from the bridge. Returns null when it is not a valid protocol message. */
fun parseServerMessage(text: String): ServerMessage? {
  val root: JsonObject =
    try {
      json.parseToJsonElement(text).jsonObject
    } catch (_: Exception) {
      return null
    }
  val type = root.string("type") ?: return null
  return when (type) {
    "hello" -> ServerMessage.Hello(root.long("protocol")?.toInt() ?: return null)
    "paired" -> ServerMessage.Paired(root.string("deviceId") ?: return null, root.string("token") ?: return null)
    "authed" -> ServerMessage.Authed(root.string("deviceId") ?: return null)
    "sessions" ->
      ServerMessage.Sessions(
        (root["sessions"] as? kotlinx.serialization.json.JsonArray)
          ?.mapNotNull { (it as? JsonObject)?.toSessionInfo() }
          ?: return null,
      )
    "session_created" -> ServerMessage.SessionCreated((root["session"] as? JsonObject)?.toSessionInfo() ?: return null)
    "folders" ->
      ServerMessage.Folders(
        FolderListing(
          path = root.string("path"),
          parent = root.string("parent"),
          folders = (root["folders"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { entry ->
            (entry as? JsonObject)?.let { FolderEntry(it.string("path") ?: return@let null, it.string("name") ?: return@let null) }
          } ?: return null,
        ),
      )
    "history" ->
      ServerMessage.History(
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { entry ->
          (entry as? JsonObject)?.let {
            HistoryItem(it.string("id") ?: return@let null, it.string("cwd") ?: return@let null, it.string("title") ?: return@let null, it.long("modified") ?: (it["modified"] as? JsonPrimitive)?.doubleOrNull?.toLong() ?: 0L)
          }
        } ?: return null,
      )
    "workspaces" ->
      ServerMessage.Workspaces(
        root.string("current"),
        (root["workspaces"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toMobileWorkspace() } ?: return null,
      )
    "mobile_settings" -> {
      val settings = root["settings"] as? JsonObject
      ServerMessage.MobileSettings(
        MobileSettings(
          defaultModel = settings?.string("defaultModel")?.takeIf { it.isNotBlank() },
          defaultThinking = settings?.string("defaultThinking")?.takeIf { it.isNotBlank() },
          defaultPlan = settings?.bool("defaultPlan") ?: false,
          voiceEnabled = settings?.bool("voiceEnabled") ?: true,
          voiceLanguage = settings?.string("voiceLanguage")?.takeIf { it.isNotBlank() },
          voiceInterim = settings?.bool("voiceInterim") ?: true,
        ),
      )
    }
    "attached" ->
      ServerMessage.Attached(
        root.string("sessionId") ?: return null,
        root.long("lastSeq") ?: return null,
        root.long("oldestSeq") ?: return null,
        root.bool("gap") ?: false,
        root.owner(),
      )
    "event" ->
      ServerMessage.Event(
        root.string("sessionId") ?: return null,
        root.long("seq") ?: return null,
        root["event"] as? JsonObject ?: return null,
      )
    "response" ->
      ServerMessage.Response(
        root.string("sessionId") ?: return null,
        root.string("id"),
        root["response"] as? JsonObject ?: return null,
      )
    "connectors" ->
      ServerMessage.Connectors(
        root.bool("available") ?: true,
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toConnector() } ?: return null,
      )
    "issues" -> {
      val source = dev.picode.mobile.connectors.IssueSource.fromWire(root.string("source")) ?: return null
      ServerMessage.Issues(
        root.string("id"),
        dev.picode.mobile.connectors.IssuesStatus.fromWire(root.string("state")),
        root.bool("stale") ?: false,
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toIssue(source) } ?: emptyList(),
      )
    }
    "host_action_result" -> ServerMessage.HostActionResult(root.string("action") ?: return null, (root["handled"] as? JsonPrimitive)?.booleanOrNull ?: false)
    "session_closed" -> ServerMessage.SessionClosed(root.string("sessionId") ?: return null)
    "session_updated" -> ServerMessage.SessionUpdated((root["session"] as? JsonObject)?.toSessionInfo() ?: return null)
    "artifacts" ->
      ServerMessage.Artifacts(
        root.string("project"),
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toArtifactItem() } ?: return null,
      )
    "artifact" -> {
      val data = try { java.util.Base64.getDecoder().decode((root.string("data") ?: return null).filterNot { it.isWhitespace() }) } catch (_: IllegalArgumentException) { null }
      val id = root.string("id")
      if (data == null || id == null) ServerMessage.Error(null, "that file could not be read")
      else ServerMessage.ArtifactOpened(ArtifactFile(id, root.string("name") ?: "file", root.string("mime") ?: "application/octet-stream", data.size.toLong(), data))
    }
    "memory" -> ServerMessage.MemoryOverview(root.toMemorySummary() ?: return null)
    "memories" ->
      ServerMessage.MemoryList(
        root.string("project"),
        root.string("query"),
        root.bool("available") ?: true,
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toMemoryItem() } ?: return null,
      )
    "memory_item" -> ServerMessage.MemoryOpened(root.toMemoryDetail() ?: return null)
    "processes" ->
      ServerMessage.Processes(
        root.long("at") ?: 0L,
        root.bool("available") ?: true,
        (root["items"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toProcessInfo() } ?: return null,
      )
    "performance" -> ServerMessage.Performance(root.toReading() ?: return null)
    "tasks" ->
      ServerMessage.Tasks(
        root.string("sessionId") ?: return null,
        (root["running"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toPiTask() } ?: return null,
        (root["finished"] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonObject)?.toPiTask() } ?: return null,
      )
    "task_detail" ->
      ServerMessage.TaskDetail(
        root.string("sessionId") ?: return null,
        root.string("taskId") ?: return null,
        (root["available"] as? JsonPrimitive)?.booleanOrNull == true,
        root.string("content") ?: "",
      )
    "transcript" -> ServerMessage.Transcript(root.string("id") ?: return null, root.string("text") ?: return null, root.string("language"))
    "server_closing" -> ServerMessage.ServerClosing
    "error" -> ServerMessage.Error(root.string("id"), root.string("message") ?: "unknown error")
    else -> ServerMessage.Unknown(type)
  }
}

/** When a message sent during a run should reach the agent. Without it pi refuses the prompt. */
enum class WhileBusy(val wire: String) {
  /** Before its next step. */
  Now("steer"),
  /** Once it has finished what it is doing. */
  Later("followUp"),
}

/** Builders for the frames the app sends. */
object ClientMessages {
  private fun frame(block: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): String =
    buildJsonObject(block).toString()

  fun pair(code: String, deviceName: String) = frame {
    put("type", "pair"); put("code", code); put("deviceName", deviceName)
  }

  fun auth(deviceId: String, token: String) = frame {
    put("type", "auth"); put("deviceId", deviceId); put("token", token)
  }

  fun listSessions() = frame { put("type", "list_sessions") }

  fun listFolders(path: String? = null) = frame {
    put("type", "list_folders")
    if (path != null) put("path", path)
  }

  /** Ask PiCode on the PC to open its provider settings (a closed list of host actions; never a command). */
  fun openProviders() = frame { put("type", "host_action"); put("action", "open_providers") }

  /** Same closed list: open the Connectors page. The id tells a refusal from an older PiCode apart from other errors. */
  fun openConnectors() = frame { put("type", "host_action"); put("id", "open_connectors"); put("action", "open_connectors") }

  /** PiCode's connectors and their state, read only. */
  fun getConnectors(id: String) = frame { put("type", "get_connectors"); put("id", id) }

  /** Issues to choose from; [sessionId] narrows GitHub to the repository of that chat's folder. */
  fun listIssues(id: String, source: dev.picode.mobile.connectors.IssueSource, sessionId: String?) = frame {
    put("type", "list_issues"); put("id", id); put("source", source.wire)
    if (sessionId != null) put("sessionId", sessionId)
  }

  /** Send one recorded voice clip (WAV bytes) to the PC for transcription; [interim] asks for a fast sketch model. */
  fun transcribe(
    id: String,
    audio: ByteArray,
    mime: String = "audio/wav",
    language: String? = null,
    interim: Boolean = false,
  ) = frame {
    put("type", "transcribe")
    put("id", id)
    put("mime", mime)
    if (language != null) put("language", language)
    if (interim) put("interim", true)
    put("audio", java.util.Base64.getEncoder().encodeToString(audio))
  }

  fun listHistory() = frame { put("type", "list_history") }

  /** Current and recent PiCode workspaces/projects the phone may start sessions in. */
  fun listWorkspaces() = frame { put("type", "list_workspaces") }

  /** Shared settings owned by PiCode's Remote Mobile panel (defaults and voice switches). */
  fun getMobileSettings() = frame { put("type", "get_mobile_settings") }

  /** The files PiCode made in sessions, optionally of one allowed folder. */
  fun listArtifacts(project: String? = null) = frame {
    put("type", "list_artifacts")
    if (project != null) put("project", project)
  }

  /** What PiCode remembers, read only: the overview, a project's latest or a search, and one memory by id. */
  fun getMemory() = frame { put("type", "get_memory") }

  fun listMemories(project: String? = null, query: String? = null) = frame {
    put("type", "list_memories")
    if (project != null) put("project", project)
    if (query != null) put("query", query)
  }

  fun getMemoryItem(id: Long) = frame { put("type", "get_memory_item"); put("id", id) }

  /** The programs PiCode's editor started, read only; no fields. */
  fun getProcesses() = frame { put("type", "get_processes") }

  /** One reading of the PC's load and memory; no fields. */
  fun getPerformance() = frame { put("type", "get_performance") }

  /** What PiCode is running in one conversation (tasks and agents), read only. */
  fun getTasks(sessionId: String) = frame { put("type", "get_tasks"); put("sessionId", sessionId) }

  /** One task's live output or transcript, for the detail view. Read only. */
  fun getTaskDetail(sessionId: String, taskId: String) = frame { put("type", "get_task_detail"); put("sessionId", sessionId); put("taskId", taskId) }

  /** The phone never sends a path, only the id the list gave it. */
  fun getArtifact(id: String) = frame { put("type", "get_artifact"); put("id", id) }

  fun createSession(cwd: String? = null, name: String? = null, resumeId: String? = null, workspaceId: String? = null) = frame {
    put("type", "create_session")
    if (cwd != null) put("cwd", cwd)
    if (name != null) put("name", name)
    if (resumeId != null) put("resumeId", resumeId)
    if (workspaceId != null) put("workspaceId", workspaceId)
  }

  fun attach(sessionId: String, since: Long = 0) = frame {
    put("type", "attach"); put("sessionId", sessionId); put("since", since)
  }

  fun detach(sessionId: String) = frame { put("type", "detach"); put("sessionId", sessionId) }

  fun closeSession(sessionId: String) = frame { put("type", "close_session"); put("sessionId", sessionId) }

  fun command(sessionId: String, command: JsonObject, id: String? = null) = frame {
    put("type", "command"); put("sessionId", sessionId)
    if (id != null) put("id", id)
    put("command", command)
  }

  fun prompt(
    sessionId: String,
    message: String,
    id: String? = null,
    images: List<PromptImage> = emptyList(),
    attachments: List<PromptFile> = emptyList(),
    issues: List<dev.picode.mobile.connectors.Issue> = emptyList(),
    whileBusy: WhileBusy? = null,
  ) = promptCommand("prompt", sessionId, message, id, images, attachments, issues, whileBusy)

  fun steer(
    sessionId: String,
    message: String,
    id: String? = null,
    images: List<PromptImage> = emptyList(),
    attachments: List<PromptFile> = emptyList(),
  ) = promptCommand("steer", sessionId, message, id, images, attachments)

  fun followUp(
    sessionId: String,
    message: String,
    id: String? = null,
    images: List<PromptImage> = emptyList(),
    attachments: List<PromptFile> = emptyList(),
  ) = promptCommand("follow_up", sessionId, message, id, images, attachments)

  private fun promptCommand(
    type: String,
    sessionId: String,
    message: String,
    id: String?,
    images: List<PromptImage>,
    attachments: List<PromptFile>,
    issues: List<dev.picode.mobile.connectors.Issue> = emptyList(),
    whileBusy: WhileBusy? = null,
  ) = command(
    sessionId,
    buildJsonObject {
      put("type", type)
      put("message", message)
      if (whileBusy != null) put("streamingBehavior", whileBusy.wire)
      if (images.isNotEmpty()) {
        put("images", kotlinx.serialization.json.buildJsonArray {
          images.forEach { image ->
            add(buildJsonObject {
              put("type", "image")
              put("data", image.data)
              put("mimeType", image.mimeType)
            })
          }
        })
      }
      if (issues.isNotEmpty()) {
        put("issues", kotlinx.serialization.json.buildJsonArray {
          issues.forEach { issue -> add(buildJsonObject { put("source", issue.source.wire); put("key", issue.key) }) }
        })
      }
      if (attachments.isNotEmpty()) {
        put("attachments", kotlinx.serialization.json.buildJsonArray {
          attachments.forEach { file ->
            add(buildJsonObject {
              put("name", file.name)
              put("mime", file.mime)
              put("data", file.data)
            })
          }
        })
      }
    },
    id,
  )

  fun planMode(sessionId: String, on: Boolean, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "plan_mode"); put("on", on) }, id)

  fun enhance(sessionId: String, draft: String, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "enhance"); put("draft", draft) }, id)

  fun scheduleMessage(sessionId: String, message: String, at: Long, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "schedule_message"); put("message", message); put("at", at) }, id)

  fun listScheduled(sessionId: String, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "list_scheduled") }, id)

  fun cancelScheduled(sessionId: String, itemId: String, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "cancel_scheduled"); put("id", itemId) }, id)

  fun abort(sessionId: String, id: String? = null) =
    command(sessionId, buildJsonObject { put("type", "abort") }, id)

  fun uiResponse(sessionId: String, requestId: String, confirmed: Boolean? = null, value: JsonElement? = null, cancelled: Boolean? = null) =
    frame {
      put("type", "ui_response"); put("sessionId", sessionId)
      put("response", buildJsonObject {
        put("id", requestId)
        if (confirmed != null) put("confirmed", confirmed)
        if (value != null) put("value", value)
        if (cancelled != null) put("cancelled", cancelled)
      })
    }
}

/** Strings of a JSON array, ignoring non-string entries; empty when the element is not an array. */
internal fun JsonElement?.stringList(): List<String> =
  (this as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()
