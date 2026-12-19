package dev.picode.mobile.ui.chat

import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import androidx.compose.ui.res.stringResource
import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ProviderHint
import dev.picode.mobile.chat.Controls
import dev.picode.mobile.chat.ModelOption
import dev.picode.mobile.chat.SlashCommand
import dev.picode.mobile.chat.slashSuggestions
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.chat.AssistantMessage
import dev.picode.mobile.chat.ChatItem
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Notice
import dev.picode.mobile.chat.NoticeLevel
import dev.picode.mobile.chat.moodFor
import kotlinx.coroutines.delay
import dev.picode.mobile.chat.ToolCall
import dev.picode.mobile.chat.ToolStatus
import dev.picode.mobile.chat.UserMessage
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.components.PiMark
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlinx.coroutines.launch

private val SUGGESTIONS = listOf(R.string.chat_suggest_1, R.string.chat_suggest_2, R.string.chat_suggest_3)

@Composable
fun ChatScreen(
  title: String,
  state: ChatState,
  error: String?,
  link: LinkState,
  authed: Boolean,
  bridgeStopped: Boolean,
  /** The conversation is open in PiCode on the PC, so this phone only mirrors it. */
  readOnlyOnPc: Boolean = false,
  onNewSession: () -> Unit,
  onSend: (String) -> Unit,
  onAbort: () -> Unit,
  onApproval: (id: String, confirmed: Boolean?, value: String?, cancelled: Boolean?) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  /** Model and reasoning controls; null hides them (the onboarding demo has no live session). */
  controls: Controls? = null,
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
  var draft by rememberSaveable { mutableStateOf("") }
  val listState = rememberLazyListState()
  val scope = rememberCoroutineScope()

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
      listState.scrollBy(1_000_000f) // bring the end of a tall last row into view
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

  Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
      TextButton(onClick = onBack) { Text("‹", color = PiCodeColors.Muted, style = MaterialTheme.typography.titleLarge) }
      Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      PiMark(Modifier.padding(end = 8.dp), size = 40.dp, mood = mood, waveOnStart = false)
    }

    if (controls?.noProvider == true) NoProviderNotice(providerHint, onOpenProviders, onCheckAgain)
    else if (controls != null) ControlsBar(controls, enabled = authed && !state.ended, onOpenModels, onSetModel, onSetThinking, onCompact)

    Box(Modifier.weight(1f).fillMaxWidth()) {
      if (state.items.isEmpty() && state.loadingHistory) {
        Text(stringResource(R.string.chat_loading), color = PiCodeColors.Muted, modifier = Modifier.align(Alignment.Center))
      } else if (state.items.isEmpty()) {
        EmptyState(enabled = authed && !state.ended && controls?.noProvider != true && !readOnlyOnPc, onPick = onSend)
      } else {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          items(state.items, key = { it.key }) { Item(it) }
        }
      }
      if (showJump) {
        OutlinedButton(
          onClick = { follow = true; scope.launch { listState.scrollToItem(state.items.lastIndex); listState.scrollBy(1_000_000f) } },
          shape = RoundedCornerShape(20.dp),
          modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
        ) { Text(stringResource(R.string.chat_jump), color = PiCodeColors.Foreground) }
      }
    }

    if (error != null) Text(error, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))

    ConnectionBanner(link, authed, bridgeStopped)

    if (demoBar != null) {
      demoBar()
    } else if (state.ended) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
      ) {
        Text(stringResource(R.string.chat_ended), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onNewSession, enabled = authed, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.chat_new_session)) }
      }
    } else if (readOnlyOnPc) {
      ReadOnlyNotice()
    } else {
      val suggestions = slashSuggestions(draft, controls?.commands.orEmpty())
      if (suggestions.isNotEmpty()) SlashSuggestions(suggestions, onPick = { draft = "/" + it.name + " " })
      Composer(
        draft = draft,
        onDraft = { draft = it },
        running = state.running,
        enabled = authed && controls?.noProvider != true,
        onSend = { onSend(draft); draft = ""; follow = true },
        onAbort = onAbort,
      )
    }
  }

  state.approval?.let { ApprovalDialog(it, onApproval) }
}

// ---- composer ----

/** Commands matching what was typed after "/"; tapping one fills it in so an argument can follow. */
@Composable
private fun SlashSuggestions(items: List<SlashCommand>, onPick: (SlashCommand) -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape),
  ) {
    items.forEach { command ->
      Column(Modifier.fillMaxWidth().clickable { onPick(command) }.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text("/" + command.name, style = MaterialTheme.typography.bodyLarge)
        if (command.description.isNotBlank()) {
          Text(command.description, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}


/** The conversation is open in PiCode on the PC: say so instead of offering a composer that cannot send. */
@Composable
private fun ReadOnlyNotice() {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp).clip(shape)
      .background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(stringResource(R.string.chat_read_only_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.chat_read_only_body), style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Muted)
  }
}

@Composable
private fun Composer(draft: String, onDraft: (String) -> Unit, running: Boolean, enabled: Boolean, onSend: () -> Unit, onAbort: () -> Unit) {
  val canSend = draft.isNotBlank() && enabled
  Row(
    verticalAlignment = Alignment.Bottom,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Box(
      Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(PiCodeColors.Surface)
        .border(1.dp, PiCodeColors.Border, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
      BasicTextField(
        value = draft,
        onValueChange = onDraft,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = PiCodeColors.Foreground),
        cursorBrush = SolidColor(PiCodeColors.Accent),
        maxLines = 6,
        modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp),
        decorationBox = { inner ->
          if (draft.isEmpty()) Text(stringResource(R.string.chat_placeholder), color = PiCodeColors.Disabled, style = MaterialTheme.typography.bodyLarge)
          inner()
        },
      )
    }
    // One circular action: stop while the agent works, send otherwise (like the Claude app).
    Box(
      Modifier.size(48.dp).clip(CircleShape)
        .background(if (running || canSend) PiCodeColors.Primary else PiCodeColors.Selection)
        .clickable(enabled = running || canSend) { if (running) onAbort() else onSend() },
      contentAlignment = Alignment.Center,
    ) {
      if (running) Box(Modifier.size(14.dp).background(PiCodeColors.Foreground, RoundedCornerShape(3.dp)))
      else Text("↑", color = if (canSend) PiCodeColors.Foreground else PiCodeColors.Disabled, style = MaterialTheme.typography.titleLarge)
    }
  }
}

@Composable
private fun EmptyState(enabled: Boolean, onPick: (String) -> Unit) {
  Column(
    Modifier.fillMaxSize().padding(24.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    PiMark(size = 96.dp)
    Spacer(Modifier.size(16.dp))
    Text(stringResource(R.string.chat_empty_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    Spacer(Modifier.size(16.dp))
    SUGGESTIONS.forEach { id ->
      val suggestion = stringResource(id)
      OutlinedButton(
        onClick = { onPick(suggestion) },
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.padding(vertical = 4.dp).widthIn(min = 260.dp),
      ) { Text(suggestion, color = PiCodeColors.Foreground) }
    }
  }
}

// ---- rows ----

@Composable
private fun Item(item: ChatItem) {
  when (item) {
    is UserMessage -> UserBubble(item)
    is AssistantMessage -> AssistantBlock(item)
    is ToolCall -> ToolCard(item)
    is Notice -> Text(
      localized(item.text),
      style = MaterialTheme.typography.bodySmall,
      color = if (item.level == NoticeLevel.Info) PiCodeColors.Muted else if (item.level == NoticeLevel.Warning) PiCodeColors.Accent else PiCodeColors.Danger,
    )
  }
}

@Composable
private fun UserBubble(message: UserMessage) {
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Text(
      message.text,
      modifier = Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp)).background(PiCodeColors.Selection)
        .padding(horizontal = 14.dp, vertical = 10.dp),
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

@Composable
private fun AssistantBlock(message: AssistantMessage) {
  var menu by remember { mutableStateOf(false) }
  val clipboard = LocalClipboard.current
  val scope = rememberCoroutineScope()
  Box {
    Column(
      Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { if (message.text.isNotBlank()) menu = true }),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (message.thinking.isNotBlank()) Thinking(message)
      if (message.text.isNotEmpty()) MarkdownText(message.text + if (message.streaming) " ▍" else "")
      else if (message.streaming && message.thinking.isBlank()) Text("▍", color = PiCodeColors.Accent)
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

@Composable
private fun Thinking(message: AssistantMessage) {
  var open by remember { mutableStateOf(false) }
  Column(Modifier.clickable { open = !open }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(
      stringResource(if (message.streaming && message.text.isEmpty()) R.string.chat_thinking else R.string.chat_thought) + if (open) "  ▾" else "  ▸",
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelLarge,
    )
    if (open) Text(message.thinking, color = PiCodeColors.Disabled, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall)
  }
}

/** What a tool call is called on screen and what its argument means. */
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

@Composable
private fun ToolCard(tool: ToolCall) {
  var expanded by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(12.dp)
  val (verb, target) = describe(tool)
  val statusColor = if (tool.status == ToolStatus.Failed) PiCodeColors.Danger else PiCodeColors.Added
  val output = tool.output.orEmpty().trimEnd()

  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable(enabled = output.isNotEmpty()) { expanded = !expanded }.padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (tool.status == ToolStatus.Running) CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
      else Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
      Text(verb, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
      Spacer(Modifier.weight(1f))
      tool.durationMs?.let { Text("$it ms", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelSmall) }
    }
    if (target.isNotBlank()) {
      Text(target, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
    }
    if (output.isNotEmpty()) {
      if (expanded) {
        Box(Modifier.heightIn(max = 320.dp).verticalScrollIfTall()) { Text(output, style = CodeTextStyle, color = PiCodeColors.Foreground) }
      } else {
        Text(output.lines().take(3).joinToString("\n"), style = CodeTextStyle, color = PiCodeColors.Disabled, maxLines = 3, overflow = TextOverflow.Ellipsis)
      }
    }
  }
}

@Composable
private fun Modifier.verticalScrollIfTall(): Modifier = this.verticalScroll(rememberScrollState())

@Composable
private fun ConnectionBanner(link: LinkState, authed: Boolean, bridgeStopped: Boolean) {
  val text =
    when {
      bridgeStopped -> stringResource(R.string.chat_bridge_stopped)
      link is LinkState.Connected && authed -> return
      link is LinkState.Failed && link.authRejected -> link.reason
      link is LinkState.Failed -> stringResource(R.string.chat_offline)
      else -> stringResource(R.string.status_connecting)
    }
  Text(
    text,
    color = PiCodeColors.Foreground,
    style = MaterialTheme.typography.bodySmall,
    modifier = Modifier.fillMaxWidth().background(PiCodeColors.Selection).padding(horizontal = 16.dp, vertical = 8.dp),
  )
}

@Composable
private fun ApprovalDialog(approval: Approval, onAnswer: (String, Boolean?, String?, Boolean?) -> Unit) {
  var text by remember(approval.id) { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = { onAnswer(approval.id, null, null, true) },
    containerColor = PiCodeColors.Surface,
    title = { Text(approval.title) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        approval.message?.let { Text(it, style = CodeTextStyle, color = PiCodeColors.Muted) }
        if (approval.method == "select") {
          approval.options.forEach { option ->
            TextButton(onClick = { onAnswer(approval.id, null, option, null) }, modifier = Modifier.fillMaxWidth()) { Text(option) }
          }
        }
        if (approval.method == "input" || approval.method == "editor") {
          OutlinedTextField(value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth())
        }
      }
    },
    confirmButton = {
      when (approval.method) {
        "confirm" -> TextButton(onClick = { onAnswer(approval.id, true, null, null) }) { Text(stringResource(R.string.action_allow)) }
        "input", "editor" -> TextButton(onClick = { onAnswer(approval.id, null, text, null) }) { Text(stringResource(R.string.action_send)) }
        else -> {}
      }
    },
    dismissButton = {
      TextButton(onClick = { onAnswer(approval.id, if (approval.method == "confirm") false else null, null, if (approval.method == "confirm") null else true) }) {
        Text(if (approval.method == "confirm") stringResource(R.string.action_deny) else stringResource(R.string.action_cancel))
      }
    },
  )
}

/** PiCode on the PC has no AI provider yet, so nothing can be sent. Say so before the person tries, and offer the way out. */
@Composable
private fun NoProviderNotice(hint: ProviderHint?, onOpenProviders: () -> Unit, onCheckAgain: () -> Unit) {
  Column(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(12.dp))
      .background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, RoundedCornerShape(12.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(stringResource(R.string.provider_title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Text(
      stringResource(R.string.provider_body),
      style = MaterialTheme.typography.bodyMedium,
      color = PiCodeColors.Muted,
    )
    Button(onClick = onOpenProviders, shape = RoundedCornerShape(10.dp)) { Text(stringResource(R.string.provider_open)) }
    TextButton(onClick = onCheckAgain) { Text(stringResource(R.string.action_check_again)) }
    when (hint) {
      ProviderHint.OpenedOnPc -> Text(stringResource(R.string.provider_opened), style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Muted)
      ProviderHint.DoItOnPc -> Text(stringResource(R.string.provider_manual), style = MaterialTheme.typography.bodySmall, color = PiCodeColors.Danger)
      null -> Unit
    }
  }
}
