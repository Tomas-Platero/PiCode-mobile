package dev.picode.mobile

import androidx.compose.runtime.CompositionLocalProvider
import dev.picode.mobile.ui.components.LocalPlayfulAnimations
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.settings.LinkKind
import dev.picode.mobile.ui.settings.SettingsScreen
import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.Modifier
import dev.picode.mobile.nav.Section
import dev.picode.mobile.nav.section
import dev.picode.mobile.nav.showsBottomBar
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.ui.nav.PiBottomBar
import dev.picode.mobile.ui.nav.barItem
import kotlinx.coroutines.delay

/** How often the chat re-checks for a model while the PC has no provider (the PC restarts pi on the first answer, ~2-3 s). */
private const val PROVIDER_POLL_MS = 3_000L

/** Which screen shows is a function of state: no back stack to get out of sync with the connection. */
@Composable
fun App(vm: AppViewModel = viewModel()) {
  val ui by vm.ui.collectAsStateWithLifecycle()

  val session = ui.currentSession?.let { id -> ui.sessions.firstOrNull { it.sessionId == id } }

  // Coming back to the app is the moment the person has most likely just connected a provider on the PC.
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    vm.pairFromDebugFile() // debug builds only: lets a PC test pair the phone without a camera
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

  CompositionLocalProvider(LocalPlayfulAnimations provides ui.animations) { Frame(vm, ui, session) }
}

@Composable
private fun Frame(vm: AppViewModel, ui: UiState, session: SessionInfo?) {
  // The bottom bar wraps the main screens only; chats, the folder picker and full-screen files own the whole window.
  if (ui.showsBottomBar) {
    Column(Modifier.fillMaxSize()) {
      // The bar already sits above the system navigation area, so the screen above it must not pad for it twice.
      Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) { Screens(vm, ui, session) }
      val sections = Section.entries
      PiBottomBar(
        items = sections.map { it.barItem() },
        selected = sections.indexOf(ui.section),
        onSelect = { vm.goTo(sections[it]) },
      )
    }
  } else {
    Screens(vm, ui, session)
  }
}

@Composable
private fun Screens(vm: AppViewModel, ui: UiState, session: SessionInfo?) {
  when {
    ui.bridge != null && ui.showPair -> {
      BackHandler { vm.showPair(false) }
      PairScreen(pairing = ui.pairing, error = ui.error, onPair = vm::pair, onBack = { vm.showPair(false) })
    }
    ui.bridge != null && ui.pickingFolder ->
      FolderPickerScreen(
        listing = ui.folders,
        error = ui.error,
        onBrowse = vm::browseFolder,
        onStart = vm::startIn,
        onCancel = vm::cancelFolderPicker,
      )
    ui.currentSession != null ->
      ChatScreen(
        title = session?.name?.takeIf { it.isNotBlank() } ?: session?.cwd?.trimEnd('\\', '/')?.substringAfterLast('\\')?.substringAfterLast('/') ?: stringResource(R.string.session_default_name),
        state = ui.chat,
        error = ui.error,
        link = ui.link,
        authed = ui.authed,
        bridgeStopped = ui.bridgeStopped,
        controls = ui.controls,
        planMode = session?.planMode == true,
        onTogglePlan = vm::togglePlanMode,
        attachments = ui.attachments,
        onRemoveAttachment = vm::removeAttachment,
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
        voiceListening = ui.voiceListening,
        voiceNotice = ui.voiceNotice,
        onVoiceListening = vm::setVoiceListening,
        onVoiceNotice = vm::setVoiceNotice,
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
        onBack = vm::closeChat,
      )
    ui.bridge != null && ui.showSettings ->
      SettingsScreen(
        link = when {
          ui.link !is LinkState.Connected || !ui.authed -> LinkKind.Off
          ui.bridge!!.tunnel -> LinkKind.Away
          else -> LinkKind.Direct
        },
        // Through the tunnel the host is a generated public name the person never chose.
        pcName = ui.bridge!!.host.takeIf { !ui.bridge!!.tunnel },
        animations = ui.animations,
        onAnimations = vm::setAnimations,
        onPairAgain = { vm.showPair(true) },
        onUnpair = vm::unpair,
        onBack = vm::hideSettings,
      )
    ui.bridge != null && ui.showMemory ->
      MemoryScreen(
        state = ui.memory,
        authed = ui.authed,
        onBack = vm::hideMemory,
        onRefresh = vm::refreshMemory,
        onProject = vm::chooseMemoryProject,
        onSearch = vm::searchMemory,
        onOpen = vm::openMemory,
        onCloseDetail = vm::closeMemory,
      )
    ui.bridge != null && ui.showPerformance ->
      PerformanceScreen(state = ui.performance, onBack = vm::hidePerformance, onFilter = vm::filterProcesses, onSort = vm::sortProcesses)
    ui.bridge != null && ui.showArtifacts ->
      ArtifactsScreen(
        state = ui.artifacts,
        authed = ui.authed,
        onBack = vm::hideArtifacts,
        onFilter = vm::filterArtifacts,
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
        host = ui.bridge!!.host,
        link = ui.link,
        authed = ui.authed,
        bridgeStopped = ui.bridgeStopped,
        sessions = ui.sessions,
        history = ui.history,
        error = ui.error,
        onOpen = vm::openSession,
        onResume = vm::resume,
        onNew = vm::newSession,
      )
    !ui.onboarded -> OnboardingScreen(onFinish = vm::finishOnboarding)
    ui.showPair -> {
      BackHandler { vm.showPair(false) }
      PairScreen(pairing = ui.pairing, error = ui.error, onPair = vm::pair, onBack = { vm.showPair(false) })
    }
    else -> HomeScreen(onPairClick = { vm.showPair(true) })
  }
}
