package dev.picode.mobile.launcher

import dev.picode.mobile.UiState
import dev.picode.mobile.notifications.sessionLabel
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.questions
import dev.picode.mobile.sessions.isPinned
import dev.picode.mobile.ui.sessions.repoOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

enum class WidgetStatus { Idle, Working, Waiting }

/** One chat on the home screen. [stored] is the conversation to reopen once the running chat is gone. */
@Serializable
data class WidgetChat(
  val id: String,
  val stored: String? = null,
  val title: String,
  val project: String,
  /** Last activity (epoch ms); 0 while it works, when it would change all the time. */
  val at: Long = 0,
  val status: WidgetStatus = WidgetStatus.Idle,
)

/** All the home screen knows. The widgets draw this and never ask the app, which may not be running. */
@Serializable
data class WidgetSnapshot(
  val paired: Boolean = false,
  val locked: Boolean = false,
  val chats: List<WidgetChat> = emptyList(),
  val last: WidgetChat? = null,
  val working: Int = 0,
  val waiting: Int = 0,
  /** When the PC last confirmed this (epoch ms). */
  val updatedAt: Long = 0,
) {
  /** Whether "working" and "waiting" may still be shown as true. */
  fun isFresh(now: Long): Boolean = now - updatedAt in -CLOCK_SLACK_MS until FRESH_MS
}

const val MAX_WIDGET_CHATS = 8

/** How long a state counts as current after the PC confirmed it. */
const val FRESH_MS = 10 * 60_000L

private const val CLOCK_SLACK_MS = 60_000L

/** Heights of widget_sessions.xml and widget_row.xml, in dp. */
private const val LIST_CHROME_DP = 72
private const val ROW_DP = 52

/** Sizes of widget_shortcut.xml, widget_session_tall.xml and widget_status.xml, in dp. */
private const val SHORTCUTS_PADDING_DP = 12
private const val SHORTCUT_DP = 44
private const val LABELLED_SHORTCUT_DP = 64
private const val STACKED_SESSION_DP = 110
private const val FULL_STATUS_DP = 124

fun rowsFor(heightDp: Int): Int = ((heightDp - LIST_CHROME_DP) / ROW_DP).coerceIn(1, MAX_WIDGET_CHATS)

/** How the shortcuts are laid out; the first ones win when not all fit. */
data class ShortcutGrid(val columns: Int, val rows: Int, val labels: Boolean)

/** One row, a square or a column, as the widget's shape allows. A size of 0 is one the launcher has not told. */
fun shortcutGrid(widthDp: Int, heightDp: Int): ShortcutGrid {
  if (widthDp <= 0 || heightDp <= 0) return ShortcutGrid(4, 1, labels = true)
  val across = ((widthDp - SHORTCUTS_PADDING_DP) / SHORTCUT_DP).coerceIn(1, 4)
  val down = ((heightDp - SHORTCUTS_PADDING_DP) / LABELLED_SHORTCUT_DP).coerceIn(1, 4)
  val columns = if (across > 1 && down > 1) 2 else across
  val rows = if (across > 1) minOf(down, 2) else down
  return ShortcutGrid(columns, rows, labels = (heightDp - SHORTCUTS_PADDING_DP) / rows >= LABELLED_SHORTCUT_DP)
}

/** Whether the last session has height for its name on several lines under the mark. */
fun stacksLastSession(heightDp: Int): Boolean = heightDp >= STACKED_SESSION_DP

/** Whether the status has no height for its heading and two lines. */
fun statusInOneLine(heightDp: Int): Boolean = heightDp in 1 until FULL_STATUS_DP

/** [lastSession] is the chat opened last; once it is gone, what [previous] knew about it stays. */
fun UiState.widgetSnapshot(lastSession: String?, previous: WidgetSnapshot, now: Long): WidgetSnapshot {
  if (appLock) {
    // The button back to the last chat still works, without saying which one it is.
    val last = lastSession?.let { WidgetChat(id = it, stored = transcripts[it], title = "", project = "") }
    return WidgetSnapshot(paired = bridge != null, locked = true, last = last, updatedAt = now)
  }
  val live = sessions.filterNot { it.exited }
  // The app only learns which conversation a chat writes once it is opened; what it learnt before a restart still holds.
  val transcripts = (previous.chats + listOfNotNull(previous.last)).mapNotNull { chat -> chat.stored?.let { chat.id to it } }.toMap() + transcripts
  val asking = questions().keys
  fun statusOf(session: SessionInfo) = when {
    session.sessionId in asking -> WidgetStatus.Waiting
    session.running -> WidgetStatus.Working
    else -> WidgetStatus.Idle
  }
  fun chatOf(session: SessionInfo): WidgetChat {
    val status = statusOf(session)
    val stored = transcripts[session.sessionId]
    val reopened = if (session.name.isNullOrBlank()) history.firstOrNull { it.id == stored }?.title.orEmpty() else ""
    return WidgetChat(
      id = session.sessionId,
      stored = stored,
      title = reopened.ifBlank { sessionLabel(session) },
      project = repoOf(session.cwd),
      at = if (status == WidgetStatus.Idle) session.lastActivity else 0,
      status = status,
    )
  }
  fun chatOf(item: HistoryItem): WidgetChat {
    val project = repoOf(item.cwd)
    return WidgetChat(id = item.id, stored = item.id, title = item.title.ifBlank { project }, project = project, at = item.modified)
  }

  val running = live.mapNotNull { transcripts[it.sessionId] }.toSet()
  val all = live.map(::chatOf) + history.filterNot { it.id in running }.map(::chatOf)
  val ordered = all.sortedWith(
    compareByDescending<WidgetChat> { it.status }
      .thenByDescending { isPinned(it.id, pins, transcripts) }
      .thenByDescending { it.at }
      .thenBy { it.id },
  )
  return WidgetSnapshot(
    paired = bridge != null,
    chats = ordered.take(MAX_WIDGET_CHATS),
    last = lastSession?.let { id -> all.firstOrNull { it.id == id } ?: previous.last?.takeIf { it.id == id }?.copy(status = WidgetStatus.Idle) },
    working = all.count { it.status == WidgetStatus.Working },
    waiting = all.count { it.status == WidgetStatus.Waiting },
    updatedAt = now,
  )
}

private val json = Json { ignoreUnknownKeys = true }

fun WidgetSnapshot.toJson(): String = json.encodeToString(WidgetSnapshot.serializer(), this)

/** An unreadable file counts as knowing nothing. */
fun readSnapshot(text: String): WidgetSnapshot = try {
  json.decodeFromString(WidgetSnapshot.serializer(), text)
} catch (_: SerializationException) {
  WidgetSnapshot()
} catch (_: IllegalArgumentException) {
  WidgetSnapshot()
}
