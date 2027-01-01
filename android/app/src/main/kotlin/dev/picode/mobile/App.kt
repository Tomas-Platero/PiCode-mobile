package dev.picode.mobile

import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import dev.picode.mobile.lock.LockScreen
import dev.picode.mobile.ui.chat.SessionDetails
import dev.picode.mobile.sessions.isPinned
import dev.picode.mobile.protocol.SessionOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.ui.components.LocalPlayfulAnimations
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.settings.LinkKind
import dev.picode.mobile.ui.settings.SettingsScreen
import dev.picode.mobile.ui.components.Offline
import dev.picode.mobile.ui.theme.PiCodeTheme
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.picode.mobile.ui.artifacts.ArtifactsScreen
import dev.picode.mobile.ui.chat.ChatScreen
import dev.picode.mobile.ui.folders.FolderPickerScreen
import dev.picode.mobile.ui.home.HomeScreen
import dev.picode.mobile.ui.onboarding.OnboardingScreen
import dev.picode.mobile.ui.pair.PairScreen
import dev.picode.mobile.ui.sessions.SessionsScreen
import dev.picode.mobile.ui.memory.MemoryScreen
import dev.picode.mobile.ui.performance.PerformanceScreen
import dev.picode.mobile.ui.update.UpdateDialog
import dev.picode.mobile.ui.whatsnew.WhatsNewScreen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.picode.mobile.nav.Section
import dev.picode.mobile.nav.section
import dev.picode.mobile.nav.showsBottomBar
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.ui.nav.PiBottomBar
import dev.picode.mobile.ui.LocalNetworkRequest
import dev.picode.mobile.ui.nav.barItem
import dev.picode.mobile.ui.tablet.TabletFrame
import kotlinx.coroutines.delay

/** How often the chat re-checks for a model while the PC has no provider (the PC restarts pi on the first answer, ~2-3 s). */
private const val PROVIDER_POLL_MS = 3_000L

/** Which screen shows is a function of state: no back stack to get out of sync with the connection. */
@Composable
fun App(vm: AppViewModel = viewModel()) {
  val ui by vm.ui.collectAsStateWithLifecycle()
  val dark = ui.themeMode.resolveDark(isSystemInDarkTheme())
  val context = LocalContext.current

  // The system bars follow the chosen theme: light icons on dark, dark icons on light.
  LaunchedEffect(dark, context) {
    val activity = context as? ComponentActivity ?: return@LaunchedEffect
    val style = if (dark) {
      SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
    } else {
      SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
    }
    activity.enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
  }

  val session = ui.currentSession?.let { id -> ui.sessions.firstOrNull { it.sessionId == id } }

  // Coming back to the app is the moment the person has most likely just connected a provider on the PC.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    vm.pairFromDebugFile() // debug builds only: lets a PC test pair the phone without a camera
    vm.resumePendingUpdateInstall()
    if (ui.currentSession != null) vm.refreshState()
  }
  // While no provider is connected, keep asking; stops by itself once a model appears or the chat is left.
  val waitingForProvider = ui.currentSession != null && ui.controls.noProvider
  LaunchedEffect(ui.currentSession, waitingForProvider) {
    while (waitingForProvider) {
      delay(PROVIDER_POLL_MS)
      vm.refreshState()
    }
  }

  // A locked app must not show its content among the recent apps either.
  LaunchedEffect(ui.appLock, context) {
    val activity = context as? ComponentActivity ?: return@LaunchedEffect
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) activity.setRecentsScreenshotEnabled(!ui.appLock)
    else if (ui.appLock) activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
  }
  // Locking takes the screens away; this brings them back as they were.
  val kept = rememberSaveableStateHolder()

  PiCodeTheme(ui.themeMode) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
      CompositionLocalProvider(
        LocalPlayfulAnimations provides ui.animations,
        dev.picode.mobile.ui.connectors.LocalConnectors provides ui.connectors.items.orEmpty(),
      ) {
        Box(Modifier.fillMaxSize()) {
          if (ui.locked) {
            LockScreen(onUnlocked = vm::unlocked)
            return@Box
          }
          LocalNetworkRequest(ui.askLocalNetwork, onAnswered = vm::localNetworkAnswered)
          kept.SaveableStateProvider("app") { Frame(vm, ui, session) }
          if (ui.onboarded && !ui.showWhatsNew && ui.update.prompt && ui.update.available != null) {
            UpdateDialog(ui.update, onStartUpdate = { vm.startUpdate() }, onDismiss = vm::dismissUpdatePrompt)
          }
        }
      }
    }
  }
}

@Composable
private fun Frame(vm: AppViewModel, ui: UiState, session: SessionInfo?) {
  BoxWithConstraints(Modifier.fillMaxSize()) {
    if (maxWidth >= 768.dp) {
      // Tablet: persistent rail, centre screen and live inspector instead of the compact bottom bar.
      TabletFrame(vm, ui, session) { Screens(vm, ui, session) }
      return@BoxWithConstraints
    }
    // The bottom bar wraps the main screens only; chats, the folder picker and full-screen files own the whole window.
    // The screens keep their place in the tree either way, so opening a file does not lose the list's search and scroll.
    val bar = ui.showsBottomBar
    Column(Modifier.fillMaxSize()) {
      // The bar already sits above the system navigation area, so the screen above it must not pad for it twice.
      Box(Modifier.weight(1f).then(if (bar) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) { Screens(vm, ui, session) }
      if (bar) {
        val sections = Section.entries
        PiBottomBar(
          items = sections.map { it.barItem() },
          selected = sections.indexOf(ui.section),
          onSelect = { vm.goTo(sections[it]) },
        )
      }
    }
  }
}

@Composable
private fun Screens(vm: AppViewModel, ui: UiState, session: SessionInfo?) {
  val offline = Offline(
    retrying = ui.link is LinkState.Connecting || ui.link is LinkState.Connected,
    stopped = ui.bridgeStopped,
    onRetry = vm::retryConnection,
    onAllow = if (ui.localNetworkOff) vm::askLocalNetwork else null,
  ).takeIf { ui.linkLost || (ui.localNetworkOff && !ui.authed) } // no need to wait for a connection Android will not let through
  when {
    ui.showWhatsNew -> WhatsNewScreen(version = ui.appVersion, onClose = vm::dismissWhatsNew)
    ui.bridge != null && ui.showPair -> {
      BackHandler { vm.showPair(false) }
      PairScreen(
        pairing = ui.pairing,
        error = ui.error,
        onPair = vm::pair,
        onBack = { vm.showPair(false) },
        onAllow = if (ui.localNetworkOff) vm::askLocalNetwork else null,
      )
    }
    ui.bridge != null && ui.showNewSession ->
      dev.picode.mobile.ui.sessions.NewSessionScreen(
        workspaces = ui.workspaces,
        loaded = ui.workspacesLoaded,
        openingId = ui.openingWorkspaceId,
        error = ui.error,
        defaults = ui.mobileSettings,
        onOpen = vm::createInWorkspace,
        onQuickStart = vm::quickStart,
        onBrowse = vm::browseFolders,
        onRetry = vm::newSession,
        onCancel = vm::cancelNewSession,
      )
    ui.bridge != null && ui.pickingFolder ->
      FolderPickerScreen(
        listing = ui.folders,
        error = ui.error,
        onBrowse = vm::browseFolder,
        onStart = vm::startIn,
        onCancel = vm::cancelFolderPicker,
      )
    ui.currentSession != null && ui.section == Section.Sessions -> key(ui.currentSession) {
      val sessionId = ui.currentSession
      ChatScreen(
        initialDraft = vm.draftOf(sessionId),
        onDraftChanged = { vm.keepDraft(sessionId, it) },
        title = session?.name?.takeIf { it.isNotBlank() } ?: session?.cwd?.trimEnd('\\', '/')?.substringAfterLast('\\')?.substringAfterLast('/') ?: stringResource(R.string.session_default_name),
        state = ui.chat,
        error = ui.error,
        link = ui.link,
        authed = ui.authed,
        offline = offline,
        controls = ui.controls,
        details = session?.let {
          SessionDetails(
            name = it.name.orEmpty(),
            folder = it.cwd,
            pinned = isPinned(it.sessionId, ui.pins, ui.transcripts),
            heldByPc = it.owner == SessionOwner.Editor,
            canRename = ui.canRenameOpenChat(),
          )
        },
        stats = ui.stats,
        onRename = { vm.renameSession(sessionId, it) },
        onTogglePin = { vm.togglePin(sessionId) },
        onTakeBackQueued = vm::takeBackQueued,
        planMode = session?.planMode == true,
        onTogglePlan = vm::togglePlanMode,
        attachments = ui.attachments,
        onRemoveAttachment = vm::removeAttachment,
        connectors = ui.connectors,
        attachedIssues = ui.attachedIssues,
        sendingIssues = ui.issuePrompt?.issues.orEmpty(),
        issuePicker = ui.issuePicker,
        onPickIssues = vm::pickIssues,
        onToggleIssue = vm::toggleIssue,
        onCloseIssues = vm::closeIssuePicker,
        onOpenConnectors = vm::openConnectorsOnPc,
        onAddImage = vm::addImageAttachment,
        onAddFile = vm::addFileAttachment,
        enhancePending = ui.enhancePending,
        enhancedDraft = ui.enhancedDraft,
        onEnhance = vm::enhanceDraft,
        onEnhancedDraftConsumed = vm::consumeEnhancedDraft,
        scheduled = ui.scheduled,
        onRefreshScheduled = vm::refreshScheduled,
        onScheduleMessage = vm::scheduleMessage,
        onCancelScheduled = vm::cancelScheduled,
        onScheduledAddedConsumed = vm::consumeScheduledAdded,
        voiceEnabled = ui.voiceAllowed,
        voiceListening = ui.voiceListening,
        voiceTranscribing = ui.voiceTranscribing,
        voiceNotice = ui.voiceNotice,
        voiceTranscript = ui.voiceTranscript,
        voiceTranscriptFinal = ui.voiceTranscriptFinal,
        onVoiceListening = vm::setVoiceListening,
        onVoiceNotice = vm::setVoiceNotice,
        onVoiceAudio = vm::transcribeVoice,
        onVoiceTranscriptConsumed = vm::consumeVoiceTranscript,
        onOpenModels = vm::loadModels,
        onSetModel = vm::setModel,
        onSetThinking = vm::setThinking,
        onCompact = vm::compact,
        providerHint = ui.providerHint,
        onOpenProviders = vm::openProvidersOnPc,
        onCheckAgain = vm::refreshState,
        onNewSession = vm::newSession,
        onSend = vm::sendPrompt,
        onAbort = vm::abort,
        onApproval = { id, confirmed, value, cancelled -> vm.answerApproval(id, confirmed, value, cancelled) },
        onOpenTask = vm::openTaskDetail,
        onCloseTaskDetail = vm::closeTaskDetail,
        workspaceNotice = ui.workspaceNotice,
        onFollowPc = vm::followPcWorkspace,
        onKeepHere = vm::keepChatHere,
        onBack = vm::closeChat,
      )
    }
    ui.bridge != null && ui.showSettings ->
      SettingsScreen(
        link = when {
          ui.link !is LinkState.Connected || !ui.authed -> LinkKind.Off
          ui.bridge!!.tunnel -> LinkKind.Away
          else -> LinkKind.Direct
        },
        themeMode = ui.themeMode,
        onThemeMode = vm::setThemeMode,
        widgetLook = ui.widgetLook,
        onWidgetLook = vm::setWidgetLook,
        openWidgets = ui.showWidgetLook,
        onWidgetsOpened = vm::widgetLookShown,
        animations = ui.animations,
        onAnimations = vm::setAnimations,
        voiceInput = ui.voiceInput,
        onVoiceInput = vm::setVoiceInput,
        sessionStyle = ui.sessionStyle,
        onSessionStyle = vm::setSessionStyle,
        notifications = ui.notifications,
        onNotifications = vm::setNotifications,
        appLock = ui.appLock,
        onAppLock = vm::setAppLock,
        telemetry = ui.telemetry,
        onTelemetry = vm::setTelemetry,
        mobileSettings = ui.mobileSettings,
        appVersion = ui.appVersion,
        update = ui.update,
        onCheckUpdates = { vm.checkForUpdates() },
        onStartUpdate = vm::startUpdate,
        onOpenWhatsNew = vm::openWhatsNew,
        onPairAgain = { vm.showPair(true) },
        onUnpair = vm::unpair,
        onBack = vm::hideSettings,
        latencyMs = ui.latencyMs,
        lastSyncAt = ui.lastSyncAt,
        onProbeLatency = vm::probeLatency,
        connectors = ui.connectors,
        onRefreshConnectors = vm::refreshConnectors,
        onOpenConnectors = vm::openConnectorsOnPc,
        onSync = vm::refreshSessions,
      )
    ui.bridge != null && ui.showMemory ->
      MemoryScreen(
        state = ui.memory,
        authed = ui.authed,
        offline = offline,
        onBack = vm::hideMemory,
        onRefresh = vm::refreshMemory,
        onProject = vm::chooseMemoryProject,
        onSearch = vm::searchMemory,
        onOpen = vm::openMemory,
        onCloseDetail = vm::closeMemory,
      )
    ui.bridge != null && ui.showPerformance ->
      PerformanceScreen(state = ui.performance, authed = ui.authed, offline = offline, onBack = vm::hidePerformance, onFilter = vm::filterProcesses, onSort = vm::sortProcesses)
    ui.bridge != null && ui.showArtifacts ->
      ArtifactsScreen(
        state = ui.artifacts,
        authed = ui.authed,
        offline = offline,
        onBack = vm::hideArtifacts,
        onProject = vm::filterArtifacts,
        onKind = vm::filterArtifactKind,
        onOpen = { vm.openArtifact(it) },
        onViewHere = { vm.openArtifact(it, here = true) },
        onShare = vm::shareArtifact,
        onLaunched = vm::artifactLaunched,
        onShared = vm::artifactShared,
        onShareFailed = vm::artifactShareFailed,
        onNoApp = vm::artifactNoApp,
        onRetry = vm::refreshArtifacts,
        onCloseViewer = vm::closeArtifact,
      )
    ui.bridge != null ->
      SessionsScreen(
        link = ui.link,
        authed = ui.authed,
        offline = offline,
        sessions = ui.sessions,
        history = ui.history,
        error = ui.error,
        style = ui.sessionStyle,
        pins = ui.pins,
        transcripts = ui.transcripts,
        waiting = ui.waitingSessions(),
        sharing = ui.shared != null,
        onDropShared = vm::dropShared,
        onTogglePin = vm::togglePin,
        onRename = vm::renameSession,
        onOpen = vm::openSession,
        onResume = vm::resume,
        onNew = vm::newSession,
        onRefresh = vm::refreshSessions,
      )
    !ui.onboarded -> OnboardingScreen(onFinish = vm::finishOnboarding)
    ui.showPair -> {
      BackHandler { vm.showPair(false) }
      PairScreen(
        pairing = ui.pairing,
        error = ui.error,
        onPair = vm::pair,
        onBack = { vm.showPair(false) },
        onAllow = if (ui.localNetworkOff) vm::askLocalNetwork else null,
      )
    }
    else -> HomeScreen(onPairClick = { vm.showPair(true) })
  }
}
