package dev.picode.mobile

import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.ScheduledState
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
  /** Images and documents waiting to be sent with the next prompt. */
  val attachments: List<PendingAttachment> = emptyList(),
  /** True while an enhance request for the current draft is on the way. */
  val enhancePending: Boolean = false,
  /** The improved draft the chat should put in the composer; consumed once applied. */
  val enhancedDraft: String? = null,
  val scheduled: ScheduledState = ScheduledState(),
  /** True while the system speech recognizer is listening in the open chat. */
  val voiceListening: Boolean = false,
  /** English notice of the last voice problem, shown translated in the chat. */
  val voiceNotice: String? = null,
  /** A message for the user; cleared by [AppViewModel.dismissError]. */
  val error: String? = null,
)

/** Chat-only state that must not survive switching sessions. */
fun UiState.clearSessionExtras(): UiState = copy(
  attachments = emptyList(),
  enhancePending = false,
  enhancedDraft = null,
  scheduled = ScheduledState(),
  voiceListening = false,
  voiceNotice = null,
)

enum class ProviderHint { OpenedOnPc, DoItOnPc }
