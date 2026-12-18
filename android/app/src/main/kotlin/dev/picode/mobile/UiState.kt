package dev.picode.mobile

import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.SessionInfo

data class UiState(
  val bridge: PairedBridge? = null,
  val showPair: Boolean = false,
  /** The first-run guide has been seen (or skipped). */
  val onboarded: Boolean = true,
  /** True while a pairing attempt is in flight. */
  val pairing: Boolean = false,
  val link: LinkState = LinkState.Disconnected,
  val authed: Boolean = false,
  /** The bridge announced a deliberate shutdown; cleared when we are connected again. */
  val bridgeStopped: Boolean = false,
  val sessions: List<SessionInfo> = emptyList(),
  val currentSession: String? = null,
  val chat: ChatState = ChatState(),
  /** A message for the user; cleared by [AppViewModel.dismissError]. */
  val error: String? = null,
)
