package dev.picode.mobile

import android.app.Application
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.picode.mobile.artifacts.ArtifactsState
import dev.picode.mobile.artifacts.OpenMode
import dev.picode.mobile.artifacts.closed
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
import dev.picode.mobile.net.BridgeClient
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.net.Target
import dev.picode.mobile.protocol.ClientMessages
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.protocol.ArtifactItem
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.PairingPayload
import dev.picode.mobile.protocol.PairingUri
import dev.picode.mobile.protocol.ServerMessage
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.ui.artifacts.ArtifactFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Owns the bridge connection and everything the screens show. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
  private val store = CredentialStore(app)
  private val onboarding = OnboardingStore(app)
  private val preferences = dev.picode.mobile.data.PreferencesStore(app)
  private val client = BridgeClient()
  private val _ui = MutableStateFlow(UiState())
  val ui: StateFlow<UiState> = _ui.asStateFlow()

  /** Set only while pairing; null when we reconnect with a stored token. */
  private var pendingPair: PairingPayload? = null
  private var reconnect: Job? = null
  private var attempt = 0
  private var attachmentSeq = 0


  init {
    _ui.update { it.copy(onboarded = onboarding.done, animations = preferences.animations) }
    viewModelScope.launch { client.messages.collect(::onMessage) }
    viewModelScope.launch { client.state.collect(::onLink) }
    store.load()?.let { saved ->
      _ui.update { it.copy(bridge = saved) }
      saved.target()?.let(::connect)
    }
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
    connect(
      if (payload.tunnel) Target.Tunnel(payload.host)
      else Target.Direct(payload.host, payload.port, payload.fingerprint),
    )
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
    client.close()
    store.clear()
    pendingPair = null
    ArtifactFiles.clear(getApplication())
    _ui.value = UiState(onboarded = true, animations = preferences.animations)
  }

  /** The guide ended (finished or skipped); [pairNow] goes straight to the pairing screen. */
  fun finishOnboarding(pairNow: Boolean) {
    onboarding.done = true
    _ui.update { it.copy(onboarded = true, showPair = pairNow) }
  }

  // ---- sessions and chat ----

  /** Opens the folder picker at the allowed roots. */
  fun newSession() {
    _ui.update { it.copy(pickingFolder = true, folders = null, error = null) }
    client.send(ClientMessages.listFolders())
  }

  fun browseFolder(path: String?) { client.send(ClientMessages.listFolders(path)) }

  fun cancelFolderPicker() = _ui.update { it.copy(pickingFolder = false) }

  fun startIn(path: String) { client.send(ClientMessages.createSession(cwd = path)) }

  /** Reopen a stored conversation; its past is fetched once the new session exists (see [onMessage]). */
  fun resume(item: HistoryItem) {
    _ui.update { it.copy(resumeRequested = true) }
    client.send(ClientMessages.createSession(resumeId = item.id))
  }

  fun openSession(id: String) {
    _ui.update {
      it.copy(currentSession = id, chat = ChatState(loadingHistory = true), controls = Controls()).clearSessionExtras()
    }
    client.send(ClientMessages.attach(id, since = 0))
    // The bridge only replays what it still holds; pi's own history is the complete conversation.
    client.send(ClientMessages.command(id, buildJsonObject { put("type", "get_messages") }, id = "history:$id"))
    loadControls(id)
  }

  /** Ask pi what model and reasoning effort the session runs; the answers are routed by [applyServer]. */
  private fun loadControls(sessionId: String) {
    for ((tag, type) in listOf("state" to "get_state", "levels" to "get_available_thinking_levels", "commands" to "get_commands")) {
      client.send(ClientMessages.command(sessionId, buildJsonObject { put("type", type) }, id = "$tag:$sessionId"))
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
    client.send(ClientMessages.detach(id))
    _ui.update { it.copy(currentSession = null, chat = ChatState()).clearSessionExtras() }
    client.send(ClientMessages.listSessions())
  }

  /** Sends the draft plus any pending images/files; attachments alone are allowed (empty message). */
  fun sendPrompt(text: String) {
    val id = _ui.value.currentSession ?: return
    val attachments = _ui.value.attachments
    val message = text.trim()
    if (message.isEmpty() && attachments.isEmpty()) return
    val images = attachments.mapNotNull { it.asPromptImage() }
    val files = attachments.mapNotNull { it.asPromptFile() }
    if (!client.send(ClientMessages.prompt(id, message, images = images, attachments = files))) {
      _ui.update { it.copy(error = "Not connected.") }
    } else if (attachments.isNotEmpty()) {
      _ui.update { it.copy(attachments = emptyList()) }
    }
  }

  fun addImageAttachment(uri: Uri) {
    val key = nextAttachmentKey()
    viewModelScope.launch {
      val result = withContext(Dispatchers.IO) { AttachmentReader.readImage(getApplication(), uri, key) }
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
    _ui.update { it.copy(voiceListening = on, voiceNotice = if (on) null else it.voiceNotice) }

  fun setVoiceNotice(text: String?) =
    _ui.update { it.copy(voiceNotice = text) }

  fun abort() {
    _ui.value.currentSession?.let { client.send(ClientMessages.abort(it)) }
  }

  fun answerApproval(requestId: String, confirmed: Boolean? = null, value: String? = null, cancelled: Boolean? = null) {
    val id = _ui.value.currentSession ?: return
    client.send(ClientMessages.uiResponse(id, requestId, confirmed, value?.let(::JsonPrimitive), cancelled))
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

  fun filterArtifacts(project: String?) = _ui.update { it.copy(artifacts = it.artifacts.copy(project = project, error = null)) }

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
    client.connect(target)
  }

  private fun onLink(link: LinkState) {
    _ui.update { it.copy(link = link, authed = if (link is LinkState.Connected) it.authed else false) }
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
            it.copy(error = if (it.bridge == null) "Could not reach the PC: ${link.reason}" else link.reason.takeIf { wasPairingAgain })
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
      saved.target()?.let(client::connect)
    }
  }

  private fun onMessage(message: ServerMessage) {
    _ui.update { it.applyServer(message) } // every state change a message causes lives in SyncRules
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
        _ui.update { it.copy(bridge = bridge, pairing = false, showPair = false, authed = true, error = null) }
        client.send(ClientMessages.listSessions())
        client.send(ClientMessages.listHistory())
      }
      is ServerMessage.SessionCreated -> {
        loadControls(message.session.sessionId)
        if (_ui.value.chat.loadingHistory) {
          client.send(ClientMessages.command(message.session.sessionId, buildJsonObject { put("type", "get_messages") }, id = "history:${message.session.sessionId}"))
        }
      }
      is ServerMessage.Authed -> {
        if (_ui.value.showArtifacts) client.send(ClientMessages.listArtifacts())
        if (_ui.value.showMemory) { client.send(ClientMessages.getMemory()) }
        client.send(ClientMessages.listSessions())
        client.send(ClientMessages.listHistory())
        // After a dropped link, resume the open chat from the last event we applied.
        _ui.value.currentSession?.let {
          client.send(ClientMessages.attach(it, since = _ui.value.chat.lastSeq))
          loadControls(it)
        }
      }
      is ServerMessage.ServerClosing -> reconnect?.cancel() // the socket closes next; onLink schedules a slow retry
      else -> Unit
    }
  }

  override fun onCleared() {
    client.close()
  }
}

/** How often the Performance screen asks the PC for a new reading. */
private const val PERFORMANCE_POLL_MS = 3_000L

/** How often it asks for the list of running programs (the PC reuses readings younger than a second). */
private const val PROCESS_POLL_MS = 5_000L
