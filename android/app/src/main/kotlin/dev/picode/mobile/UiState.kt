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
import dev.picode.mobile.protocol.MobileSettings
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.update.UpdateState

data class UiState(
  /** Version name installed on this phone, e.g. "1.1.0". */
  val appVersion: String = "",
  /** Internal updater from GitHub releases and the What's New screen. */
  val update: UpdateState = UpdateState(),
  val showWhatsNew: Boolean = false,
  val bridge: PairedBridge? = null,
  val showPair: Boolean = false,
  /** The first-run guide has been seen (or skipped). */
  val onboarded: Boolean = true,
  /** True while a pairing attempt is in flight. */
  val pairing: Boolean = false,
  val link: LinkState = LinkState.Disconnected,
  val authed: Boolean = false,
  /** The PC could not be reached; stays true through the retries until it accepts this phone again. */
  val linkLost: Boolean = false,
  /** The bridge announced a deliberate shutdown; cleared when we are connected again. */
  val bridgeStopped: Boolean = false,
  /** Round trip of the last session list request, in ms; null until measured. */
  val latencyMs: Long? = null,
  /** Epoch ms of the last answer from the PC's session list. */
  val lastSyncAt: Long? = null,
  /** PiCode on the PC moved to another workspace while a chat was open: offer to follow it or stay here. */
  val workspaceNotice: Boolean = false,
  val sessions: List<SessionInfo> = emptyList(),
  /** Stored conversations of allowed folders, newest first. */
  val history: List<HistoryItem> = emptyList(),
  /** Model and reasoning effort of the open session. */
  val controls: Controls = Controls(),
  /** How full the open session's context is; null until pi says, and for chats PiCode holds on the PC. */
  val stats: dev.picode.mobile.chat.SessionStats? = null,
  /** Names given here that the PC has not sent back yet. */
  val renames: Map<String, dev.picode.mobile.sessions.Rename> = emptyMap(),
  /** Ids of pinned chats, running or stored. */
  val pins: Set<String> = emptySet(),
  /** Which stored conversation each running chat writes. */
  val transcripts: Map<String, String> = emptyMap(),
  /** What was typed when the waiting messages were asked back; they are added after it. */
  val takeBackOnto: String? = null,
  val pickingFolder: Boolean = false,
  /** The "new session" chooser is on screen: current and recent workspaces/projects plus a folder browser. */
  val showNewSession: Boolean = false,
  val workspaces: List<dev.picode.mobile.protocol.MobileWorkspace> = emptyList(),
  val workspacesLoaded: Boolean = false,
  /** Id of the workspace whose session is being started; the chooser shows a spinner on that card. */
  val openingWorkspaceId: String? = null,
  /** The next created session is a reopened stored conversation. */
  val resumeRequested: Boolean = false,
  /** The stored conversation being reopened. */
  val resumeId: String? = null,
  /** What the PC answered when the phone asked it to open provider settings; cleared on the next session. */
  val providerHint: ProviderHint? = null,
  /** What the folder picker is showing; null until the bridge answers. */
  val folders: FolderListing? = null,
  /** The artifacts list/viewer is on screen instead of the sessions list. */
  val showArtifacts: Boolean = false,
  val artifacts: ArtifactsState = ArtifactsState(),
  /** The Settings section is on screen. */
  val showSettings: Boolean = false,
  /** Settings must open its widgets page; cleared once it has. */
  val showWidgetLook: Boolean = false,
  val widgetLook: dev.picode.mobile.data.WidgetLook = dev.picode.mobile.data.WidgetLook(),
  /** The PC is at home and this Android (17 or later) has not been allowed to reach it there. */
  val localNetworkOff: Boolean = false,
  /** The system must ask for that permission now. */
  val askLocalNetwork: Boolean = false,
  /** The person's choice; the system's "remove animations" also stills the robot. */
  val animations: Boolean = true,
  /** Dark, light, or whatever the phone's dark mode says. */
  val themeMode: dev.picode.mobile.data.ThemeMode = dev.picode.mobile.data.ThemeMode.Dark,
  /** Voice dictation toggle; when off the composer hides its microphone. */
  val voiceInput: Boolean = true,
  /** Cards or compact list rows in the sessions list. */
  val sessionStyle: dev.picode.mobile.data.SessionStyle = dev.picode.mobile.data.SessionStyle.Cards,
  /** Session alerts in the notification shade (also needs the system permission on Android 13+). */
  val notifications: Boolean = true,
  /** The app asks for the phone's own unlock before it shows anything. */
  val appLock: Boolean = false,
  /** Waiting for that unlock right now. */
  val locked: Boolean = false,
  /** Sent by another app and waiting for a chat. */
  val shared: dev.picode.mobile.share.SharedContent? = null,
  /** Opt-in anonymous usage events. */
  val telemetry: Boolean = false,
  /** Settings pushed by PiCode's Remote Mobile panel (defaults for new sessions and voice switches). */
  val mobileSettings: MobileSettings? = null,
  /** The Performance section is on screen. */
  val showPerformance: Boolean = false,
  /** The Memory section is on screen. */
  val showMemory: Boolean = false,
  val memory: dev.picode.mobile.memory.MemoryState = dev.picode.mobile.memory.MemoryState(),
  /** PiCode's connectors; they belong to the PC, so they outlive a chat. */
  val connectors: dev.picode.mobile.connectors.ConnectorsState = dev.picode.mobile.connectors.ConnectorsState(),
  /** Issues waiting to be sent with the next prompt. */
  val attachedIssues: List<dev.picode.mobile.connectors.Issue> = emptyList(),
  /** The "Attach issue" sheet, while it is open. */
  val issuePicker: dev.picode.mobile.connectors.IssuePicker? = null,
  /** The last prompt sent with issues, until the PC accepts it. */
  val issuePrompt: dev.picode.mobile.connectors.IssuePrompt? = null,
  val performance: dev.picode.mobile.performance.PerformanceState = dev.picode.mobile.performance.PerformanceState(),
  val currentSession: String? = null,
  /** Questions of running chats that are not open, by session. The open chat keeps its own in [chat]. */
  val waiting: Map<String, dev.picode.mobile.chat.Approval> = emptyMap(),
  val chat: ChatState = ChatState(),
  /** Images and documents waiting to be sent with the next prompt. */
  val attachments: List<PendingAttachment> = emptyList(),
  /** True while an enhance request for the current draft is on the way. */
  val enhancePending: Boolean = false,
  /** The improved draft the chat should put in the composer; consumed once applied. */
  val enhancedDraft: String? = null,
  val scheduled: ScheduledState = ScheduledState(),
  /** True while the phone is recording the voice prompt. */
  val voiceListening: Boolean = false,
  /** True while the PC is transcribing the last clip; the mic shows a spinner until the text arrives. */
  val voiceTranscribing: Boolean = false,
  /** Id of the transcribe frame in flight; answers for any other id are ignored. */
  val voiceRequestId: String? = null,
  /** Model text waiting to be appended to the draft; consumed once applied. */
  val voiceTranscript: String? = null,
  /** True when [voiceTranscript] is the final answer; false while it is a live interim sketch. */
  val voiceTranscriptFinal: Boolean = false,
  /** English notice of the last voice problem, shown translated in the chat. */
  val voiceNotice: String? = null,
  /** A message for the user; cleared by [AppViewModel.dismissError]. */
  val error: String? = null,
) {
  /** Voice dictation is usable only when the phone toggle and PiCode's master switch allow it. */
  val voiceAllowed: Boolean get() = voiceInput && mobileSettings?.voiceEnabled != false
}

/** Chat-only state that must not survive switching sessions. */
fun UiState.clearSessionExtras(): UiState = copy(
  stats = null,
  takeBackOnto = null,
  attachments = emptyList(),
  attachedIssues = emptyList(),
  issuePicker = null,
  issuePrompt = null,
  enhancePending = false,
  enhancedDraft = null,
  scheduled = ScheduledState(),
  voiceListening = false,
  voiceTranscribing = false,
  voiceRequestId = null,
  voiceTranscript = null,
  voiceTranscriptFinal = false,
  voiceNotice = null,
  showNewSession = false,
  workspacesLoaded = false,
  openingWorkspaceId = null,
)

enum class ProviderHint { OpenedOnPc, DoItOnPc }
