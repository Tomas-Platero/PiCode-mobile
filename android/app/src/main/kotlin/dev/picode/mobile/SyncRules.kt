package dev.picode.mobile

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.withGapNotice
import dev.picode.mobile.chat.withHistory
import dev.picode.mobile.protocol.ServerMessage
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * How the screen state follows what the bridge says. Pure, so every "what if the PC side
 * closes / restarts / forgets the session" case is unit-tested without a socket.
 */
fun UiState.applyServer(message: ServerMessage): UiState =
  when (message) {
    is ServerMessage.Authed -> copy(authed = true, bridgeStopped = false)
    is ServerMessage.Sessions -> copy(sessions = message.sessions)
    is ServerMessage.SessionCreated ->
      copy(sessions = sessions.filterNot { it.sessionId == message.session.sessionId } + message.session,
        currentSession = message.session.sessionId, chat = ChatState(loadingHistory = resumeRequested), pickingFolder = false,
        resumeRequested = false)
    is ServerMessage.Folders -> copy(folders = message.listing)
    is ServerMessage.History -> copy(history = message.items)
    is ServerMessage.SessionUpdated ->
      copy(sessions = if (sessions.any { it.sessionId == message.session.sessionId })
        sessions.map { if (it.sessionId == message.session.sessionId) message.session else it }
      else sessions + message.session)
    is ServerMessage.SessionClosed -> {
      val wasOpen = currentSession == message.sessionId
      copy(
        sessions = sessions.filterNot { it.sessionId == message.sessionId },
        currentSession = if (wasOpen) null else currentSession,
        chat = if (wasOpen) ChatState() else chat,
        error = if (wasOpen) "This session was closed." else error,
      )
    }
    is ServerMessage.Attached ->
      if (message.gap && message.sessionId == currentSession) copy(chat = chat.withGapNotice()) else this
    is ServerMessage.Event ->
      if (message.sessionId == currentSession) copy(chat = chat.apply(message.seq, message.event)) else this
    is ServerMessage.ServerClosing -> copy(bridgeStopped = true)
    is ServerMessage.Error ->
      if (message.message == "unknown session" && currentSession != null) {
        // The bridge restarted (sessions live in its memory) or the session was closed elsewhere.
        copy(
          sessions = sessions.filterNot { it.sessionId == currentSession },
          currentSession = null,
          chat = ChatState(),
          error = "That session no longer exists on your PC. Start a new one.",
          pairing = false,
        )
      } else copy(error = message.message, pairing = false)
    is ServerMessage.Response -> {
      val stored = ((message.response["data"] as? JsonObject)?.get("messages") as? JsonArray)
      val ok = (message.response["success"] as? JsonPrimitive)?.booleanOrNull != false
      // Only the answer to the history request of the chat that is open; anything else is not ours to show.
      if (ok && stored != null && message.id == "history:${message.sessionId}" && message.sessionId == currentSession) copy(chat = chat.withHistory(stored)) else this
    }
    is ServerMessage.Hello, is ServerMessage.Paired, is ServerMessage.Unknown -> this
  }
