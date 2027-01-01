package dev.picode.mobile

import dev.picode.mobile.lock.canLock
import dev.picode.mobile.lock.shouldLock
import dev.picode.mobile.launcher.Widgets
import dev.picode.mobile.share.SharedContent
import dev.picode.mobile.share.draftWith
import dev.picode.mobile.data.CameraPhotos
import dev.picode.mobile.nav.Section
import dev.picode.mobile.notifications.ConnectionService
import dev.picode.mobile.notifications.answeredElsewhere
import dev.picode.mobile.notifications.sessionsToHold
import dev.picode.mobile.protocol.WhileBusy
import dev.picode.mobile.sessions.togglePin
import dev.picode.mobile.sessions.withTranscripts
import android.app.Application
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.picode.mobile.artifacts.ArtifactKind
import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.artifacts.closed
import dev.picode.mobile.artifacts.inProject
import dev.picode.mobile.artifacts.launched
import dev.picode.mobile.artifacts.noAppFound
import dev.picode.mobile.artifacts.requesting
import dev.picode.mobile.artifacts.shareFailed
import dev.picode.mobile.chat.AttachmentKind
import dev.picode.mobile.chat.AttachmentRules
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.apply
import dev.picode.mobile.chat.approvalResolved
import dev.picode.mobile.chat.asPromptFile
import dev.picode.mobile.chat.asPromptImage
import dev.picode.mobile.data.AttachmentReadResult
import dev.picode.mobile.data.AttachmentReader
import dev.picode.mobile.data.CredentialStore
import dev.picode.mobile.data.DebugPairFile
import dev.picode.mobile.data.OnboardingStore
import dev.picode.mobile.data.PairedBridge
import dev.picode.mobile.data.SessionStyle
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.notifications.SystemNotifications
import dev.picode.mobile.notifications.pendingSessionAlerts
import dev.picode.mobile.telemetry.Telemetry
import dev.picode.mobile.telemetry.TelemetryEvents
import dev.picode.mobile.net.BridgeClient
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.net.LOCAL_NETWORK_OFF
import dev.picode.mobile.net.LocalNetwork
import dev.picode.mobile.net.Target
import dev.picode.mobile.connectors.Issue
import dev.picode.mobile.connectors.IssuePicker
import dev.picode.mobile.connectors.IssuePrompt
import dev.picode.mobile.connectors.IssueSource
import dev.picode.mobile.connectors.IssuesStatus
import dev.picode.mobile.connectors.toggled
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.PairingPayload
import dev.picode.mobile.protocol.PairingUri
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.tasks.PiTask
import dev.picode.mobile.tasks.TaskDetailState
import dev.picode.mobile.ui.artifacts.ArtifactFiles
import dev.picode.mobile.update.GitHubReleases
import dev.picode.mobile.update.ReleaseHighlights
import dev.picode.mobile.update.UpdateInfo
import dev.picode.mobile.update.UpdateInstaller
import dev.picode.mobile.update.UpdateMessages
import dev.picode.mobile.update.UpdateRepository
import dev.picode.mobile.update.installedVersionName
import dev.picode.mobile.update.isNewerVersion
import dev.picode.mobile.update.parseChecksum
import dev.picode.mobile.update.updateInfoOf
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Owns the bridge connection and everything the screens show. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val store = CredentialStore(app)
  private val onboarding = OnboardingStore(app)
  private val preferences = dev.picode.mobile.data.PreferencesStore(app)
  private val telemetry = Telemetry(app, preferences)
  private val client = BridgeClient()
  private val currentVersionName = installedVersionName(app)
  private val updateRepository = UpdateRepository(
    UpdateRepository.defaultClient(),
    userAgent = "${GitHubReleases.USER_AGENT}/$currentVersionName",
  )
  private val _ui = MutableStateFlow(UiState())
  val ui: StateFlow<UiState> = _ui.asStateFlow()

  /** Set only while pairing; null when we reconnect with a stored token. */
  private var pendingPair: PairingPayload? = null
  private var reconnect: Job? = null
  private var updateJob: Job? = null
  private var attempt = 0
  private var attachmentSeq = 0
  private var transcribeSeq = 0
  /** True while an activity is visible; session alerts only notify in the background. */
  private var inForeground = true
  /** True while what the PC says reaches this app: on screen, or holding the connection for a working chat. */
  private val watching = MutableStateFlow(true)


  init {
    _ui.update {
      it.copy(
        appVersion = currentVersionName,
        update = it.update.copy(lastChecked = preferences.lastUpdateCheck.takeIf { at -> at > 0L }),
        showWhatsNew = shouldShowWhatsNew(),
        onboarded = onboarding.done,
        animations = preferences.animations,
        themeMode = preferences.themeMode,
        widgetLook = preferences.widgetLook,
        voiceInput = preferences.voiceInput,
        sessionStyle = preferences.sessionStyle,
        notifications = preferences.notifications,
        telemetry = preferences.telemetry,
        pins = preferences.pins,
        appLock = preferences.appLock,
        locked = shouldLock(preferences.appLock && canLock(app), hiddenAt = null, now = SystemClock.elapsedRealtime()),
      )
    }
    SystemNotifications.ensureChannel(app)
    if (preferences.telemetry) {
      telemetry.track(TelemetryEvents.APP_OPENED)
      telemetry.flush(viewModelScope, force = true)
    }
    viewModelScope.launch { client.messages.collect(::onMessage) }
    viewModelScope.launch { client.state.collect(::onLink) }
    store.load()?.let { saved ->
      _ui.update { it.copy(bridge = saved) }
      saved.target()?.let(::connect)
      // Paired before the phone got Android 17: ask once; after that the offline notice offers it.
      if (_ui.value.localNetworkOff && !preferences.localNetworkAsked) askLocalNetwork()
    }
    viewModelScope.launch { followForWidgets() }
    viewModelScope.launch { maybeCheckForUpdates() }
  }

  // ---- pairing ----

  fun showPair(show: Boolean) = _ui.update { it.copy(showPair = show, error = null) }

  fun pair(rawUri: String) {
    val payload = PairingUri.parse(rawUri)
    if (payload == null) {
      _ui.update { it.copy(error = "That is not a PiCode pairing link.") }
      return
    }
    pendingPair = payload
    _ui.update { it.copy(pairing = true, error = null) }
    val target = if (payload.tunnel) Target.Tunnel(payload.host) else Target.Direct(payload.host, payload.port, payload.fingerprint)
    if (LocalNetwork.blocks(getApplication(), target)) {
      // Trying first would only use up the seconds the code is good for.
      reconnect?.cancel()
      client.close()
      waitingForNetwork = target
      _ui.update { it.copy(localNetworkOff = true, askLocalNetwork = true) }
    } else connect(target)
  }

  // ---- local network (Android 17 and later) ----

  /** The PC of a pairing that waits for the person's answer. */
  private var waitingForNetwork: Target? = null

  fun askLocalNetwork() = _ui.update { it.copy(askLocalNetwork = true) }

  /**
   * Allowed or not, try: a "no" may not matter on every network, and it is the person's to give. True when
   * they tapped "Allow" but Android no longer shows the question, so only the phone's settings can help.
   */
  fun localNetworkAnswered(unseen: Boolean): Boolean {
    val openSettings = unseen && waitingForNetwork == null && preferences.localNetworkAsked
    preferences.localNetworkAsked = true
    _ui.update { it.copy(askLocalNetwork = false) }
    val waiting = waitingForNetwork
    waitingForNetwork = null
    if (waiting != null) connect(waiting) else followLocalNetwork()
    return openSettings
  }

  /** It may have been allowed in the phone's settings meanwhile. */
  private fun followLocalNetwork() {
    if (!_ui.value.localNetworkOff || waitingForNetwork != null) return
    val target = _ui.value.bridge?.target()
    if (if (target == null) !LocalNetwork.allowed(getApplication()) else LocalNetwork.blocks(getApplication(), target)) return
    _ui.update { it.copy(localNetworkOff = false, error = it.error.takeIf { text -> text != LOCAL_NETWORK_OFF }) }
    if (!_ui.value.authed && target != null) {
      attempt = 0
      connect(target)
    }
  }

  /**
   * Debug builds only: pair with a link a PC test left in a private file (see [DebugPairFile]). Release
   * builds are not debuggable, so this does nothing there.
   */
  fun pairFromDebugFile() {
    val app = getApplication<Application>()
    if (app.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0) return
    DebugPairFile.take(app.filesDir)?.let(::pair)
  }

  fun unpair() {
    reconnect?.cancel()
    performancePolling?.cancel()
    processPolling?.cancel()
    tasksPolling?.cancel()
    client.close()
    followed.clear()
    pendingLaunch = null
    ConnectionService.stop(getApplication())
    held = 0
    store.clear()
    pendingPair = null
    waitingForNetwork = null
    ArtifactFiles.clear(getApplication())
    _ui.value = UiState(
      onboarded = true,
      animations = preferences.animations,
      themeMode = preferences.themeMode,
      widgetLook = preferences.widgetLook,
      voiceInput = preferences.voiceInput,
      sessionStyle = preferences.sessionStyle,
      notifications = preferences.notifications,
      telemetry = preferences.telemetry,
      appLock = preferences.appLock,
    )
    preferences.lastSession = null
    Widgets.forget(getApplication())
    preferences.pins = emptySet() // they belong to the PC that is no longer paired
  }

  /** The guide ended (finished or skipped); [pairNow] goes straight to the pairing screen. */
  fun finishOnboarding(pairNow: Boolean) {
    onboarding.done = true
    // A fresh install already met the app in the guide; What's New is for people coming from an older version.
    if (preferences.seenWhatsNewVersion == null) preferences.seenWhatsNewVersion = currentVersionName
    _ui.update { it.copy(onboarded = true, showPair = pairNow, showWhatsNew = false) }
    val available = _ui.value.update.available
    if (available != null && preferences.dismissedUpdateVersion != available.version) {
      _ui.update { it.copy(update = it.update.copy(prompt = true)) }
    }
  }

  // ---- updates and what's new ----

  private fun shouldShowWhatsNew(): Boolean =
    ReleaseHighlights.shouldOpenOnLaunch(currentVersionName, preferences.seenWhatsNewVersion, onboarding.done)

  private suspend fun maybeCheckForUpdates() {
    val last = preferences.lastUpdateCheck
    val now = System.currentTimeMillis()
    if (last > 0L && now - last < UPDATE_CHECK_INTERVAL_MS) return
    checkForUpdates(manual = false)
  }

  /** Ask GitHub for the latest release; manual checks also say when there is nothing new or why it failed. */
  fun checkForUpdates() = viewModelScope.launch { checkForUpdates(manual = true) }

  private suspend fun checkForUpdates(manual: Boolean) {
    val state = _ui.value.update
    if (state.checking || state.downloading) return
    updateJob?.cancel()
    _ui.update { it.copy(update = it.update.copy(checking = true, message = null)) }
    val result = withContext(Dispatchers.IO) { runCatching { updateRepository.latestRelease() } }
    val now = System.currentTimeMillis()
    preferences.lastUpdateCheck = now
    val release = result.getOrNull()
    val info = release?.let(::updateInfoOf)
    when {
      release == null || info == null -> {
        val message = when {
          !manual -> null
          release == null -> UpdateMessages.CHECK_FAILED
          else -> UpdateMessages.NO_APP
        }
        _ui.update { it.copy(update = it.update.copy(checking = false, lastChecked = now, message = message)) }
      }
      !isNewerVersion(currentVersionName, release.version) -> {
        _ui.update {
          it.copy(
            update = it.update.copy(
              checking = false,
              lastChecked = now,
              available = null,
              progress = null,
              readyPath = null,
              waitingPermission = false,
              message = if (manual) UpdateMessages.LATEST else null,
              prompt = false,
            ),
          )
        }
      }
      else -> {
        val current = _ui.value
        val prompt = !manual && current.onboarded && preferences.dismissedUpdateVersion != info.version && !current.showWhatsNew
        _ui.update {
          it.copy(
            update = it.update.copy(
              checking = false,
              lastChecked = now,
              available = info,
              message = null,
              prompt = it.update.prompt || prompt,
            ),
          )
        }
      }
    }
  }

  fun dismissUpdatePrompt() {
    val state = _ui.value.update
    if (!state.downloading && state.readyPath == null && !state.waitingPermission) {
      state.available?.let { preferences.dismissedUpdateVersion = it.version }
    }
    _ui.update { it.copy(update = it.update.copy(prompt = false)) }
  }

  /** Downloads (if needed) and opens the system installer for the available update. */
  fun startUpdate() {
    val state = _ui.value.update
    val ready = state.readyPath
    if (ready != null && File(ready).isFile) {
      installReady(ready)
      return
    }
    if (state.downloading) {
      _ui.update { it.copy(update = it.update.copy(prompt = true)) }
      return
    }
    val info = state.available ?: return
    val app = getApplication<Application>()
    UpdateInstaller.prune(app, info.apkName)
    updateJob?.cancel()
    _ui.update {
      it.copy(
        update = it.update.copy(
          downloading = true,
          progress = 0f,
          readyPath = null,
          waitingPermission = false,
          message = null,
          prompt = true,
        ),
      )
    }
    updateJob = viewModelScope.launch {
      val result = withContext(Dispatchers.IO) { runCatching { downloadApk(info) } }
      val file = result.getOrNull()
      if (file == null) {
        val known = setOf(UpdateMessages.CHECKSUM_MISMATCH, UpdateMessages.INVALID_FILE, UpdateMessages.DOWNLOAD_FAILED)
        val message = result.exceptionOrNull()?.message?.takeIf { it in known } ?: UpdateMessages.DOWNLOAD_FAILED
        _ui.update { it.copy(update = it.update.copy(downloading = false, progress = null, message = message)) }
        return@launch
      }
      installReady(file.absolutePath)
    }
  }

  private fun downloadApk(info: UpdateInfo): File {
    val app = getApplication<Application>()
    val checksumUrl = info.checksumUrl ?: error(UpdateMessages.CHECKSUM_MISMATCH)
    val expected = parseChecksum(updateRepository.downloadText(checksumUrl), info.apkName)
      ?: error(UpdateMessages.CHECKSUM_MISMATCH)
    val dir = UpdateInstaller.updatesDir(app)
    val temp = File(dir, "${info.apkName}.part")
    val target = File(dir, info.apkName)
    if (temp.exists()) temp.delete()
    if (target.exists()) target.delete()
    val actual = updateRepository.downloadApk(info.apkUrl, temp) { progress ->
      _ui.update { state ->
        if (state.update.downloading) state.copy(update = state.update.copy(progress = progress)) else state
      }
    }
    if (actual != expected) {
      temp.delete()
      error(UpdateMessages.CHECKSUM_MISMATCH)
    }
    if (!UpdateInstaller.isValidArchive(app, temp, info.version)) {
      temp.delete()
      error(UpdateMessages.INVALID_FILE)
    }
    if (!temp.renameTo(target)) {
      temp.delete()
      error(UpdateMessages.DOWNLOAD_FAILED)
    }
    return target
  }

  private fun installReady(path: String) {
    val app = getApplication<Application>()
    val file = File(path)
    if (!file.isFile) {
      _ui.update { it.copy(update = it.update.copy(readyPath = null, waitingPermission = false, prompt = false, message = UpdateMessages.DOWNLOAD_FAILED)) }
      return
    }
    if (!UpdateInstaller.canInstall(app)) {
      val opened = UpdateInstaller.requestInstallPermission(app)
      _ui.update {
        it.copy(
          update = it.update.copy(
            readyPath = path,
            waitingPermission = true,
            prompt = true,
            message = if (opened) UpdateMessages.ALLOW_INSTALLS else UpdateMessages.OPEN_FAILED,
          ),
        )
      }
      return
    }
    val launched = UpdateInstaller.install(app, file)
    _ui.update {
      it.copy(
        update = it.update.copy(
          readyPath = path,
          waitingPermission = false,
          prompt = if (launched) false else true,
          message = if (launched) UpdateMessages.OPENING_INSTALLER else UpdateMessages.OPEN_FAILED,
        ),
      )
    }
  }

  /** Called when the app comes back to the foreground: finish installing once the person allowed it. */
  fun resumePendingUpdateInstall() {
    val state = _ui.value.update
    if (!state.waitingPermission) return
    val path = state.readyPath ?: return
    if (!UpdateInstaller.canInstall(getApplication())) return
    installReady(path)
  }

  fun openWhatsNew() = _ui.update { it.copy(showWhatsNew = true) }

  fun dismissWhatsNew() {
    preferences.seenWhatsNewVersion = currentVersionName
    _ui.update { it.copy(showWhatsNew = false) }
  }

  // ---- sessions and chat ----

  /** Opens the new-session chooser with the current and recent PiCode workspaces/projects. */
  fun newSession() {
    pendingQuickPrompt = null
    _ui.update { it.copy(showNewSession = true, pickingFolder = false, workspacesLoaded = false, error = null) }
    if (!client.send(ClientMessages.listWorkspaces())) {
      _ui.update { it.copy(error = "Not connected.", workspacesLoaded = true) }
    }
  }

  /** A prompt the next new session sends as soon as it exists (quick actions of the chooser). */
  private var pendingQuickPrompt: String? = null

  fun quickStart(workspace: dev.picode.mobile.protocol.MobileWorkspace, prompt: String) {
    if (_ui.value.openingWorkspaceId != null) return
    pendingQuickPrompt = prompt
    createInWorkspace(workspace)
  }

  /** Starts a session in a workspace (its primary folder) or project picked from the chooser. */
  fun createInWorkspace(workspace: dev.picode.mobile.protocol.MobileWorkspace) {
    if (_ui.value.openingWorkspaceId != null) return
    _ui.update { it.copy(error = null, openingWorkspaceId = workspace.id) }
    if (!client.send(ClientMessages.createSession(workspaceId = workspace.id))) {
      _ui.update { it.copy(error = "Not connected.", openingWorkspaceId = null) }
    }
  }

  /** Leaves the workspace chooser for the folder browser (manual folder inside the allowed roots). */
  fun browseFolders() {
    _ui.update { it.copy(showNewSession = false, pickingFolder = true, folders = null, error = null) }
    if (!client.send(ClientMessages.listFolders())) {
      _ui.update { it.copy(pickingFolder = false, error = "Not connected.") }
    }
  }

  fun cancelNewSession() = _ui.update { it.copy(showNewSession = false, error = null) }

  fun browseFolder(path: String?) { client.send(ClientMessages.listFolders(path)) }

  fun cancelFolderPicker() = _ui.update { it.copy(pickingFolder = false) }

  fun startIn(path: String) { client.send(ClientMessages.createSession(cwd = path)) }

  /** Reopen a stored conversation; its past is fetched once the new session exists (see [onMessage]). */
  fun resume(item: HistoryItem) {
    _ui.update { it.copy(resumeRequested = true, resumeId = item.id) }
    client.send(ClientMessages.createSession(resumeId = item.id))
  }

  fun openSession(id: String) {
    telemetry.track(TelemetryEvents.SESSION_OPENED)
    telemetry.flush(viewModelScope)
    stopTaskDetailPolling()
    _ui.update {
      it.copy(currentSession = id, chat = ChatState(loadingHistory = true), controls = Controls(), waiting = it.waiting - id).clearSessionExtras()
    }
    deliverShared(id)
    SystemNotifications.clear(getApplication(), id)
    preferences.lastSession = id
    client.send(ClientMessages.attach(id, since = 0))
    // The bridge only replays what it still holds; pi's own history is the complete conversation.
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "get_messages") }, id = "history:$id"))
    loadControls(id)
    startTasksPolling(id)
  }

  /** Ask pi what model and reasoning effort the session runs; the answers are routed by [applyServer]. */
  private fun loadControls(sessionId: String) {
    for ((tag, type) in listOf("state" to "get_state", "levels" to "get_available_thinking_levels", "commands" to "get_commands")) {
      client.send(ClientMessages.command(sessionId, buildJsonObject { put("type", type) }, id = "$tag:$sessionId"))
    }
    refreshStats(sessionId)
  }

  /** How full the context is; it only changes when the agent finishes or the conversation is compacted. */
  private fun refreshStats(sessionId: String) {
    client.send(ClientMessages.command(sessionId, buildJsonObject { put("type", "get_session_stats") }, id = "stats:$sessionId"))
  }

  // ---- names and pins ----

  fun renameSession(id: String, name: String) {
    val clean = name.trim().take(200)
    if (clean.isEmpty()) return
    if (client.send(ClientMessages.command(id, buildJsonObject { put("type", "set_session_name"); put("name", clean) }, id = "rename:$id"))) {
      _ui.update { it.renamed(id, clean) }
    } else {
      _ui.update { it.copy(error = "Not connected.") }
    }
  }

  /** Pins a running or stored chat, or takes the pin off. */
  fun togglePin(id: String) {
    _ui.update { it.copy(pins = togglePin(it.pins, id, it.transcripts)) }
    preferences.pins = _ui.value.pins
    // Running chats have a passing id: ask which stored conversation this is, so the pin outlives it.
    if (_ui.value.sessions.any { it.sessionId == id } && id !in _ui.value.transcripts) {
      client.send(ClientMessages.command(id, buildJsonObject { put("type", "get_state") }, id = "state:$id"))
    }
  }

  private fun keepPins(before: UiState, after: UiState) {
    if (before.transcripts == after.transcripts) return
    val pins = after.pins.withTranscripts(after.transcripts)
    if (pins == after.pins) return
    preferences.pins = pins
    _ui.update { it.copy(pins = pins) }
  }

  /** Takes the messages the agent has not read yet back to the composer. */
  fun takeBackQueued() {
    val id = _ui.value.currentSession ?: return
    _ui.update { it.copy(takeBackOnto = draftOf(id)) }
    if (!client.send(ClientMessages.command(id, buildJsonObject { put("type", "clear_queue") }, id = "unqueue:$id"))) {
      _ui.update { it.copy(takeBackOnto = null, error = "Not connected.") }
    }
  }

  /**
   * Ask pi again which model the open chat runs. A person who connects a provider on the PC never touches
   * the phone, so the "connect a provider" notice has to notice that by itself (see [applyServer]).
   */
  fun refreshState() {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "get_state") }, id = "state:$id"))
  }

  /** The model catalogue is large, so it is only fetched when the picker opens. */
  fun loadModels() {
    val id = _ui.value.currentSession ?: return
    if (_ui.value.controls.models.isNotEmpty()) return
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "get_available_models") }, id = "models:$id"))
  }

  fun setModel(option: ModelOption) {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "set_model"); put("provider", option.provider); put("modelId", option.id) }, id = "model:$id"))
  }

  /** The chat says there is no provider: ask PiCode on the PC to open its provider settings. */
  fun openProvidersOnPc() {
    client.send(ClientMessages.openProviders())
  }

  /** Ask pi to summarise the conversation so far and free context. */
  fun compact() {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "compact") }, id = "compact:$id"))
  }

  fun setThinking(level: String) {
    val id = _ui.value.currentSession ?: return
    _ui.update { it.copy(controls = it.controls.copy(thinkingLevel = level)) }
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "set_thinking_level"); put("level", level) }, id = "thinking:$id"))
  }

  fun closeChat() {
    val id = _ui.value.currentSession ?: return
    stopTasksPolling()
    stopTaskDetailPolling()
    client.send(ClientMessages.detach(id))
    _ui.update {
      val question = it.chat.approval
      it.copy(currentSession = null, chat = ChatState(), waiting = if (question == null) it.waiting else it.waiting + (id to question)).clearSessionExtras()
    }
    followRunningChats()
    client.send(ClientMessages.listSessions())
  }

  /** Pull-to-refresh in the sessions list: ask the PC again for live sessions and stored history. */
  fun refreshSessions() {
    latencyProbeStarted = SystemClock.elapsedRealtime()
    if (!client.send(ClientMessages.listSessions())) {
      latencyProbeStarted = null
      _ui.update { it.copy(error = "Not connected.") }
      return
    }
    client.send(ClientMessages.listHistory())
    _ui.update { it.copy(error = null) }
  }

  private var latencyProbeStarted: Long? = null

  /** Measures the round trip of a session list request; the answer updates the latency shown in Settings. */
  fun probeLatency() {
    if (!client.send(ClientMessages.listSessions())) {
      _ui.update { it.copy(latencyMs = null) }
      return
    }
    latencyProbeStarted = SystemClock.elapsedRealtime()
  }

  /** Sends the draft plus any pending images/files; attachments alone are allowed (empty message). */
  // ---- drafts kept per conversation while the app runs ----

  private val sessionDrafts = mutableMapOf<String, String>()

  fun draftOf(sessionId: String): String = sessionDrafts[sessionId].orEmpty()

  fun keepDraft(sessionId: String, text: String) {
    if (text.isEmpty()) sessionDrafts.remove(sessionId) else sessionDrafts[sessionId] = text
  }

  // ---- handoff when PiCode on the PC switches workspace while a chat is open ----

  fun keepChatHere() {
    _ui.update { it.copy(workspaceNotice = false) }
  }

  fun followPcWorkspace() {
    _ui.update { it.copy(workspaceNotice = false) }
    closeChat()
    newSession()
  }

  /** [later] only matters while the agent works: wait until it finishes instead of telling it now. */
  fun sendPrompt(text: String, later: Boolean = false) {
    val id = _ui.value.currentSession ?: return
    val attachments = _ui.value.attachments
    val issues = _ui.value.attachedIssues
    val message = text.trim()
    if (message.isEmpty() && attachments.isEmpty() && issues.isEmpty()) return
    // Only a prompt with issues waits for its answer: the PC may fail to read one, and then nothing was sent.
    val issuePrompt = if (issues.isEmpty()) null else IssuePrompt("prompt:${++connectorSeq}", message, issues, attachments)
    val images = attachments.mapNotNull { it.asPromptImage() }
    val files = attachments.mapNotNull { it.asPromptFile() }
    val busy = if (!_ui.value.chat.running) null else if (later) WhileBusy.Later else WhileBusy.Now
    val requestId = issuePrompt?.requestId ?: busy?.let { "steer:$id" }
    if (!client.send(ClientMessages.prompt(id, message, id = requestId, images = images, attachments = files, issues = issues, whileBusy = busy))) {
      _ui.update { it.copy(error = "Not connected.") }
    } else {
      if (attachments.isNotEmpty() || issuePrompt != null) {
        _ui.update { it.copy(attachments = emptyList(), attachedIssues = emptyList(), issuePrompt = issuePrompt ?: it.issuePrompt) }
      }
      telemetry.track(TelemetryEvents.PROMPT_SENT)
      telemetry.flush(viewModelScope)
    }
  }

  // ---- connectors ----

  private var connectorSeq = 0

  /** Ask the PC for its connectors. An older PiCode refuses, which [applyServer] keeps out of the error banner. */
  fun refreshConnectors() {
    _ui.update { it.copy(connectors = it.connectors.copy(loading = true, failed = false, hint = null)) }
    if (!client.send(ClientMessages.getConnectors("connectors:${++connectorSeq}"))) {
      _ui.update { it.copy(connectors = it.connectors.copy(loading = false, failed = true)) }
    }
  }

  fun openConnectorsOnPc() {
    if (!client.send(ClientMessages.openConnectors())) _ui.update { it.copy(connectors = it.connectors.copy(hint = ProviderHint.DoItOnPc)) }
  }

  /** Opens the "Attach issue" sheet, or asks again for [source]. */
  fun pickIssues(source: IssueSource) {
    val requestId = "issues:${++connectorSeq}"
    _ui.update { it.copy(issuePicker = IssuePicker(source, requestId), connectors = it.connectors.copy(hint = null)) }
    if (!client.send(ClientMessages.listIssues(requestId, source, _ui.value.currentSession))) {
      _ui.update { it.copy(issuePicker = it.issuePicker?.copy(loading = false, status = IssuesStatus.Failed)) }
    }
  }

  fun closeIssuePicker() = _ui.update { it.copy(issuePicker = null) }

  fun toggleIssue(issue: Issue) = _ui.update { it.copy(attachedIssues = toggled(it.attachedIssues, issue)) }

  fun addImageAttachment(uri: Uri) {
    val key = nextAttachmentKey()
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) {
        AttachmentReader.readImage(getApplication(), uri, key).also { CameraPhotos.discard(getApplication(), uri) }
      }
      addAttachmentResult(result, AttachmentKind.Image)
    }
  }

  fun addFileAttachment(uri: Uri) {
    val key = nextAttachmentKey()
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) { AttachmentReader.readFile(getApplication(), uri, key) }
      addAttachmentResult(result, AttachmentKind.File)
    }
  }

  private fun nextAttachmentKey(): String = "att-${++attachmentSeq}"

  private fun addAttachmentResult(result: AttachmentReadResult, kind: AttachmentKind) {
    when (result) {
      is AttachmentReadResult.Failed -> _ui.update { it.copy(error = result.error.message) }
      is AttachmentReadResult.Ready -> _ui.update { state ->
        val rejection = AttachmentRules.reject(state.attachments, kind, result.attachment.size)
        if (rejection != null) state.copy(error = rejection.message)
        else state.copy(attachments = state.attachments + result.attachment, error = null)
      }
    }
  }

  fun removeAttachment(key: String) =
    _ui.update { it.copy(attachments = it.attachments.filterNot { attachment -> attachment.key == key }) }

  fun togglePlanMode() {
    val id = _ui.value.currentSession ?: return
    if (_ui.value.chat.ended) return
    val current = _ui.value.sessions.firstOrNull { it.sessionId == id }?.planMode == true
    if (!client.send(ClientMessages.planMode(id, !current, id = "plan:$id"))) {
      _ui.update { it.copy(error = "Not connected.") }
    }
  }

  /** Ask the PC to improve the draft; never sends the message. */
  fun enhanceDraft(draft: String) {
    val id = _ui.value.currentSession ?: return
    if (draft.isBlank() || _ui.value.enhancePending) return
    _ui.update { it.copy(enhancePending = true, enhancedDraft = null, error = null) }
    if (!client.send(ClientMessages.enhance(id, draft, id = "enhance:$id"))) {
      _ui.update { it.copy(enhancePending = false, error = "Not connected.") }
    }
  }

  fun consumeEnhancedDraft() = _ui.update { it.copy(enhancedDraft = null) }

  fun refreshScheduled() {
    val id = _ui.value.currentSession ?: return
    _ui.update { it.copy(scheduled = it.scheduled.copy(loading = true, error = null)) }
    if (!client.send(ClientMessages.listScheduled(id, id = "schedule:list:$id"))) {
      _ui.update { it.copy(scheduled = it.scheduled.copy(loading = false, error = "Not connected.")) }
    }
  }

  fun scheduleMessage(message: String, at: Long) {
    val id = _ui.value.currentSession ?: return
    if (_ui.value.scheduled.adding) return
    _ui.update { it.copy(scheduled = it.scheduled.copy(adding = true, error = null)) }
    if (!client.send(ClientMessages.scheduleMessage(id, message, at, id = "schedule:add:$id"))) {
      _ui.update { it.copy(scheduled = it.scheduled.copy(adding = false, error = "Not connected.")) }
    }
  }

  fun cancelScheduled(itemId: String) {
    val id = _ui.value.currentSession ?: return
    if (_ui.value.scheduled.cancelling != null) return
    _ui.update { it.copy(scheduled = it.scheduled.copy(cancelling = itemId, error = null)) }
    if (!client.send(ClientMessages.cancelScheduled(id, itemId, id = "schedule:cancel:$id"))) {
      _ui.update { it.copy(scheduled = it.scheduled.copy(cancelling = null, error = "Not connected.")) }
    }
  }

  fun consumeScheduledAdded() =
    _ui.update { it.copy(scheduled = it.scheduled.copy(justAdded = null)) }

  fun setVoiceListening(on: Boolean) =
    _ui.update { it.copy(voiceListening = on && it.voiceAllowed, voiceNotice = if (on) null else it.voiceNotice) }

  fun setVoiceNotice(text: String?) =
    _ui.update { it.copy(voiceNotice = text) }

  /**
   * Sends recorded audio to the PC bridge, where the transcription model runs. Interim sketches may
   * skip (one in flight at a time); the final clip always goes and shows the spinner until it lands.
   */
  fun transcribeVoice(audio: ByteArray, final: Boolean) {
    val current = _ui.value
    if (!current.voiceAllowed) return
    val shared = current.mobileSettings
    if (!final && (shared?.voiceInterim == false || current.voiceRequestId != null || current.voiceTranscribing)) return
    val id = if (final) "transcribe:final:${++transcribeSeq}" else "transcribe:interim:${++transcribeSeq}"
    val language = shared?.voiceLanguage?.takeIf { it.isNotBlank() }
      ?: java.util.Locale.getDefault().language.takeIf { it.matches(Regex("[a-zA-Z]{2,3}")) }
    if (!client.send(ClientMessages.transcribe(id, audio, language = language, interim = !final))) {
      if (final) _ui.update { it.copy(voiceNotice = "Voice input could not listen. Try again.") }
      return
    }
    if (final) {
      _ui.update { it.copy(voiceTranscribing = true, voiceRequestId = id, voiceNotice = null) }
      telemetry.track(TelemetryEvents.VOICE_USED)
      telemetry.flush(viewModelScope)
    } else {
      _ui.update { it.copy(voiceRequestId = id, voiceNotice = null) }
    }
  }

  fun consumeVoiceTranscript() = _ui.update { it.copy(voiceTranscript = null) }

  fun abort() {
    _ui.value.currentSession?.let { client.send(ClientMessages.abort(it)) }
  }

  fun answerApproval(requestId: String, confirmed: Boolean? = null, value: String? = null, cancelled: Boolean? = null) {
    val id = _ui.value.currentSession ?: return
    // Unsent, the agent is still waiting: keep the question on screen.
    if (!client.send(ClientMessages.uiResponse(id, requestId, confirmed, value?.let(::JsonPrimitive), cancelled))) return
    _ui.update { it.copy(chat = it.chat.approvalResolved(requestId)) }
  }

  // ---- artifacts ----

  /** Bottom bar: switch section without losing the connection. */
  fun goTo(section: dev.picode.mobile.nav.Section) {
    // Leave whatever section is open first, so only one is ever on screen.
    if (section != dev.picode.mobile.nav.Section.Artifacts && _ui.value.showArtifacts) hideArtifacts()
    if (section != dev.picode.mobile.nav.Section.Performance && _ui.value.showPerformance) hidePerformance()
    if (section != dev.picode.mobile.nav.Section.Memory && _ui.value.showMemory) hideMemory()
    if (section != dev.picode.mobile.nav.Section.Settings && _ui.value.showSettings) hideSettings()
    when (section) {
      dev.picode.mobile.nav.Section.Artifacts -> if (!_ui.value.showArtifacts) showArtifacts()
      dev.picode.mobile.nav.Section.Performance -> if (!_ui.value.showPerformance) showPerformance()
      dev.picode.mobile.nav.Section.Memory -> if (!_ui.value.showMemory) showMemory()
      dev.picode.mobile.nav.Section.Settings -> _ui.update { it.copy(showSettings = true, error = null) }
      dev.picode.mobile.nav.Section.Sessions -> Unit
    }
  }

  // ---- settings ----

  fun hideSettings() = _ui.update { it.copy(showSettings = false) }

  fun setAnimations(on: Boolean) {
    preferences.animations = on
    _ui.update { it.copy(animations = on) }
    telemetry.track(TelemetryEvents.SETTINGS_CHANGED, mapOf("setting" to "animations", "value" to on.toString()))
    telemetry.flush(viewModelScope)
  }

  fun setThemeMode(mode: ThemeMode) {
    preferences.themeMode = mode
    _ui.update { it.copy(themeMode = mode) }
    telemetry.track(TelemetryEvents.THEME_CHANGED, mapOf("value" to mode.stored))
    telemetry.flush(viewModelScope)
  }

  fun setWidgetLook(look: WidgetLook) {
    if (look == _ui.value.widgetLook) return
    preferences.widgetLook = look
    _ui.update { it.copy(widgetLook = look) }
    Widgets.redraw(getApplication())
  }

  fun widgetLookShown() = _ui.update { it.copy(showWidgetLook = false) }

  fun setVoiceInput(on: Boolean) {
    preferences.voiceInput = on
    _ui.update {
      if (on) it.copy(voiceInput = true)
      else it.copy(
        voiceInput = false,
        voiceListening = false,
        voiceTranscribing = false,
        voiceRequestId = null,
        voiceTranscript = null,
        voiceNotice = null,
      )
    }
    telemetry.track(TelemetryEvents.SETTINGS_CHANGED, mapOf("setting" to "voice", "value" to on.toString()))
    telemetry.flush(viewModelScope)
  }

  fun setSessionStyle(style: SessionStyle) {
    preferences.sessionStyle = style
    _ui.update { it.copy(sessionStyle = style) }
    telemetry.track(TelemetryEvents.SESSION_STYLE_CHANGED, mapOf("value" to style.stored))
    telemetry.flush(viewModelScope)
  }

  fun setNotifications(on: Boolean) {
    preferences.notifications = on
    _ui.update { it.copy(notifications = on) }
    if (on) SystemNotifications.ensureChannel(getApplication())
    telemetry.track(TelemetryEvents.SETTINGS_CHANGED, mapOf("setting" to "notifications", "value" to on.toString()))
    telemetry.flush(viewModelScope)
  }

  fun setTelemetry(on: Boolean) {
    preferences.telemetry = on
    if (!on) telemetry.clear()
    _ui.update { it.copy(telemetry = on) }
    if (on) {
      telemetry.track(TelemetryEvents.SETTINGS_CHANGED, mapOf("setting" to "telemetry", "value" to "true"))
      telemetry.flush(viewModelScope, force = true)
    }
  }

  /** Called by the activity so session alerts only fire while the app is in the background. */
  fun setForeground(value: Boolean) {
    inForeground = value
    if (value) followLocalNetwork()
    if (!value) {
      hiddenAt = SystemClock.elapsedRealtime()
    } else if (hiddenAt != null && shouldLock(preferences.appLock && canLock(getApplication()), hiddenAt, SystemClock.elapsedRealtime())) {
      _ui.update { it.copy(locked = true) }
    }
    if (value) _ui.value.currentSession?.let { SystemNotifications.clear(getApplication(), it) }
    holdConnection()
  }

  // ---- app lock ----

  private var hiddenAt: Long? = null

  fun unlocked() = _ui.update { it.copy(locked = false) }

  /** Only called once Android has confirmed who is asking. */
  fun setAppLock(on: Boolean) {
    preferences.appLock = on
    _ui.update { it.copy(appLock = on) }
  }

  // ---- home screen widgets ----

  /** Keeps what the home screen shows equal to the last thing the PC said, at most once a second. */
  private suspend fun followForWidgets() {
    combine(_ui, watching) { state, watching -> state to watching }.conflate().collect { (state, watching) ->
      Widgets.follow(getApplication(), state, preferences.lastSession, watching && state.authed && state.lastSyncAt != null)
      delay(WIDGET_PAUSE_MS)
    }
  }

  // ---- shared from another app ----

  /** Reads the files now, while the other app still lets us, and waits for the person to choose a chat. */
  fun receiveShared(text: String, uris: List<Uri>) {
    val app = getApplication<Application>()
    viewModelScope.launch {
      var attachments = emptyList<PendingAttachment>()
      var problem: String? = null
      for (uri in uris) {
        val key = nextAttachmentKey()
        val image = app.contentResolver.getType(uri)?.startsWith("image/") == true
        val result = withContext(Dispatchers.IO) { if (image) AttachmentReader.readImage(app, uri, key) else AttachmentReader.readFile(app, uri, key) }
        when (result) {
          is AttachmentReadResult.Failed -> problem = result.error.message
          is AttachmentReadResult.Ready -> {
            val rejection = AttachmentRules.reject(attachments, if (image) AttachmentKind.Image else AttachmentKind.File, result.attachment.size)
            if (rejection != null) problem = rejection.message else attachments = attachments + result.attachment
          }
        }
      }
      if (text.isBlank() && attachments.isEmpty()) {
        _ui.update { it.copy(error = problem ?: UNREADABLE_SHARE) }
        return@launch
      }
      if (_ui.value.currentSession != null) closeChat()
      goTo(Section.Sessions)
      _ui.update { it.copy(shared = SharedContent(text, attachments), error = problem, showNewSession = false, pickingFolder = false) }
    }
  }

  fun dropShared() = _ui.update { it.copy(shared = null) }

  /** Puts what was shared in the composer of the chat just opened, for the person to review and send. */
  private fun deliverShared(id: String) {
    val shared = _ui.value.shared ?: return
    keepDraft(id, draftWith(draftOf(id), shared.text))
    _ui.update { it.copy(shared = null, attachments = shared.attachments) }
  }

  // ---- the connection while the app is out of sight ----

  /** How many chats the connection service was last told about; 0 when it is not running. */
  private var held = 0
  private var givingUp: Job? = null

  private fun holdConnection() {
    updateHold()
    watching.value = inForeground || held > 0
  }

  private fun updateHold() {
    val app = getApplication<Application>()
    val count = _ui.value.sessionsToHold(_ui.value.notifications && SystemNotifications.canPost(app), inForeground)
    if (count == held) return
    when {
      count == 0 -> ConnectionService.stop(app)
      held == 0 -> if (!ConnectionService.start(app, count)) return
      else -> ConnectionService.update(app, count)
    }
    held = count
  }

  /** A PC that stays out of reach must not keep the phone awake for ever. */
  private fun giveUpIfStillLost() {
    if (held == 0 || givingUp?.isActive == true) return
    givingUp = viewModelScope.launch {
      delay(GIVE_UP_MS)
      if (_ui.value.linkLost && held > 0) {
        ConnectionService.stop(getApplication())
        held = 0
        watching.value = inForeground
      }
    }
  }

  // ---- running chats that are not open ----

  private val followed = mutableSetOf<String>()

  /** Listens to the running chats in the list, so a question in any of them is noticed. */
  private fun followRunningChats() {
    val wanted = _ui.value.sessionsToWatch()
    for (id in followed - wanted) {
      followed -= id
      if (id != _ui.value.currentSession) client.send(ClientMessages.detach(id))
    }
    for (id in wanted - followed) {
      // The question may have come just before we started listening.
      val last = _ui.value.sessions.first { it.sessionId == id }.lastSeq
      if (client.send(ClientMessages.attach(id, since = (last - RECENT_EVENTS).coerceAtLeast(0)))) followed += id
    }
  }

  // ---- asked for from outside the app ----

  private var pendingLaunch: LaunchRequest? = null

  fun launch(request: LaunchRequest) {
    pendingLaunch = request
    if (_ui.value.authed || request.worksOffline) runLaunch()
  }

  /** [historyKnown] is false right after connecting, when the PC has sent the running chats but not the stored ones. */
  private fun runLaunch(historyKnown: Boolean = true) {
    val request = pendingLaunch ?: return
    if (_ui.value.bridge == null) return
    if (!historyKnown && request is LaunchRequest.OpenSession && request.stored != null && _ui.value.targetOf(request) == null) return
    pendingLaunch = null
    _ui.update { it.copy(showPair = false, showNewSession = false, pickingFolder = false) }
    when (request) {
      is LaunchRequest.OpenSession -> {
        goTo(Section.Sessions)
        val target = _ui.value.targetOf(request)
        if (target is ChatTarget.Live && target.id == _ui.value.currentSession) return
        if (_ui.value.currentSession != null) closeChat()
        when (target) {
          is ChatTarget.Live -> openSession(target.id)
          is ChatTarget.Stored -> if (_ui.value.resumeId != target.item.id) resume(target.item)
          null -> Unit // a chat that no longer exists leaves the person in the list
        }
      }
      LaunchRequest.NewSession -> {
        goTo(Section.Sessions)
        if (_ui.value.currentSession != null) closeChat()
        newSession()
      }
      LaunchRequest.WidgetLook -> {
        if (_ui.value.currentSession != null) closeChat()
        goTo(Section.Settings)
        _ui.update { it.copy(showWidgetLook = true) }
      }
      is LaunchRequest.Show -> {
        if (_ui.value.currentSession != null) closeChat()
        goTo(request.section)
      }
    }
  }

  // ---- memory (read only) ----

  fun showMemory() {
    _ui.update { it.copy(showMemory = true, memory = dev.picode.mobile.memory.MemoryState()) }
    requestMemoryOverview()
  }

  fun refreshMemory() {
    val m = _ui.value.memory
    _ui.update { it.copy(memory = m.copy(error = null, loading = m.project != null || m.query.isNotEmpty())) }
    requestMemoryOverview()
    askMemoryList()
  }

  fun hideMemory() = _ui.update { it.copy(showMemory = false, memory = dev.picode.mobile.memory.MemoryState()) }

  fun chooseMemoryProject(name: String) {
    _ui.update { it.copy(memory = it.memory.choosing(name)) }
    askMemoryList()
  }

  fun searchMemory(text: String) {
    _ui.update { it.copy(memory = it.memory.searching(text)) }
    askMemoryList()
  }

  fun openMemory(id: Long) {
    _ui.update { it.copy(memory = it.memory.requesting(id)) }
    if (!client.send(ClientMessages.getMemoryItem(id))) {
      _ui.update { it.copy(memory = it.memory.copy(opening = null, error = "You're not connected to your PC right now.")) }
    }
  }

  fun closeMemory() = _ui.update { it.copy(memory = it.memory.closed()) }

  private fun requestMemoryOverview() {
    if (!client.send(ClientMessages.getMemory())) {
      _ui.update { it.copy(memory = it.memory.copy(loading = false, error = "You're not connected to your PC right now.")) }
    }
  }

  /** Asks for the project's latest or the search that is on screen, when there is one. */
  private fun askMemoryList() {
    val m = _ui.value.memory
    if (!m.loading) return
    if (!client.send(ClientMessages.listMemories(m.project, m.query.ifEmpty { null }))) {
      _ui.update { it.copy(memory = it.memory.copy(loading = false, error = "You're not connected to your PC right now.")) }
    }
  }

  // ---- performance ----

  private var performancePolling: Job? = null
  private var processPolling: Job? = null

  /** Asks the PC for a reading every few seconds, only while the Performance screen is open. */
  fun showPerformance() {
    _ui.update { it.copy(showPerformance = true, performance = dev.picode.mobile.performance.PerformanceState()) }
    performancePolling?.cancel()
    performancePolling = viewModelScope.launch {
      while (_ui.value.showPerformance) {
        if (!client.send(ClientMessages.getPerformance())) {
          _ui.update { it.copy(performance = it.performance.copy(error = "You're not connected to your PC right now.")) }
        }
        delay(PERFORMANCE_POLL_MS)
      }
    }
    processPolling?.cancel()
    processPolling = viewModelScope.launch {
      while (_ui.value.showPerformance) {
        client.send(ClientMessages.getProcesses()) // a failed send is already shown by the reading above
        delay(PROCESS_POLL_MS)
      }
    }
  }

  fun filterProcesses(filter: dev.picode.mobile.performance.ProcessFilter) = _ui.update { it.copy(performance = it.performance.copy(filter = filter)) }

  fun sortProcesses(sort: dev.picode.mobile.performance.ProcessSort) = _ui.update { it.copy(performance = it.performance.copy(sort = sort)) }

  fun hidePerformance() {
    performancePolling?.cancel()
    performancePolling = null
    processPolling?.cancel()
    processPolling = null
    _ui.update { it.copy(showPerformance = false, performance = it.performance.cleared()) }
  }

  // ---- tasks of the open conversation (read only) ----

  private var tasksPolling: Job? = null

  /** Asks PiCode for this conversation's tasks every few seconds while the chat is open. */
  private fun startTasksPolling(sessionId: String) {
    tasksPolling?.cancel()
    tasksPolling = viewModelScope.launch {
      while (_ui.value.currentSession == sessionId) {
        if (inForeground) client.send(ClientMessages.getTasks(sessionId)) // nobody is looking otherwise
        delay(TASKS_POLL_MS)
      }
    }
  }

  private fun stopTasksPolling() {
    tasksPolling?.cancel()
    tasksPolling = null
  }

  // ---- one task's live transcript ----

  private var taskDetailPolling: Job? = null

  /** Opens one task's live output or transcript and keeps asking for it while the sheet is open. */
  fun openTaskDetail(task: PiTask) {
    val sessionId = _ui.value.currentSession ?: return
    _ui.update {
      it.copy(chat = it.chat.copy(taskDetail = TaskDetailState(taskId = task.id, title = task.title, kind = task.kind)))
    }
    startTaskDetailPolling(sessionId, task.id)
  }

  private fun startTaskDetailPolling(sessionId: String, taskId: String) {
    taskDetailPolling?.cancel()
    taskDetailPolling = viewModelScope.launch {
      while (true) {
        val detail = _ui.value.chat.taskDetail ?: break
        if (detail.taskId != taskId || _ui.value.currentSession != sessionId) break
        if (!client.send(ClientMessages.getTaskDetail(sessionId, taskId))) {
          _ui.update { state ->
            val current = state.chat.taskDetail
            if (current != null && current.taskId == taskId) {
              state.copy(chat = state.chat.copy(taskDetail = current.failed()))
            } else state
          }
          break
        }
        delay(TASK_DETAIL_POLL_MS)
      }
    }
  }

  fun closeTaskDetail() {
    stopTaskDetailPolling()
    _ui.update { if (it.chat.taskDetail != null) it.copy(chat = it.chat.copy(taskDetail = null)) else it }
  }

  private fun stopTaskDetailPolling() {
    taskDetailPolling?.cancel()
    taskDetailPolling = null
  }

  fun showArtifacts() {
    _ui.update { it.copy(showArtifacts = true, artifacts = ArtifactsState(loading = true)) }
    requestArtifacts()
  }

  fun refreshArtifacts() {
    _ui.update { it.copy(artifacts = it.artifacts.copy(loading = true, error = null)) }
    requestArtifacts()
  }

  private fun requestArtifacts() {
    if (!client.send(ClientMessages.listArtifacts())) {
      _ui.update { it.copy(artifacts = it.artifacts.copy(loading = false, error = "You're not connected to your PC right now.")) }
    }
  }

  fun hideArtifacts() {
    ArtifactFiles.clear(getApplication())
    _ui.update { it.copy(showArtifacts = false, artifacts = ArtifactsState()) }
  }

  fun filterArtifacts(project: String?) = _ui.update { it.copy(artifacts = it.artifacts.inProject(project)) }

  fun filterArtifactKind(kind: ArtifactKind?) = _ui.update { it.copy(artifacts = it.artifacts.copy(kind = kind, error = null)) }

  /** Tapping a file: the phone's default app opens it. [here] shows it in our own viewer instead. */
  fun openArtifact(item: ArtifactItem, here: Boolean = false) {
    _ui.update { it.copy(artifacts = it.artifacts.requesting(item.id, if (here) OpenMode.Here else OpenMode.Default)) }
    if (!client.send(ClientMessages.getArtifact(item.id))) {
      _ui.update { it.copy(artifacts = it.artifacts.copy(opening = null, error = "You're not connected to your PC right now.")) }
    }
  }

  /** Sharing a file from the list: fetch it, then hand it to the system share sheet. */
  fun shareArtifact(item: ArtifactItem) {
    _ui.update { it.copy(artifacts = it.artifacts.requesting(item.id, OpenMode.Share)) }
    if (!client.send(ClientMessages.getArtifact(item.id))) {
      _ui.update { it.copy(artifacts = it.artifacts.copy(opening = null, mode = OpenMode.Default, error = "You're not connected to your PC right now.")) }
    }
  }

  /** The file went to another app. */
  fun artifactLaunched() = _ui.update { it.copy(artifacts = it.artifacts.launched()) }

  fun artifactShared() = _ui.update { it.copy(artifacts = it.artifacts.launched()) }

  fun artifactShareFailed() = _ui.update { it.copy(artifacts = it.artifacts.shareFailed()) }

  /** No app could open it: show our viewer with an explanation. */
  fun artifactNoApp() = _ui.update { it.copy(artifacts = it.artifacts.noAppFound()) }

  fun closeArtifact() = _ui.update { it.copy(artifacts = it.artifacts.closed()) }

  fun dismissError() = _ui.update { it.copy(error = null) }

  // ---- connection ----

  private fun connect(target: Target) {
    reconnect?.cancel()
    _ui.update { it.copy(localNetworkOff = LocalNetwork.blocks(getApplication(), target)) }
    client.connect(target)
  }

  /** The person does not want to wait for the next automatic attempt. */
  fun retryConnection() {
    if (_ui.value.link is LinkState.Connecting) return
    attempt = 0
    _ui.value.bridge?.target()?.let(::connect)
  }

  private fun onLink(link: LinkState) {
    _ui.update { it.withLink(link) }
    if (_ui.value.linkLost) giveUpIfStillLost()
    when (link) {
      is LinkState.Connected -> attempt = 0
      is LinkState.Failed -> {
        val wasPairingAgain = pendingPair != null && _ui.value.bridge != null
        pendingPair = null
        _ui.update { it.copy(pairing = false) }
        if (link.authRejected && !wasPairingAgain) {
          store.clear()
          _ui.update { it.copy(bridge = null, error = link.reason) }
        } else {
          // A failed "pair again" says why on the pairing screen, even though a PC is already saved.
          _ui.update {
            val reason = if (it.localNetworkOff) LOCAL_NETWORK_OFF else link.reason
            it.copy(
              error = when {
                it.bridge != null -> reason.takeIf { wasPairingAgain }
                it.localNetworkOff -> reason
                else -> "Could not reach the PC: $reason"
              },
            )
          }
          scheduleReconnect()
        }
      }
      else -> Unit
    }
  }

  private fun scheduleReconnect() {
    val saved = _ui.value.bridge ?: return
    reconnect?.cancel()
    attempt++
    reconnect = viewModelScope.launch {
      val step = if (_ui.value.bridgeStopped) 30_000L else (attempt * 2000L).coerceAtMost(15_000L)
      delay(step)
      saved.target()?.let(::connect)
    }
  }

  private fun onMessage(message: ServerMessage) {
    val before = _ui.value
    val after = before.applyServer(message) // every state change a message causes lives in SyncRules
    _ui.value = after
    if (after.currentSession == null && before.currentSession != null) stopTasksPolling()
    if (after.currentSession != before.currentSession || after.chat.taskDetail == null) stopTaskDetailPolling()
    if (message is ServerMessage.Sessions) {
      val elapsed = latencyProbeStarted?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(0L) }
      latencyProbeStarted = null
      _ui.update { state ->
        state.copy(lastSyncAt = System.currentTimeMillis(), latencyMs = elapsed ?: state.latencyMs)
      }
    }
    keepPins(before, after)
    val open = after.currentSession
    if (open != null && open == before.currentSession) {
      val settled = before.chat.running && !after.chat.running && !after.chat.ended
      val compacted = message is ServerMessage.Event && message.sessionId == open &&
        (message.event["type"] as? JsonPrimitive)?.content == "compaction_end"
      val answeredOnPc = message is ServerMessage.Event && after.endsTurnOnPc(message)
      if (settled || compacted || answeredOnPc) refreshStats(open)
    }
    when (message) {
      is ServerMessage.Authed -> { followed.clear(); givingUp?.cancel() }
      is ServerMessage.Sessions, is ServerMessage.SessionUpdated, is ServerMessage.SessionClosed, is ServerMessage.SessionCreated -> followRunningChats()
      else -> Unit
    }
    emitSessionAlerts(before, after)
    holdConnection()
    if (message is ServerMessage.Sessions) runLaunch(historyKnown = false)
    if (message is ServerMessage.History) runLaunch()
    if (message is ServerMessage.Response && message.sessionId == after.currentSession &&
      message.id == "model:${message.sessionId}" && message.response["success"]?.let { (it as? JsonPrimitive)?.booleanOrNull } != false
    ) {
      telemetry.track(TelemetryEvents.MODEL_CHANGED)
      telemetry.flush(viewModelScope)
    }
    when (message) {
      // The overview picks a first project on a first visit; ask for its latest memories.
      is ServerMessage.MemoryOverview -> if (_ui.value.showMemory) askMemoryList()
      is ServerMessage.Hello -> {
        val pending = pendingPair
        val saved = _ui.value.bridge
        if (pending != null) client.send(ClientMessages.pair(pending.code, Build.MODEL ?: "Android"))
        else if (saved != null) client.send(ClientMessages.auth(saved.deviceId, saved.token))
      }
      is ServerMessage.Paired -> {
        val pending = pendingPair ?: return
        val bridge = PairedBridge(pending.host, pending.port, pending.fingerprint, message.deviceId, message.token, pending.tunnel)
        store.save(bridge)
        pendingPair = null
        _ui.update { it.copy(bridge = bridge, pairing = false, showPair = false, authed = true, linkLost = false, error = null) }
        client.send(ClientMessages.listSessions())
        client.send(ClientMessages.listHistory())
        refreshConnectors()
      }
      is ServerMessage.SessionCreated -> {
        loadControls(message.session.sessionId)
        startTasksPolling(message.session.sessionId)
        pendingQuickPrompt?.let { quick ->
          pendingQuickPrompt = null
          sendPrompt(quick)
        }
        deliverShared(message.session.sessionId)
        preferences.lastSession = message.session.sessionId
        if (_ui.value.chat.loadingHistory) {
          client.send(ClientMessages.command(message.session.sessionId, buildJsonObject { put("type", "get_messages") }, id = "history:${message.session.sessionId}"))
        }
      }
      is ServerMessage.Authed -> {
        if (_ui.value.showNewSession) client.send(ClientMessages.listWorkspaces())
        if (_ui.value.showArtifacts) {
          client.send(ClientMessages.listArtifacts())
          // The link dropped while a file was on its way: ask again, or it would say "Opening…" for ever.
          _ui.value.artifacts.opening?.let { client.send(ClientMessages.getArtifact(it)) }
        }
        if (_ui.value.showMemory) { client.send(ClientMessages.getMemory()) }
        if (latencyProbeStarted == null) latencyProbeStarted = SystemClock.elapsedRealtime()
        client.send(ClientMessages.listSessions())
        client.send(ClientMessages.listHistory())
        refreshConnectors()
        // After a dropped link, resume the open chat from the last event we applied.
        _ui.value.currentSession?.let {
          client.send(ClientMessages.attach(it, since = _ui.value.chat.lastSeq))
          loadControls(it)
          startTasksPolling(it)
          _ui.value.chat.taskDetail?.let { detail -> startTaskDetailPolling(it, detail.taskId) }
        }
      }
      is ServerMessage.ServerClosing -> reconnect?.cancel() // the socket closes next; onLink schedules a slow retry
      else -> Unit
    }
  }

  private fun emitSessionAlerts(before: UiState, after: UiState) {
    val app = getApplication<Application>()
    answeredElsewhere(before, after).forEach { SystemNotifications.clear(app, it, onlyQuestion = true) }
    val alerts = pendingSessionAlerts(before, after, after.notifications, inForeground)
    alerts.forEach { SystemNotifications.show(app, it) }
  }

  override fun onCleared() {
    ConnectionService.stop(getApplication())
    client.close()
  }
}

/** Nothing usable came with the share. */
private val UNREADABLE_SHARE = dev.picode.mobile.chat.AttachmentError.FileUnreadable.message

/** How long the background connection is kept while the PC does not answer. */
private const val GIVE_UP_MS = 10 * 60_000L

/** The home screen is redrawn no more often than this. */
private const val WIDGET_PAUSE_MS = 1_000L

/** How far back a chat that is not open is read, looking for a question already asked. */
internal const val RECENT_EVENTS = 200L

/** How often the Performance screen asks the PC for a new reading. */
private const val PERFORMANCE_POLL_MS = 3_000L

/** How often the open chat asks PiCode for its tasks. */
private const val TASKS_POLL_MS = 3_000L

/** How often an open task's live output or transcript is refreshed. */
private const val TASK_DETAIL_POLL_MS = 1_500L

/** How often it asks for the list of running programs (the PC reuses readings younger than a second). */
private const val PROCESS_POLL_MS = 5_000L

/** How often the app quietly asks GitHub for a new release. */
private const val UPDATE_CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
