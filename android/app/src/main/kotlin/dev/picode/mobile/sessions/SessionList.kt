package dev.picode.mobile.sessions

import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo

/** A name given on the phone. [from] is the one the PC still sends until it learns about the change. */
data class Rename(val from: String?, val to: String)

fun List<SessionInfo>.withRenames(renames: Map<String, Rename>): List<SessionInfo> = map { session ->
  val rename = renames[session.sessionId]
  if (rename != null && session.name == rename.from) session.copy(name = rename.to) else session
}

/** Drops the renames the PC has answered with another name: from then on its name is the right one. */
fun Map<String, Rename>.stillNeeded(fromPc: List<SessionInfo>): Map<String, Rename> = filter { (id, rename) ->
  fromPc.none { it.sessionId == id && it.name != rename.from }
}

/**
 * A running chat and the stored conversation it writes have different ids. [transcripts] maps the first
 * to the second, so a pin put on either one holds for both.
 */
private fun samePin(id: String, transcripts: Map<String, String>): Set<String> {
  val stored = transcripts[id] ?: id
  return transcripts.filterValues { it == stored }.keys + stored + id
}

fun isPinned(id: String, pins: Set<String>, transcripts: Map<String, String>): Boolean =
  samePin(id, transcripts).any { it in pins }

fun togglePin(pins: Set<String>, id: String, transcripts: Map<String, String>): Set<String> {
  val same = samePin(id, transcripts)
  return if (same.any { it in pins }) pins - same else pins + same
}

/** Pins of running chats, carried over to their stored conversation once it is known. */
fun Set<String>.withTranscripts(transcripts: Map<String, String>): Set<String> =
  this + transcripts.filterKeys { it in this }.values

data class SessionSections(
  val pinnedSessions: List<SessionInfo>,
  val pinnedHistory: List<HistoryItem>,
  val sessions: List<SessionInfo>,
  val history: List<HistoryItem>,
) {
  val pinnedEmpty: Boolean get() = pinnedSessions.isEmpty() && pinnedHistory.isEmpty()
}

/** Pinned first; a stored conversation that is running right now is only listed as the running chat. */
fun sessionSections(
  sessions: List<SessionInfo>,
  history: List<HistoryItem>,
  pins: Set<String>,
  transcripts: Map<String, String>,
): SessionSections {
  val running = sessions.filterNot { it.exited }.mapNotNull { transcripts[it.sessionId] }.toSet()
  val (pinnedSessions, otherSessions) = sessions.partition { isPinned(it.sessionId, pins, transcripts) }
  val (pinnedHistory, otherHistory) = history.filterNot { it.id in running }.partition { it.id in pins }
  return SessionSections(pinnedSessions, pinnedHistory, otherSessions, otherHistory)
}
