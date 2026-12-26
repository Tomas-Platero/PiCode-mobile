package dev.picode.mobile.ui.chat

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import dev.picode.mobile.ProviderHint
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.chat.AssistantMessage
import dev.picode.mobile.chat.ChatItem
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.Notice
import dev.picode.mobile.chat.NoticeLevel
import dev.picode.mobile.chat.PendingAttachment
import dev.picode.mobile.chat.ScheduledState
import dev.picode.mobile.chat.SlashCommand
import dev.picode.mobile.chat.ToolCall
import dev.picode.mobile.chat.ToolStatus
import dev.picode.mobile.chat.UserMessage
import dev.picode.mobile.connectors.ConnectorsState
import dev.picode.mobile.connectors.Issue
import dev.picode.mobile.connectors.IssuePicker
import dev.picode.mobile.connectors.IssueSource
import dev.picode.mobile.connectors.connectorTool
import dev.picode.mobile.ui.connectors.IssuePickerSheet
import dev.picode.mobile.ui.connectors.LocalConnectors
import dev.picode.mobile.ui.connectors.UserIssueCards
import dev.picode.mobile.chat.mergeVoiceDraft
import dev.picode.mobile.chat.moodFor
import dev.picode.mobile.chat.slashSuggestions
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.tasks.PiTask
import dev.picode.mobile.ui.components.PiFace
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.PiMark
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SUGGESTIONS = listOf(R.string.chat_suggest_1, R.string.chat_suggest_2, R.string.chat_suggest_3)
private val SUGGESTION_ICONS = listOf(PiGlyph.File, PiGlyph.Bug, PiGlyph.Folder)

@Composable
fun ChatScreen(
  title: String,
  state: ChatState,
  error: String?,
  link: LinkState,
  authed: Boolean,
  bridgeStopped: Boolean,
  onNewSession: () -> Unit,
  onSend: (String) -> Unit,
  onAbort: () -> Unit,
  onApproval: (id: String, confirmed: Boolean?, value: String?, cancelled: Boolean?) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  /** Model and reasoning controls; null hides them (the onboarding demo has no live session). */
  controls: Controls? = null,
  planMode: Boolean = false,
  onTogglePlan: () -> Unit = {},
  attachments: List<PendingAttachment> = emptyList(),
  connectors: ConnectorsState = ConnectorsState(),
  attachedIssues: List<Issue> = emptyList(),
  /** Issues of a prompt the PC is still putting together: the composer waits, as the prompt may come back to it. */
  sendingIssues: List<Issue> = emptyList(),
  issuePicker: IssuePicker? = null,
  onPickIssues: (IssueSource) -> Unit = {},
  onToggleIssue: (Issue) -> Unit = {},
  onCloseIssues: () -> Unit = {},
  onOpenConnectors: () -> Unit = {},
  onRemoveAttachment: (String) -> Unit = {},
  onAddImage: (Uri) -> Unit = {},
  onAddFile: (Uri) -> Unit = {},
  enhancePending: Boolean = false,
  enhancedDraft: String? = null,
  onEnhance: (String) -> Unit = {},
  onEnhancedDraftConsumed: () -> Unit = {},
  scheduled: ScheduledState = ScheduledState(),
  onRefreshScheduled: () -> Unit = {},
  onScheduleMessage: (String, Long) -> Unit = { _, _ -> },
  onCancelScheduled: (String) -> Unit = {},
  onScheduledAddedConsumed: () -> Unit = {},
  voiceEnabled: Boolean = true,
  voiceListening: Boolean = false,
  voiceTranscribing: Boolean = false,
  voiceNotice: String? = null,
  voiceTranscript: String? = null,
  voiceTranscriptFinal: Boolean = false,
  onVoiceListening: (Boolean) -> Unit = {},
  onVoiceNotice: (String?) -> Unit = {},
  onVoiceAudio: (ByteArray, Boolean) -> Unit = { _, _ -> },
  onVoiceTranscriptConsumed: () -> Unit = {},
  onOpenModels: () -> Unit = {},
  onSetModel: (ModelOption) -> Unit = {},
  onSetThinking: (String) -> Unit = {},
  onCompact: () -> Unit = {},
  providerHint: ProviderHint? = null,
  onOpenProviders: () -> Unit = {},
  onCheckAgain: () -> Unit = {},
  /** One task of this conversation opened: its live output or transcript sheet. */
  onOpenTask: (PiTask) -> Unit = {},
  onCloseTaskDetail: () -> Unit = {},
  /** The draft this conversation had last time; saved on every change so switching sessions keeps it. */
  initialDraft: String = "",
  onDraftChanged: (String) -> Unit = {},
  /** PiCode on the PC moved to another workspace while this chat stayed open. */
  workspaceNotice: Boolean = false,
  onFollowPc: () -> Unit = {},
  onKeepHere: () -> Unit = {},
  /** False when a parent already owns the back gesture (onboarding). */
  handlesBack: Boolean = true,
  /** Replaces the composer; used by the onboarding demo, where nothing can be sent. */
  demoBar: (@Composable () -> Unit)? = null,
) {
  BackHandler(enabled = handlesBack, onBack = onBack)
  val draftState = rememberSaveable { mutableStateOf(initialDraft) }
  var draft by draftState
  val setDraft: (String) -> Unit = { text ->
    draftState.value = text
    onDraftChanged(text)
  }
  var showSchedule by rememberSaveable { mutableStateOf(false) }
  val context = LocalContext.current
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()
  val motionAllowed = rememberMotionAllowed()

  val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    if (uri != null) onAddImage(uri)
  }
  val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) onAddFile(uri)
  }

  val voiceListeningState = rememberUpdatedState(onVoiceListening)
  val voiceNoticeState = rememberUpdatedState(onVoiceNotice)
  val voiceAudioState = rememberUpdatedState(onVoiceAudio)
  val voiceBase = remember { mutableStateOf("") }
  val voice = remember {
    VoiceInput(
      context = context,
      onListening = { voiceListeningState.value(it) },
      onAudio = { audio, final -> voiceAudioState.value(audio, final) },
      onNotice = { voiceNoticeState.value(it) },
    )
  }
  DisposableEffect(voice) {
    onDispose {
      voice.destroy()
      voiceListeningState.value(false)
    }
  }
  val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    if (granted) voice.toggle()
    else {
      voiceListeningState.value(false)
      voiceNoticeState.value(VoiceInput.PERMISSION_DENIED)
    }
  }
  val startVoice = {
    if (!voiceEnabled) {
      voiceNoticeState.value(null)
    } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
      voice.toggle()
    } else {
      recordPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
  }
  val toggleVoice = {
    if (voiceListening) voice.stop() else startVoice()
  }
  // Turning voice dictation off in Settings stops a recording that is already running.
  LaunchedEffect(voiceEnabled) {
    if (!voiceEnabled && voiceListening) {
      voice.stop()
      voiceListeningState.value(false)
    }
  }
  // Capture what was typed before the microphone took over; live sketches replace each other over that base.
  LaunchedEffect(voiceListening) {
    if (voiceListening) voiceBase.value = draftState.value
  }
  LaunchedEffect(voiceTranscript, voiceTranscriptFinal) {
    if (voiceTranscript != null) {
      setDraft(mergeVoiceDraft(voiceBase.value, voiceTranscript))
      if (voiceTranscriptFinal) voiceBase.value = ""
      onVoiceTranscriptConsumed()
    }
  }

  LaunchedEffect(enhancedDraft) {
    if (enhancedDraft != null) {
      setDraft(enhancedDraft)
      onEnhancedDraftConsumed()
    }
  }
  val scheduledAddedText = stringResource(R.string.schedule_added)
  LaunchedEffect(scheduled.justAdded?.id) {
    if (scheduled.justAdded != null) {
      setDraft("")
      showSchedule = false
      Toast.makeText(context, scheduledAddedText, Toast.LENGTH_SHORT).show()
      onScheduledAddedConsumed()
    }
  }

  // Follow the stream only while the reader is at the bottom; scrolling up to read stops the auto-scroll.
  var follow by remember { mutableStateOf(true) }
  LaunchedEffect(listState) {
    snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
      if (!scrolling) follow = !listState.canScrollForward
    }
  }
  val display = remember(state.items) { displayRows(state.items) }
  val tail = (state.items.lastOrNull() as? AssistantMessage)?.text?.length ?: 0
  LaunchedEffect(display.size, tail) {
    if (follow && display.isNotEmpty()) {
      listState.scrollToItem(display.lastIndex)
      listState.scrollBy(1_000_000f)
    }
  }
  // Pi celebrates for a moment when a run settles; its mood is otherwise a pure function of the state.
  var celebrate by remember { mutableStateOf(false) }
  var wasRunning by remember { mutableStateOf(false) }
  LaunchedEffect(state.running) {
    if (wasRunning && !state.running) { celebrate = true; delay(2500); celebrate = false }
    wasRunning = state.running
  }
  val mood = moodFor(state, connected = link is LinkState.Connected && authed, celebrate = celebrate)
  val showJump by remember { derivedStateOf { !follow && listState.canScrollForward } }

  Box(
    modifier.fillMaxSize()
      .background(PiCodeColors.Background)
      .pointerInput(Unit) {
        var fromEdge = false
        var dragged = 0f
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            fromEdge = offset.x <= 48.dp.toPx()
            dragged = 0f
          },
          onHorizontalDrag = { change, amount ->
            if (fromEdge) {
              dragged += amount
              change.consume()
            }
          },
          onDragEnd = {
            if (fromEdge && dragged > 96.dp.toPx()) onBack()
            fromEdge = false
            dragged = 0f
          },
          onDragCancel = { fromEdge = false; dragged = 0f },
        )
      },
  ) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
      ChatHeader(
        title = title,
        state = state,
        link = link,
        authed = authed,
        bridgeStopped = bridgeStopped,
        planMode = planMode,
        mood = mood,
        onBack = onBack,
      )

      if (workspaceNotice) {
        WorkspaceHandoffNotice(onFollowPc = onFollowPc, onKeepHere = onKeepHere)
      }

      if (controls?.noProvider == true) NoProviderNotice(providerHint, onOpenProviders, onCheckAgain)

      Box(Modifier.weight(1f).fillMaxWidth()) {
        when {
          state.items.isEmpty() && state.loadingHistory -> LoadingSkeleton()
          state.items.isEmpty() -> EmptyState(
            enabled = authed && !state.ended && controls?.noProvider != true,
            onPick = onSend,
          )
          else -> LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
          ) {
            val lastAssistantKey = state.items.lastOrNull { it is AssistantMessage && !it.streaming }?.key
            items(display, key = { it.key }) { row ->
              when (row) {
                is DisplayRow.One -> Item(
                  row.item,
                  isLast = row.item.key == lastAssistantKey,
                  onResend = { text -> if (text.isNotBlank()) { onSend(text); follow = true } },
                )
                is DisplayRow.Tools -> ToolGroupCard(row.tools)
              }
            }
          }
        }

        val jumpAction: () -> Unit = {
          follow = true
          scope.launch {
            if (display.isNotEmpty()) listState.scrollToItem(display.lastIndex)
            listState.scrollBy(1_000_000f)
          }
          Unit
        }
        JumpOverlay(
          visible = showJump,
          motionAllowed = motionAllowed,
          label = stringResource(R.string.chat_jump),
          onClick = jumpAction,
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
        )
      }

      if (error != null) {
        GlassNotice(
          text = localized(error),
          icon = PiGlyph.Warning,
          container = PiCodeColors.DangerSoft,
          content = PiCodeColors.Danger,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        )
      }

      ConnectionBanner(link, authed, bridgeStopped)

      if (voiceNotice != null) {
        GlassNotice(
          text = localized(voiceNotice),
          icon = PiGlyph.Mic,
          container = PiCodeColors.WarningSoft,
          content = PiCodeColors.ThinkingText,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        )
      }

      SessionTasksPanel(state.tasks, onOpenTask)

      if (demoBar != null) {
        demoBar()
      } else if (state.ended) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 8.dp)
            .clip(RoundedCornerShape(20.dp)).background(PiCodeColors.GlassTranslucent)
            .border(1.dp, PiCodeColors.GlassBorder, RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          PiIcon(PiGlyph.Check, PiCodeColors.Muted, 16.dp)
          Text(
            stringResource(R.string.chat_ended),
            color = PiCodeColors.Muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = onNewSession,
            enabled = authed,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = PiCodeColors.Primary, contentColor = Color.White),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
          ) { Text(stringResource(R.string.chat_new_session), style = MaterialTheme.typography.labelLarge) }
        }
      } else {
        val inputEnabled = authed && controls?.noProvider != true && sendingIssues.isEmpty()
        val suggestions = slashSuggestions(draft, controls?.commands.orEmpty())
        if (suggestions.isNotEmpty()) {
          SlashSuggestions(
            items = suggestions,
            onPick = { setDraft("/" + it.name + " ") },
            modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
          )
        }
        ComposerDock(
          draft = draft,
          onDraft = setDraft,
          running = state.running,
          inputEnabled = inputEnabled,
          canSend = inputEnabled && (draft.isNotBlank() || attachments.isNotEmpty() || attachedIssues.isNotEmpty()),
          attachments = attachments,
          onRemoveAttachment = onRemoveAttachment,
          issues = attachedIssues,
          sendingIssues = sendingIssues,
          onRemoveIssue = onToggleIssue,
          onPickIssue = connectors.issueSources.firstOrNull()?.let { first -> { onPickIssues(first) } },
          controls = controls,
          planMode = planMode,
          onTogglePlan = onTogglePlan,
          onOpenModels = onOpenModels,
          onSetModel = onSetModel,
          onSetThinking = onSetThinking,
          onCompact = onCompact,
          enhancePending = enhancePending,
          voiceEnabled = voiceEnabled,
          voiceListening = voiceListening,
          voiceTranscribing = voiceTranscribing,
          onPickImage = { imagePicker.launch("image/*") },
          onPickFile = { filePicker.launch(arrayOf("*/*")) },
          onEnhance = { onEnhance(draft) },
          onSchedule = { showSchedule = true; onRefreshScheduled() },
          onVoice = toggleVoice,
          onSend = {
            onSend(draft)
            setDraft("")
            follow = true
          },
          onAbort = onAbort,
        )
      }
    }
  }

  state.approval?.let { ApprovalDialog(it, onApproval) }
  if (showSchedule) {
    ScheduleSheet(
      initialMessage = draft,
      scheduled = scheduled,
      onDismiss = { showSchedule = false },
      onSchedule = onScheduleMessage,
      onCancelScheduled = onCancelScheduled,
    )
  }
  issuePicker?.let { picker ->
    IssuePickerSheet(
      picker = picker,
      sources = connectors.issueSources,
      chosen = attachedIssues,
      hint = connectors.hint,
      onSource = onPickIssues,
      onToggle = onToggleIssue,
      onOpenOnPc = onOpenConnectors,
      onDismiss = onCloseIssues,
    )
  }
  state.taskDetail?.let { TaskDetailSheet(detail = it, onClose = onCloseTaskDetail) }
}

// ---- header ----

@Composable
private fun ChatHeader(
  title: String,
  state: ChatState,
  link: LinkState,
  authed: Boolean,
  bridgeStopped: Boolean,
  planMode: Boolean,
  mood: dev.picode.mobile.chat.PiMood,
  onBack: () -> Unit,
) {
  val backLabel = stringResource(R.string.action_back)
  Row(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(40.dp).clip(CircleShape).background(PiCodeColors.GlassTranslucent)
        .border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape)
        .semantics { contentDescription = backLabel }
        .clickable(onClick = onBack),
      contentAlignment = Alignment.Center,
    ) { PiIcon(PiGlyph.Back, PiCodeColors.Foreground, 20.dp) }

    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val statusLabel =
        when {
          bridgeStopped -> stringResource(R.string.conn_stopped)
          link is LinkState.Connected && authed -> stringResource(if (state.running) R.string.session_working else R.string.session_idle)
          link is LinkState.Failed -> stringResource(R.string.conn_offline)
          else -> stringResource(R.string.status_connecting)
        }
      val statusColor =
        when {
          bridgeStopped || link is LinkState.Failed -> PiCodeColors.Danger
          link is LinkState.Connected && authed -> if (state.running) PiCodeColors.Accent else PiCodeColors.Added
          else -> PiCodeColors.Accent
        }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(statusColor))
        Text(statusLabel, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (planMode) {
          val badgeShape = RoundedCornerShape(50)
          Text(
            stringResource(R.string.controls_plan),
            color = PiCodeColors.Accent,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(badgeShape).background(PiCodeColors.Accent.copy(alpha = 0.16f))
              .border(1.dp, PiCodeColors.Accent.copy(alpha = 0.4f), badgeShape)
              .padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }
      }
    }

    Box(
      Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(PiCodeColors.Surface)
        .border(1.dp, PiCodeColors.Border, RoundedCornerShape(16.dp)),
      contentAlignment = Alignment.Center,
    ) {
      PiMark(size = 36.dp, mood = mood, waveOnStart = false)
    }
  }
}

@Composable
private fun WorkspaceHandoffNotice(onFollowPc: () -> Unit, onKeepHere: () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 6.dp).clip(shape)
      .background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(stringResource(R.string.chat_workspace_changed), color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodySmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
      TextButton(onClick = onKeepHere) { Text(stringResource(R.string.chat_keep_here), color = PiCodeColors.Muted) }
      val ctaShape = RoundedCornerShape(9.dp)
      Box(
        Modifier.clip(ctaShape).background(PiCodeColors.Primary).clickable(onClick = onFollowPc).padding(horizontal = 12.dp, vertical = 7.dp),
      ) { Text(stringResource(R.string.chat_follow_pc), color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }
    }
  }
}

// ---- messages ----

private sealed interface DisplayRow {
  val key: String
  data class One(val item: ChatItem) : DisplayRow {
    override val key: String get() = item.key
  }
  data class Tools(val tools: List<ToolCall>) : DisplayRow {
    override val key: String get() = "tools:" + tools.first().key
  }
}

/** Consecutive tool calls collapse into one accordion; an isolated call keeps its own row. */
private fun displayRows(items: List<ChatItem>): List<DisplayRow> {
  val rows = ArrayList<DisplayRow>()
  var i = 0
  while (i < items.size) {
    val item = items[i]
    if (item is ToolCall) {
      var j = i + 1
      while (j < items.size && items[j] is ToolCall) j++
      val group = items.subList(i, j).filterIsInstance<ToolCall>()
      rows.add(if (group.size >= 2) DisplayRow.Tools(group) else DisplayRow.One(item))
      i = j
    } else {
      rows.add(DisplayRow.One(item))
      i++
    }
  }
  return rows
}

@Composable
private fun Item(item: ChatItem, isLast: Boolean, onResend: (String) -> Unit) {
  when (item) {
    is UserMessage -> UserBubble(item, onResend = onResend)
    is AssistantMessage -> AssistantBlock(item, isLast, onResend = onResend)
    is ToolCall -> ToolCard(item)
    is Notice -> {
      val (icon, container, content) = when (item.level) {
        NoticeLevel.Info -> Triple(PiGlyph.Info, PiCodeColors.GlassTranslucent, PiCodeColors.Muted)
        NoticeLevel.Warning -> Triple(PiGlyph.Warning, PiCodeColors.WarningSoft, PiCodeColors.ThinkingText)
        NoticeLevel.Error -> Triple(PiGlyph.Error, PiCodeColors.DangerSoft, PiCodeColors.Danger)
      }
      GlassNotice(localized(item.text), icon, container, content, Modifier.fillMaxWidth())
    }
  }
}

@Composable
private fun UserBubble(message: UserMessage, onResend: (String) -> Unit) {
  var menu by remember(message.key) { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val maxBubble = maxWidth * 0.82f
    Box(Modifier.align(Alignment.CenterEnd).widthIn(max = maxBubble)) {
      val shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
      Column(
        Modifier.clip(shape)
          .background(Brush.linearGradient(listOf(PiCodeColors.UserBubbleStart, PiCodeColors.UserBubbleEnd)))
          .border(1.dp, PiCodeColors.GlassBorder, shape)
          .combinedClickable(onClick = {}, onLongClick = { if (message.text.isNotBlank()) menu = true })
          .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (message.images.isNotEmpty()) ChatImages(message.images, size = 160.dp)
        if (message.files.isNotEmpty()) UserFileCards(message.files)
        if (message.issues.isNotEmpty()) UserIssueCards(message.issues)
        if (message.text.isNotBlank()) {
          Text(
            message.text,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = Color(0xFFF8FAFC),
          )
        }
      }
      DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.chat_copy_message)) },
          onClick = {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.text))) }
            menu = false
          },
        )
        DropdownMenuItem(
          text = { Text(stringResource(R.string.chat_resend)) },
          onClick = { menu = false; onResend(message.text) },
        )
      }
    }
  }
}

@Composable
private fun AssistantBlock(message: AssistantMessage, isLast: Boolean, onResend: (String) -> Unit) {
  var menu by remember { mutableStateOf(false) }
  var copied by remember(message.key) { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  LaunchedEffect(copied) {
    if (copied) {
      delay(1600)
      copied = false
    }
  }
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    PiFace(Modifier.padding(top = 3.dp), size = 28.dp)
    Box(Modifier.weight(1f)) {
      Column(
        Modifier.fillMaxWidth().combinedClickable(
          onClick = {},
          onLongClick = { if (message.text.isNotBlank()) menu = true },
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (message.thinking.isNotBlank()) ThinkingCard(message)
        if (message.text.isNotEmpty()) {
          MarkdownText(
            message.text,
            textStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 25.sp, letterSpacing = 0.1.sp),
          )
          if (message.streaming) StreamingCursor()
        } else if (message.streaming && message.thinking.isBlank() && message.images.isEmpty()) {
          TypingDots()
        }
        if (message.images.isNotEmpty()) ChatImages(message.images)
        if (!message.streaming && message.text.isNotBlank() && isLast) {
          val copyLabel = stringResource(if (copied) R.string.action_copied else R.string.action_copy)
          Box(
            Modifier.size(30.dp).clip(CircleShape)
              .semantics { contentDescription = copyLabel }
              .clickable {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.text))) }
                copied = true
              },
            contentAlignment = Alignment.Center,
          ) {
            if (copied) {
              PiIcon(PiGlyph.Check, PiCodeColors.Added, 15.dp)
            } else {
              PiIcon(PiGlyph.Copy, PiCodeColors.Muted, 15.dp)
            }
          }
        }
      }
      DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(
          text = { Text(stringResource(R.string.chat_copy_message)) },
          onClick = {
            scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.text))) }
            menu = false
          },
        )
        if (message.text.isNotBlank()) {
          DropdownMenuItem(
            text = { Text(stringResource(R.string.chat_resend)) },
            onClick = { menu = false; onResend(message.text) },
          )
        }
      }
    }
  }
}

@Composable
private fun StreamingCursor() {
  val motion = rememberMotionAllowed()
  if (motion) {
    val transition = rememberInfiniteTransition(label = "cursor")
    val alpha by transition.animateFloat(
      0.25f, 1f,
      infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
      label = "cursorAlpha",
    )
    CursorBar(alpha)
  } else {
    CursorBar(0.8f)
  }
}

@Composable
private fun CursorBar(alpha: Float) {
  Box(
    Modifier.padding(top = 1.dp).width(2.5.dp).height(18.dp).clip(RoundedCornerShape(50))
      .background(PiCodeColors.Accent.copy(alpha = alpha)),
  )
}

@Composable
private fun TypingDots() {
  val motion = rememberMotionAllowed()
  if (motion) {
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(
      0f, (2 * PI).toFloat(),
      infiniteRepeatable(tween(1200, easing = LinearEasing)),
      label = "typingPhase",
    )
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      repeat(3) { index ->
        val alpha = 0.25f + 0.75f * ((sin(phase - index * 0.9) + 1) / 2).toFloat()
        Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Accent.copy(alpha = alpha)))
      }
    }
  } else {
    Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
      repeat(3) { Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Accent.copy(alpha = 0.55f))) }
    }
  }
}

@Composable
private fun ThinkingCard(message: AssistantMessage) {
  var open by remember(message.key) { mutableStateOf(false) }
  val motion = rememberMotionAllowed()
  val pulse =
    if (motion && message.streaming) {
      val transition = rememberInfiniteTransition(label = "thinking")
      transition.animateFloat(
        0.35f, 1f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "thinkingPulse",
      ).value
    } else 0.7f
  Column(Modifier.fillMaxWidth()) {
    Row(
      Modifier.clip(RoundedCornerShape(8.dp)).clickable { open = !open }.padding(vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        stringResource(if (message.streaming && message.text.isEmpty()) R.string.chat_thinking else R.string.chat_thought),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.bodyMedium,
      )
      if (message.streaming) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(PiCodeColors.Accent.copy(alpha = pulse)))
      }
      PiIcon(if (open) PiGlyph.ChevronDown else PiGlyph.ChevronRight, PiCodeColors.Muted.copy(alpha = 0.8f), 15.dp)
    }
    if (open) {
      Text(
        message.thinking,
        color = PiCodeColors.Muted.copy(alpha = 0.85f),
        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
        modifier = Modifier.padding(start = 2.dp, top = 2.dp, bottom = 6.dp, end = 8.dp),
      )
    }
  }
}

@Composable
private fun JumpOverlay(visible: Boolean, motionAllowed: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  if (motionAllowed) {
    AnimatedVisibility(
      visible = visible,
      modifier = modifier,
      enter = fadeIn(tween(180)) + slideInVertically { it / 2 },
      exit = fadeOut(tween(140)),
    ) { JumpPill(label, onClick) }
  } else if (visible) {
    JumpPill(label, onClick, modifier)
  }
}

@Composable
private fun JumpPill(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val shape = RoundedCornerShape(50)
  Box(
    modifier.shadow(12.dp, shape, clip = false).clip(shape).background(PiCodeColors.GlassStrong)
      .border(1.dp, PiCodeColors.GlassBorder, shape).clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 9.dp),
  ) {
    Text(label, color = PiCodeColors.Foreground, style = MaterialTheme.typography.labelMedium)
  }
}

// ---- loading and empty states ----

@Composable
private fun LoadingSkeleton() {
  val motion = rememberMotionAllowed()
  if (motion) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
      0.45f, 0.9f,
      infiniteRepeatable(tween(900), RepeatMode.Reverse),
      label = "skeletonAlpha",
    )
    SkeletonBody(PiCodeColors.Skeleton.copy(alpha = PiCodeColors.Skeleton.alpha * (0.55f + 0.45f * alpha)))
  } else {
    SkeletonBody(PiCodeColors.Skeleton)
  }
}

@Composable
private fun SkeletonBody(color: Color) {
  Column(
    Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 16.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    Box(Modifier.align(Alignment.End).fillMaxWidth(0.62f).height(58.dp).clip(RoundedCornerShape(22.dp)).background(color))
    SkeletonAssistantLines(color)
    Box(Modifier.align(Alignment.End).fillMaxWidth(0.48f).height(46.dp).clip(RoundedCornerShape(22.dp)).background(color))
    SkeletonAssistantLines(color)
  }
}

@Composable
private fun SkeletonAssistantLines(color: Color) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(color))
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(3) { index ->
        Box(
          Modifier.fillMaxWidth(listOf(0.92f, 0.98f, 0.6f)[index]).height(14.dp)
            .clip(RoundedCornerShape(7.dp)).background(color),
        )
      }
    }
  }
}

@Composable
private fun EmptyState(enabled: Boolean, onPick: (String) -> Unit) {
  Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Box(Modifier.size(140.dp), contentAlignment = Alignment.Center) {
      PiMark(size = 100.dp)
    }
    Spacer(Modifier.size(8.dp))
    Text(
      stringResource(R.string.chat_empty_title),
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
    )
    Spacer(Modifier.size(20.dp))
    Column(
      Modifier.widthIn(max = 380.dp).fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SUGGESTIONS.forEachIndexed { index, id ->
        val suggestion = stringResource(id)
        SuggestionCard(
          icon = SUGGESTION_ICONS.getOrElse(index) { PiGlyph.Sparkle },
          text = suggestion,
          enabled = enabled,
          onClick = { onPick(suggestion) },
        )
      }
    }
  }
}

@Composable
private fun SuggestionCard(icon: PiGlyph, text: String, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.OverlaySurface.copy(alpha = if (enabled) 0.05f else 0.025f))
      .border(1.dp, PiCodeColors.GlassBorder, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(CircleShape).background(PiCodeColors.Accent.copy(alpha = 0.15f)),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, if (enabled) PiCodeColors.Accent else PiCodeColors.Disabled, 18.dp) }
    Text(
      text,
      color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    PiIcon(PiGlyph.ChevronRight, if (enabled) PiCodeColors.Accent else PiCodeColors.Disabled, 18.dp)
  }
}

// ---- tool cards ----

@Composable
private fun describe(tool: ToolCall): Pair<String, String> {
  connectorTool(tool.name, LocalConnectors.current)?.let { known ->
    // A search text or a path reads well next to the action; raw JSON waits in the opened card.
    val detail = tool.args.takeUnless { it.startsWith("{") }.orEmpty()
    return known.connector to if (detail.isBlank()) known.action else "${known.action} · $detail"
  }
  return when (tool.name) {
    "bash" -> stringResource(R.string.tool_ran) to "$ ${tool.args}"
    "read" -> stringResource(R.string.tool_read) to tool.args
    "write" -> stringResource(R.string.tool_wrote) to tool.args
    "edit" -> stringResource(R.string.tool_edited) to tool.args
    "grep", "find", "ls" -> tool.name.replaceFirstChar { it.uppercase() } to tool.args
    else -> tool.name to tool.args
  }
}

private fun toolIcon(name: String): PiGlyph =
  if (connectorTool(name) != null) PiGlyph.Plug else when (name) {
    "bash" -> PiGlyph.Terminal
    "read" -> PiGlyph.Book
    "write" -> PiGlyph.FilePlus
    "edit" -> PiGlyph.Pencil
    "grep", "find" -> PiGlyph.Search
    "ls" -> PiGlyph.Folder
    else -> PiGlyph.Cube
  }

@Composable
private fun ToolGroupCard(tools: List<ToolCall>) {
  var expanded by remember(tools.first().key + ":" + tools.size) { mutableStateOf(false) }
  val running = tools.any { it.status == ToolStatus.Running }
  val failed = tools.any { it.status == ToolStatus.Failed }
  val totalMs = tools.mapNotNull { it.durationMs }.takeIf { it.isNotEmpty() }?.sum()
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface)
      .border(1.dp, PiCodeColors.Border, shape),
  ) {
    Row(
      Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 12.dp, vertical = 9.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PiIcon(PiGlyph.Cube, PiCodeColors.Muted, 16.dp)
      Text(
        buildString {
          append(stringResource(R.string.chat_tool_group, tools.size))
          if (totalMs != null) append(" · $totalMs ms")
        },
        style = CodeTextStyle,
        color = PiCodeColors.Foreground.copy(alpha = 0.9f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      when {
        running -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
        failed -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Danger))
        else -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Added))
      }
      PiIcon(if (expanded) PiGlyph.ChevronDown else PiGlyph.ChevronRight, PiCodeColors.Muted, 16.dp)
    }
    if (expanded) {
      Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        tools.forEach { tool -> ToolCard(tool) }
      }
    }
  }
}

@Composable
private fun ToolCard(tool: ToolCall) {
  var expanded by remember(tool.key) { mutableStateOf(false) }
  var copied by remember(tool.key) { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val (verb, target) = describe(tool)
  val output = tool.output.orEmpty().trimEnd()
  val connectorArgs = tool.args.takeIf { it.startsWith("{") && it.length > 2 && connectorTool(tool.name) != null }
  val expandable = output.isNotEmpty() || tool.images.isNotEmpty() || connectorArgs != null

  Column(Modifier.fillMaxWidth()) {
    Row(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = expandable) { expanded = !expanded }
        .padding(vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      PiIcon(toolIcon(tool.name), PiCodeColors.Muted, 16.dp)
      Text(
        if (target.isNotBlank()) "$verb · $target" else verb,
        style = MaterialTheme.typography.bodyMedium,
        color = PiCodeColors.Muted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        when (tool.status) {
          ToolStatus.Running -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
          ToolStatus.Done -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Added))
          ToolStatus.Failed -> Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Danger))
        }
        tool.durationMs?.let { Text("$it ms", color = PiCodeColors.Disabled, style = dev.picode.mobile.ui.theme.NumericTextStyle) }
        if (expandable) PiIcon(if (expanded) PiGlyph.ChevronDown else PiGlyph.ChevronRight, PiCodeColors.Muted, 15.dp)
      }
    }

    if (expanded) {
      Column(Modifier.padding(start = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        connectorArgs?.let { Text(it, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = 6, overflow = TextOverflow.Ellipsis) }
        if (output.isNotEmpty()) {
          val panelShape = RoundedCornerShape(12.dp)
          Column(
            Modifier.fillMaxWidth().clip(panelShape).background(PiCodeColors.CodePanel)
              .border(1.dp, PiCodeColors.GlassBorder, panelShape).padding(10.dp),
          ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
              Box(
                Modifier.clip(RoundedCornerShape(50)).clickable {
                  scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("tool output", output))) }
                  copied = true
                }.padding(horizontal = 8.dp, vertical = 3.dp),
              ) {
                Text(
                  stringResource(if (copied) R.string.action_copied else R.string.action_copy),
                  color = PiCodeColors.Accent,
                  style = MaterialTheme.typography.labelSmall,
                )
              }
            }
            Box(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
              Text(
                output,
                style = CodeTextStyle,
                color = PiCodeColors.Foreground,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
              )
            }
          }
        }
        if (tool.images.isNotEmpty()) ChatImages(tool.images, size = 120.dp)
      }
    }
  }
}

// ---- connection, approval and provider notices ----

@Composable
private fun ConnectionBanner(link: LinkState, authed: Boolean, bridgeStopped: Boolean) {
  val modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp)
  when {
    bridgeStopped -> GlassNotice(
      text = stringResource(R.string.chat_bridge_stopped),
      icon = PiGlyph.Warning,
      container = PiCodeColors.DangerSoft,
      content = PiCodeColors.Danger,
      modifier = modifier,
    )
    link is LinkState.Connected && authed -> Unit
    link is LinkState.Failed && link.authRejected -> GlassNotice(
      text = link.reason,
      icon = PiGlyph.Warning,
      container = PiCodeColors.DangerSoft,
      content = PiCodeColors.Danger,
      modifier = modifier,
    )
    link is LinkState.Failed -> GlassNotice(
      text = stringResource(R.string.chat_offline),
      icon = PiGlyph.Plug,
      container = PiCodeColors.WarningSoft,
      content = PiCodeColors.ThinkingText,
      modifier = modifier,
    )
    else -> GlassNotice(
      text = stringResource(R.string.status_connecting),
      icon = PiGlyph.Plug,
      container = PiCodeColors.GlassTranslucent,
      content = PiCodeColors.Muted,
      modifier = modifier,
    )
  }
}

@Composable
private fun ApprovalPill(
  label: String,
  primary: Boolean,
  container: Color = PiCodeColors.Primary,
  content: Color = Color.White,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(12.dp)
  Box(
    Modifier.clip(shape)
      .background(if (primary) SolidColor(PiCodeColors.Primary) else SolidColor(PiCodeColors.Surface))
      .border(1.dp, if (primary) PiCodeColors.Primary else PiCodeColors.Danger.copy(alpha = 0.45f), shape)
      .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
    contentAlignment = Alignment.Center,
  ) { Text(label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ApprovalDialog(approval: Approval, onAnswer: (String, Boolean?, String?, Boolean?) -> Unit) {
  var text by remember(approval.id) { mutableStateOf("") }
  val icon = when (approval.method) {
    "confirm" -> PiGlyph.Shield
    "select" -> PiGlyph.List
    else -> PiGlyph.Pencil
  }
  AlertDialog(
    onDismissRequest = { onAnswer(approval.id, null, null, true) },
    shape = RoundedCornerShape(28.dp),
    containerColor = PiCodeColors.Glass,
    titleContentColor = PiCodeColors.Foreground,
    textContentColor = PiCodeColors.Foreground,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PiIcon(icon, PiCodeColors.Accent, 22.dp)
        Text(approval.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        approval.message?.takeIf { it.isNotBlank() }?.let { message ->
          val insetShape = RoundedCornerShape(14.dp)
          Text(
            message,
            style = CodeTextStyle,
            color = PiCodeColors.Muted,
            modifier = Modifier.fillMaxWidth().clip(insetShape).background(PiCodeColors.GlassField)
              .border(1.dp, PiCodeColors.GlassBorder, insetShape).padding(12.dp),
          )
        }
        if (approval.method == "select") {
          approval.options.forEach { option ->
            val optionShape = RoundedCornerShape(14.dp)
            Row(
              Modifier.fillMaxWidth().clip(optionShape).background(PiCodeColors.OverlaySurface)
                .border(1.dp, PiCodeColors.GlassBorder, optionShape)
                .clickable { onAnswer(approval.id, null, option, null) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              PiIcon(PiGlyph.ChevronRight, PiCodeColors.Accent, 18.dp)
              Text(option, style = MaterialTheme.typography.bodyLarge)
            }
          }
        }
        if (approval.method == "input" || approval.method == "editor") {
          OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
              focusedBorderColor = PiCodeColors.Accent,
              unfocusedBorderColor = PiCodeColors.GlassBorderStrong,
              focusedContainerColor = PiCodeColors.GlassField,
              unfocusedContainerColor = PiCodeColors.GlassField,
              cursorColor = PiCodeColors.Accent,
              focusedTextColor = PiCodeColors.Foreground,
              unfocusedTextColor = PiCodeColors.Foreground,
            ),
          )
        }
      }
    },
    confirmButton = {
      when (approval.method) {
        "confirm" -> ApprovalPill(stringResource(R.string.action_allow), primary = true) {
          onAnswer(approval.id, true, null, null)
        }
        "input", "editor" -> ApprovalPill(stringResource(R.string.action_send), primary = true) {
          onAnswer(approval.id, null, text, null)
        }
        else -> {}
      }
    },
    dismissButton = {
      val label = if (approval.method == "confirm") stringResource(R.string.action_deny) else stringResource(R.string.action_cancel)
      ApprovalPill(
        label = label,
        primary = false,
        container = PiCodeColors.Danger.copy(alpha = 0.16f),
        content = PiCodeColors.Danger,
      ) {
        onAnswer(approval.id, if (approval.method == "confirm") false else null, null, if (approval.method == "confirm") null else true)
      }
    },
  )
}

/** PiCode on the PC has no AI provider yet, so nothing can be sent. Say so before the person tries, and offer the way out. */
@Composable
private fun NoProviderNotice(hint: ProviderHint?, onOpenProviders: () -> Unit, onCheckAgain: () -> Unit) {
  val shape = RoundedCornerShape(20.dp)
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clip(shape)
      .background(PiCodeColors.GlassTranslucent).border(1.dp, PiCodeColors.GlassBorder, shape).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.WarningSoft),
        contentAlignment = Alignment.Center,
      ) { PiIcon(PiGlyph.Plug, PiCodeColors.ThinkingText, 18.dp) }
      Text(stringResource(R.string.provider_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    }
    Text(stringResource(R.string.provider_body), style = MaterialTheme.typography.bodyMedium, color = PiCodeColors.Muted)
    val buttonShape = RoundedCornerShape(14.dp)
    Box(
      Modifier.fillMaxWidth().height(44.dp).clip(buttonShape)
        .background(Brush.horizontalGradient(listOf(PiCodeColors.Accent, PiCodeColors.Primary)))
        .clickable(onClick = onOpenProviders),
      contentAlignment = Alignment.Center,
    ) { Text(stringResource(R.string.provider_open), color = Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
    TextButton(onClick = onCheckAgain) { Text(stringResource(R.string.action_check_again), color = PiCodeColors.Accent) }
    when (hint) {
      ProviderHint.OpenedOnPc -> Text(stringResource(R.string.provider_opened), style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Muted)
      ProviderHint.DoItOnPc -> Text(stringResource(R.string.provider_manual), style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Danger)
      null -> Unit
    }
  }
}
