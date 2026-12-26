package dev.picode.mobile.connectors

import dev.picode.mobile.ProviderHint
import dev.picode.mobile.chat.PendingAttachment

/** An app the agent can use, or a Pro connection that brings issues into the chat. */
enum class ConnectorKind { App, Issues }

enum class ConnectorStatus {
  Connected, SignedOut, Unavailable;

  companion object {
    fun fromWire(value: String?): ConnectorStatus = when (value) {
      "connected" -> Connected
      "signedOut" -> SignedOut
      else -> Unavailable
    }
  }
}

/** One connector of PiCode's Connectors page. Read only: installing and signing in happen on the PC. */
data class Connector(
  val id: String,
  val name: String,
  val kind: ConnectorKind,
  val state: ConnectorStatus,
  val brand: String? = null,
  /** How the names of this connector's tools start, e.g. `mcp__sentry__`: one for each server the app brings. */
  val toolPrefixes: List<String> = emptyList(),
)

/** What the phone knows about the PC's connectors; it belongs to the PC, not to one chat. */
data class ConnectorsState(
  val items: List<Connector>? = null,
  val loading: Boolean = false,
  /** False when the bridge runs without a PiCode window that could tell. */
  val available: Boolean = true,
  /** This PiCode is older than connectors on the phone. */
  val unsupported: Boolean = false,
  val failed: Boolean = false,
  /** What came of asking the PC to open its Connectors page. */
  val hint: ProviderHint? = null,
) {
  val connected: Int get() = items.orEmpty().count { it.state == ConnectorStatus.Connected }

  /** Where issues can be picked from, connected or not: the sheet explains what is missing. */
  val issueSources: List<IssueSource>
    get() = items.orEmpty().filter { it.kind == ConnectorKind.Issues }.mapNotNull { IssueSource.fromWire(it.id) }
}

fun sorted(items: List<Connector>): List<Connector> = items.sortedWith(compareBy({ it.state.ordinal }, { it.name.lowercase() }))

// ---- tool names ----

/** A connector's tool as a person would say it: "Sentry", "search issues". */
data class ConnectorTool(val connector: String, val action: String)

private const val PI_PREFIX = "mcp__"
private const val EDITOR_PREFIX = "mcp_"
private val CAMEL = Regex("([a-z0-9])([A-Z])")
private val SEPARATORS = Regex("[_.\\-\\s]+")

private fun words(text: String) = text.replace(CAMEL, "$1 $2").replace(SEPARATORS, " ").trim().lowercase()
private fun title(text: String) = words(text).replaceFirstChar { it.uppercase() }
private fun slug(text: String) = text.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

/**
 * Reads a connector tool's name, or null when the tool is not a connector's. pi's own servers, which include the apps
 * installed from Connectors, are spelled `mcp__server__tool`; servers the editor itself runs are `mcp_server_tool`. The
 * prefixes the PC reported in [known] come first: they give the app's real name, also when it brings several servers.
 */
fun connectorTool(name: String, known: List<Connector> = emptyList()): ConnectorTool? {
  if (!name.startsWith(EDITOR_PREFIX)) return null
  known.flatMap { app -> app.toolPrefixes.map { app to it } }
    .filter { (_, prefix) -> name.startsWith(prefix) }
    .maxByOrNull { (_, prefix) -> prefix.length }
    ?.let { (app, prefix) -> return ConnectorTool(app.name, words(name.removePrefix(prefix)).ifEmpty { return null }) }
  if (name.startsWith(PI_PREFIX)) {
    val rest = name.removePrefix(PI_PREFIX)
    val end = rest.indexOf("__")
    if (end <= 0) return null
    val server = rest.substring(0, end)
    val action = words(rest.substring(end + 2)).ifEmpty { return null }
    val listed = known.firstOrNull { slug(it.id) == slug(server) || slug(it.name) == slug(server) }
    return ConnectorTool(listed?.name ?: title(server), action)
  }
  val rest = name.removePrefix(EDITOR_PREFIX)
  val end = rest.indexOf('_')
  if (end <= 0) return null
  return ConnectorTool(title(rest.substring(0, end)), words(rest.substring(end + 1)).ifEmpty { return null })
}

// ---- issues ----

enum class IssueSource(val wire: String, val label: String) {
  Github("github", "GitHub"),
  Jira("jira", "Jira");

  companion object {
    fun fromWire(value: String?): IssueSource? = entries.firstOrNull { it.wire == value }
  }
}

/** One issue to choose from. Its text never comes to the phone: the PC adds it to the prompt, marked as untrusted. */
data class Issue(
  val source: IssueSource,
  /** `owner/repo#12` or `PROJ-12`. */
  val key: String,
  val title: String,
  val project: String,
  val updatedAt: Long?,
  val labels: List<String>,
  /** Written by somebody outside the team. */
  val external: Boolean,
)

enum class IssuesStatus {
  Ok, NotConnected, Reconnect, Offline, RateLimited, NotPro, NoAccess, NoRepository, NoWindow, Failed;

  /** Something to fix in PiCode on the PC, not by trying again. */
  val fixedOnPc: Boolean get() = this == NotConnected || this == Reconnect || this == NotPro || this == NoAccess

  companion object {
    fun fromWire(value: String?): IssuesStatus = when (value) {
      "ok" -> Ok
      "notConnected" -> NotConnected
      "reconnect" -> Reconnect
      "offline" -> Offline
      "rateLimited" -> RateLimited
      "notPro" -> NotPro
      "notInstalled", "notVisible" -> NoAccess
      "noRepository" -> NoRepository
      "noWindow" -> NoWindow
      else -> Failed
    }
  }
}

/** The "Attach issue" sheet. Only the answer to [requestId] fills it. */
data class IssuePicker(
  val source: IssueSource,
  val requestId: String,
  val loading: Boolean = true,
  val status: IssuesStatus = IssuesStatus.Ok,
  val items: List<Issue> = emptyList(),
  /** The PC could not read the list again and sent the last one it had. */
  val stale: Boolean = false,
)

/** A prompt on its way with issues: the PC may fail to read one, and then all of it returns to the composer. */
data class IssuePrompt(val requestId: String, val text: String, val issues: List<Issue>, val attachments: List<PendingAttachment>)

const val MAX_ISSUES = 3

/** Tapping a chosen issue again takes it off; past the limit nothing is added. */
fun toggled(chosen: List<Issue>, issue: Issue): List<Issue> = when {
  chosen.any { it.source == issue.source && it.key == issue.key } -> chosen.filterNot { it.source == issue.source && it.key == issue.key }
  chosen.size >= MAX_ISSUES -> chosen
  else -> chosen + issue
}

fun matching(items: List<Issue>, query: String): List<Issue> {
  val q = query.trim()
  if (q.isEmpty()) return items
  return items.filter { i -> i.key.contains(q, true) || i.title.contains(q, true) || i.labels.any { it.contains(q, true) } }
}
