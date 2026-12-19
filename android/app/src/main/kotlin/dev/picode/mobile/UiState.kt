package dev.picode.mobile

import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.protocol.FolderListing
import dev.picode.mobile.protocol.HistoryItem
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
  /** Stored conversations of allowed folders, newest first. */
  val history: List<HistoryItem> = emptyList(),
  /** Model and reasoning effort of the open session. */
  val controls: Controls = Controls(),
  val pickingFolder: Boolean = false,
  /** The next created session is a reopened stored conversation. */
  val resumeRequested: Boolean = false,
  /** What the PC answered when the phone asked it to open provider settings; cleared on the next session. */
  val providerHint: ProviderHint? = null,
  /** What the folder picker is showing; null until the bridge answers. */
  val folders: FolderListing? = null,
  /** The artifacts list/viewer is on screen instead of the sessions list. */
  val showArtifacts: Boolean = false,
  val artifacts: ArtifactsState = ArtifactsState(),
  /** The Settings section is on screen. */
  val showSettings: Boolean = false,
  /** The person's choice; the system's "remove animations" also stills the robot. */
  val animations: Boolean = true,
  /** The Performance section is on screen. */
  val showPerformance: Boolean = false,
  /** The Memory section is on screen. */
  val showMemory: Boolean = false,
  val memory: dev.picode.mobile.memory.MemoryState = dev.picode.mobile.memory.MemoryState(),
  val performance: dev.picode.mobile.performance.PerformanceState = dev.picode.mobile.performance.PerformanceState(),
  val currentSession: String? = null,
  val chat: ChatState = ChatState(),
  /** A message for the user; cleared by [AppViewModel.dismissError]. */
  val error: String? = null,
)

enum class ProviderHint { OpenedOnPc, DoItOnPc }
