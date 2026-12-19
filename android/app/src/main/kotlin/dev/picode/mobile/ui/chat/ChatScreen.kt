package dev.picode.mobile.ui.chat

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.content.ClipData
import android.content.pm.PackageManager
import android.net.Uri
import android.speech.SpeechRecognizer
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
import dev.picode.mobile.chat.moodFor
import dev.picode.mobile.chat.slashSuggestions
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.components.PiMark
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SUGGESTIONS = listOf(R.string.chat_suggest_1, R.string.chat_suggest_2, R.string.chat_suggest_3)
private val SUGGESTION_ICONS = listOf("📝", "🐞", "🗂️")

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
  voiceListening: Boolean = false,
  voiceNotice: String? = null,
  onVoiceListening: (Boolean) -> Unit = {},
  onVoiceNotice: (String?) -> Unit = {},
  onOpenModels: () -> Unit = {},
  onSetModel: (ModelOption) -> Unit = {},
  onSetThinking: (String) -> Unit = {},
  onCompact: () -> Unit = {},
  providerHint: ProviderHint? = null,
  onOpenProviders: () -> Unit = {},
  onCheckAgain: () -> Unit = {},
  /** False when a parent already owns the back gesture (onboarding). */
  handlesBack: Boolean = true,
  /** Replaces the composer; used by the onboarding demo, where nothing can be sent. */
  demoBar: (@Composable () -> Unit)? = null,
) {
  BackHandler(enabled = handlesBack, onBack = onBack)
  val draftState = rememberSaveable { mutableStateOf("") }
  var draft by draftState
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
  val voice = remember {
    VoiceInput(
      context = context,
      onText = { text -> draftState.value = text },
      onListening = { voiceListeningState.value(it) },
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
    if (granted) voice.toggle(draftState.value)
    else {
      voiceListeningState.value(false)
      voiceNoticeState.value(VoiceInput.PERMISSION_DENIED)
    }
  }
  val startVoice = {
    when {
      !SpeechRecognizer.isRecognitionAvailable(context) -> voiceNoticeState.value(VoiceInput.NOT_AVAILABLE)
      ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
        voice.toggle(draftState.value)
      else -> recordPermission.launch(Manifest.permission.RECORD_AUDIO)
    }
  }
  val toggleVoice = {
    if (voiceListening) voice.stop() else startVoice()
  }

  LaunchedEffect(enhancedDraft) {
    if (enhancedDraft != null) {
      draftState.value = enhancedDraft
      onEnhancedDraftConsumed()
    }
  }
  val scheduledAddedText = stringResource(R.string.schedule_added)
  LaunchedEffect(scheduled.justAdded?.id) {
    if (scheduled.justAdded != null) {
      draftState.value = ""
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
  val tail = (state.items.lastOrNull() as? AssistantMessage)?.text?.length ?: 0
  LaunchedEffect(state.items.size, tail) {
    if (follow && state.items.isNotEmpty()) {
      listState.scrollToItem(state.items.lastIndex)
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
      .background(Brush.verticalGradient(listOf(PiCodeColors.Background, PiCodeColors.MidnightBottom)))
      .drawBehind {
        drawRect(
          Brush.radialGradient(
            colors = listOf(PiCodeColors.Accent.copy(alpha = 0.11f), Color.Transparent),
            center = Offset(size.width * 0.5f, 0f),
            radius = size.width * 0.95f,
          ),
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
            val lastAssistant = state.items.indexOfLast { it is AssistantMessage && !it.streaming }
            itemsIndexed(state.items, key = { _, item -> item.key }) { index, item ->
              Item(item, isLast = index == lastAssistant)
            }
          }
        }

        val jumpAction: () -> Unit = {
          follow = true
          scope.launch {
            listState.scrollToItem(state.items.lastIndex)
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
          icon = "⚠️",
          container = PiCodeColors.DangerSoft,
          content = PiCodeColors.Danger,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        )
      }

      ConnectionBanner(link, authed, bridgeStopped)

      if (voiceNotice != null) {
        GlassNotice(
          text = localized(voiceNotice),
          icon = "🎤",
          container = PiCodeColors.WarningSoft,
          content = PiCodeColors.ThinkingText,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        )
      }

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
          Text("✓", color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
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
        val inputEnabled = authed && controls?.noProvider != true
        val suggestions = slashSuggestions(draft, controls?.commands.orEmpty())
        if (suggestions.isNotEmpty()) {
          SlashSuggestions(
            items = suggestions,
            onPick = { draft = "/" + it.name + " " },
            modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp),
          )
        }
        ComposerDock(
          draft = draft,
          onDraft = { draft = it },
          running = state.running,
          inputEnabled = inputEnabled,
          canSend = inputEnabled && (draft.isNotBlank() || attachments.isNotEmpty()),
          attachments = attachments,
          onRemoveAttachment = onRemoveAttachment,
          controls = controls,
          planMode = planMode,
          onTogglePlan = onTogglePlan,
          onOpenModels = onOpenModels,
          onSetModel = onSetModel,
          onSetThinking = onSetThinking,
          onCompact = onCompact,
          enhancePending = enhancePending,
          voiceListening = voiceListening,
          onPickImage = { imagePicker.launch("image/*") },
          onPickFile = { filePicker.launch(arrayOf("*/*")) },
          onEnhance = { onEnhance(draft) },
          onSchedule = { showSchedule = true; onRefreshScheduled() },
          onVoice = toggleVoice,
          onSend = {
            onSend(draft)
            draftState.value = ""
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
    ) { Text("‹", color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleLarge) }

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
      Modifier.size(52.dp).clip(CircleShape).background(PiCodeColors.GlassTranslucent)
        .border(1.dp, PiCodeColors.GlassBorder, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        Modifier.matchParentSize().drawBehind {
          drawCircle(
            Brush.radialGradient(
              colors = listOf(PiCodeColors.Accent.copy(alpha = 0.22f), Color.Transparent),
              center = Offset(size.width / 2f, size.height / 2f),
              radius = size.width / 1.6f,
            ),
          )
        },
      )
      PiMark(size = 38.dp, mood = mood, waveOnStart = false)
    }
  }
}

// ---- messages ----

@Composable
private fun Item(item: ChatItem, isLast: Boolean) {
  when (item) {
    is UserMessage -> UserBubble(item)
    is AssistantMessage -> AssistantBlock(item, isLast)
    is ToolCall -> ToolCard(item)
    is Notice -> {
      val (icon, container, content) = when (item.level) {
        NoticeLevel.Info -> Triple("ℹ️", PiCodeColors.GlassTranslucent, PiCodeColors.Muted)
        NoticeLevel.Warning -> Triple("⚠️", PiCodeColors.WarningSoft, PiCodeColors.ThinkingText)
        NoticeLevel.Error -> Triple("❌", PiCodeColors.DangerSoft, PiCodeColors.Danger)
      }
      GlassNotice(localized(item.text), icon, container, content, Modifier.fillMaxWidth())
    }
  }
}

@Composable
private fun UserBubble(message: UserMessage) {
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val maxBubble = maxWidth * 0.84f
    Box(Modifier.align(Alignment.CenterEnd).widthIn(max = maxBubble)) {
      val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomEnd = 6.dp, bottomStart = 22.dp)
      Column(
        Modifier.clip(shape)
          .background(Brush.linearGradient(listOf(PiCodeColors.UserBubbleStart, PiCodeColors.UserBubbleEnd)))
          .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
          .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (message.images.isNotEmpty()) ChatImages(message.images, size = 160.dp)
        if (message.files.isNotEmpty()) UserFileCards(message.files)
        if (message.text.isNotBlank()) {
          Text(
            message.text,
            style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
            color = Color(0xFFF8FAFC),
          )
        }
      }
    }
  }
}

@Composable
private fun AssistantBlock(message: AssistantMessage, isLast: Boolean) {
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
    PiAvatar()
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
            Modifier.size(30.dp).clip(CircleShape).background(PiCodeColors.OverlaySurface)
              .border(1.dp, if (copied) PiCodeColors.Added.copy(alpha = 0.5f) else PiCodeColors.GlassBorder, CircleShape)
              .semantics { contentDescription = copyLabel }
              .clickable {
                scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.text))) }
                copied = true
              },
            contentAlignment = Alignment.Center,
          ) {
            if (copied) {
              Text("✓", color = PiCodeColors.Added, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            } else {
              Text("📋", style = MaterialTheme.typography.labelSmall, modifier = Modifier.alpha(0.65f))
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
      }
    }
  }
}

@Composable
private fun PiAvatar(size: Dp = 26.dp) {
  Box(
    Modifier.size(size).clip(CircleShape).background(PiCodeColors.Glass)
      .border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(Modifier.size(size * 0.56f)) {
      val eyeW = this.size.width * 0.24f
      val eyeH = this.size.height * 0.34f
      val y = this.size.height * 0.44f
      val color = PiCodeColors.MarkAccent
      drawRoundRect(color, Offset(this.size.width * 0.16f, y), Size(eyeW, eyeH), CornerRadius(eyeW / 2f))
      drawRoundRect(color, Offset(this.size.width * 0.60f, y), Size(eyeW, eyeH), CornerRadius(eyeW / 2f))
      drawLine(
        color,
        Offset(this.size.width * 0.5f, this.size.height * 0.12f),
        Offset(this.size.width * 0.5f, this.size.height * 0.30f),
        strokeWidth = this.size.width * 0.08f,
        cap = StrokeCap.Round,
      )
      drawCircle(color, radius = this.size.width * 0.07f, center = Offset(this.size.width * 0.5f, this.size.height * 0.08f))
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
        0.45f, 1f,
        infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "thinkingPulse",
      ).value
    } else 0.72f
  val shape = RoundedCornerShape(14.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
      .border(1.dp, PiCodeColors.GlassBorder, shape).height(IntrinsicSize.Min),
  ) {
    Box(
      Modifier.width(3.dp).fillMaxHeight()
        .background(PiCodeColors.Warning.copy(alpha = if (message.streaming) pulse else 0.55f)),
    )
    Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
      Row(
        Modifier.fillMaxWidth().clickable { open = !open },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(if (message.thinking.isEmpty()) "✨" else "🧠", style = MaterialTheme.typography.labelLarge)
        Text(
          stringResource(if (message.streaming && message.text.isEmpty()) R.string.chat_thinking else R.string.chat_thought),
          color = PiCodeColors.ThinkingText,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Medium,
          modifier = Modifier.weight(1f),
        )
        if (message.streaming) {
          Box(Modifier.size(7.dp).clip(CircleShape).background(PiCodeColors.Warning.copy(alpha = pulse)))
        }
        Text(if (open) "▾" else "▸", color = PiCodeColors.ThinkingText.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium)
      }
      if (open) {
        Text(
          message.thinking,
          color = PiCodeColors.ThinkingText.copy(alpha = 0.84f),
          style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
          modifier = Modifier.padding(top = 6.dp),
        )
      }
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
    SkeletonBody(Color.White.copy(alpha = 0.06f + 0.08f * alpha))
  } else {
    SkeletonBody(Color.White.copy(alpha = 0.10f))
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
    Box(Modifier.size(156.dp), contentAlignment = Alignment.Center) {
      Box(
        Modifier.matchParentSize().drawBehind {
          drawCircle(
            Brush.radialGradient(
              colors = listOf(PiCodeColors.Accent.copy(alpha = 0.16f), Color.Transparent),
              center = Offset(size.width / 2f, size.height / 2f),
              radius = size.width / 1.7f,
            ),
          )
        },
      )
      PiMark(size = 104.dp)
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
          icon = SUGGESTION_ICONS.getOrElse(index) { "✨" },
          text = suggestion,
          enabled = enabled,
          onClick = { onPick(suggestion) },
        )
      }
    }
  }
}

@Composable
private fun SuggestionCard(icon: String, text: String, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(16.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(alpha = if (enabled) 0.05f else 0.025f))
      .border(1.dp, PiCodeColors.GlassBorder, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(CircleShape).background(PiCodeColors.Accent.copy(alpha = 0.15f)),
      contentAlignment = Alignment.Center,
    ) { Text(icon, style = MaterialTheme.typography.bodyMedium) }
    Text(
      text,
      color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled,
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.weight(1f),
    )
    Text("›", color = if (enabled) PiCodeColors.Accent else PiCodeColors.Disabled, style = MaterialTheme.typography.titleMedium)
  }
}

// ---- tool cards ----

@Composable
private fun describe(tool: ToolCall): Pair<String, String> =
  when (tool.name) {
    "bash" -> stringResource(R.string.tool_ran) to "$ ${tool.args}"
    "read" -> stringResource(R.string.tool_read) to tool.args
    "write" -> stringResource(R.string.tool_wrote) to tool.args
    "edit" -> stringResource(R.string.tool_edited) to tool.args
    "grep", "find", "ls" -> tool.name.replaceFirstChar { it.uppercase() } to tool.args
    else -> tool.name to tool.args
  }

private fun toolIcon(name: String): String =
  when (name) {
    "bash" -> "💻"
    "read" -> "📖"
    "write" -> "✍️"
    "edit" -> "✏️"
    "grep", "find" -> "🔍"
    "ls" -> "📁"
    else -> "🛠️"
  }

@Composable
private fun ToolCard(tool: ToolCall) {
  var expanded by remember(tool.key) { mutableStateOf(false) }
  var copied by remember(tool.key) { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  val shape = RoundedCornerShape(16.dp)
  val (verb, target) = describe(tool)
  val output = tool.output.orEmpty().trimEnd()
  val expandable = output.isNotEmpty() || tool.images.isNotEmpty()

  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
      .border(1.dp, PiCodeColors.GlassBorder, shape),
  ) {
    Row(
      Modifier.fillMaxWidth().clickable(enabled = expandable) { expanded = !expanded }
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(PiCodeColors.Accent.copy(alpha = 0.12f))
          .border(1.dp, PiCodeColors.GlassBorder, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
      ) { Text(toolIcon(tool.name), style = MaterialTheme.typography.bodyMedium) }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(verb, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (target.isNotBlank()) {
          Text(target, style = CodeTextStyle.copy(fontSize = 12.sp, lineHeight = 17.sp), color = PiCodeColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        when (tool.status) {
          ToolStatus.Running -> CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
          ToolStatus.Done -> Box(Modifier.size(8.dp).clip(CircleShape).background(PiCodeColors.Added))
          ToolStatus.Failed -> Box(Modifier.size(8.dp).clip(CircleShape).background(PiCodeColors.Danger))
        }
        tool.durationMs?.let { Text("$it ms", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelSmall) }
        if (expandable) Text(if (expanded) "▾" else "▸", color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
      }
    }

    if (expanded) {
      Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
      icon = "⚠️",
      container = PiCodeColors.DangerSoft,
      content = PiCodeColors.Danger,
      modifier = modifier,
    )
    link is LinkState.Connected && authed -> Unit
    link is LinkState.Failed && link.authRejected -> GlassNotice(
      text = link.reason,
      icon = "⚠️",
      container = PiCodeColors.DangerSoft,
      content = PiCodeColors.Danger,
      modifier = modifier,
    )
    link is LinkState.Failed -> GlassNotice(
      text = stringResource(R.string.chat_offline),
      icon = "🔌",
      container = PiCodeColors.WarningSoft,
      content = PiCodeColors.ThinkingText,
      modifier = modifier,
    )
    else -> GlassNotice(
      text = stringResource(R.string.status_connecting),
      icon = "🔌",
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
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape)
      .background(if (primary) Brush.horizontalGradient(listOf(PiCodeColors.Primary, PiCodeColors.Accent)) else SolidColor(container))
      .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) { Text(label, color = content, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun ApprovalDialog(approval: Approval, onAnswer: (String, Boolean?, String?, Boolean?) -> Unit) {
  var text by remember(approval.id) { mutableStateOf("") }
  val icon = when (approval.method) {
    "confirm" -> "🛡️"
    "select" -> "📋"
    else -> "✏️"
  }
  AlertDialog(
    onDismissRequest = { onAnswer(approval.id, null, null, true) },
    shape = RoundedCornerShape(28.dp),
    containerColor = PiCodeColors.Glass,
    titleContentColor = PiCodeColors.Foreground,
    textContentColor = PiCodeColors.Foreground,
    title = {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(icon, style = MaterialTheme.typography.titleLarge)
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
              Text("›", color = PiCodeColors.Accent, style = MaterialTheme.typography.titleMedium)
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
      ) { Text("🔌", style = MaterialTheme.typography.bodyMedium) }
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
