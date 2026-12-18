package dev.picode.mobile.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.chat.Approval
import dev.picode.mobile.chat.AssistantMessage
import dev.picode.mobile.chat.ChatItem
import dev.picode.mobile.chat.ChatState
import dev.picode.mobile.chat.Notice
import dev.picode.mobile.chat.NoticeLevel
import dev.picode.mobile.chat.ToolCall
import dev.picode.mobile.chat.ToolStatus
import dev.picode.mobile.chat.UserMessage
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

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
) {
  BackHandler(onBack = onBack)
  var draft by rememberSaveable { mutableStateOf("") }
  val listState = rememberLazyListState()

  // Follow the stream: scroll to the newest row whenever the list or the streaming text grows.
  val tail = (state.items.lastOrNull() as? AssistantMessage)?.text?.length ?: 0
  LaunchedEffect(state.items.size, tail) { if (state.items.isNotEmpty()) listState.scrollToItem(state.items.lastIndex) }

  Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
      TextButton(onClick = onBack) { Text("‹", color = PiCodeColors.Muted, style = MaterialTheme.typography.titleLarge) }
      Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
      if (state.running) Box(Modifier.padding(end = 12.dp).size(8.dp).clip(CircleShape).background(PiCodeColors.Accent))
    }

    LazyColumn(
      state = listState,
      modifier = Modifier.weight(1f).fillMaxWidth(),
      contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (state.items.isEmpty()) {
        item { Text("Ask the agent something about this folder.", color = PiCodeColors.Muted, modifier = Modifier.padding(top = 24.dp)) }
      }
      items(state.items, key = { it.key }) { Item(it) }
    }

    if (error != null) Text(error, color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))

    ConnectionBanner(link, authed, bridgeStopped)

    if (state.ended) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(12.dp),
      ) {
        Text("This session has ended.", color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onNewSession, enabled = authed, shape = RoundedCornerShape(10.dp)) { Text("New session") }
      }
    } else {
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(12.dp),
      ) {
        OutlinedTextField(
          value = draft,
          onValueChange = { draft = it },
          placeholder = { Text("Message pi") },
          maxLines = 6,
          modifier = Modifier.weight(1f),
          shape = RoundedCornerShape(12.dp),
        )
        if (state.running) {
          Button(onClick = onAbort, shape = RoundedCornerShape(10.dp)) { Text("Stop") }
        } else {
          Button(onClick = { onSend(draft); draft = "" }, enabled = draft.isNotBlank(), shape = RoundedCornerShape(10.dp)) { Text("Send") }
        }
      }
    }
  }

  state.approval?.let { ApprovalDialog(it, onApproval) }
}

@Composable
private fun Item(item: ChatItem) {
  when (item) {
    is UserMessage -> UserBubble(item)
    is AssistantMessage -> AssistantBlock(item)
    is ToolCall -> ToolCard(item)
    is Notice -> Text(
      item.text,
      style = MaterialTheme.typography.bodySmall,
      color = if (item.level == NoticeLevel.Info) PiCodeColors.Muted else PiCodeColors.Danger,
    )
  }
}

@Composable
private fun UserBubble(message: UserMessage) {
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
    Text(
      message.text,
      modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(PiCodeColors.Selection).padding(horizontal = 14.dp, vertical = 10.dp),
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

@Composable
private fun AssistantBlock(message: AssistantMessage) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (message.thinking.isNotBlank()) {
      Text(message.thinking, color = PiCodeColors.Disabled, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
    if (message.text.isNotEmpty() || message.streaming) {
      Text(message.text + if (message.streaming) " ▍" else "", style = MaterialTheme.typography.bodyLarge)
    }
  }
}

@Composable
private fun ToolCard(tool: ToolCall) {
  var expanded by remember { mutableStateOf(false) }
  val shape = RoundedCornerShape(10.dp)
  val statusColor = when (tool.status) {
    ToolStatus.Running -> PiCodeColors.Accent
    ToolStatus.Done -> PiCodeColors.Added
    ToolStatus.Failed -> PiCodeColors.Danger
  }
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable { expanded = !expanded }.padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
      Text(tool.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
      tool.durationMs?.let { Text("  ${it} ms", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelSmall) }
    }
    if (tool.args.isNotBlank()) Text(tool.args, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
    if (expanded && !tool.output.isNullOrEmpty()) {
      Text(tool.output, style = CodeTextStyle, color = PiCodeColors.Foreground)
    }
  }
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
        "confirm" -> TextButton(onClick = { onAnswer(approval.id, true, null, null) }) { Text("Allow") }
        "input", "editor" -> TextButton(onClick = { onAnswer(approval.id, null, text, null) }) { Text("Send") }
        else -> {}
      }
    },
    dismissButton = {
      TextButton(onClick = { onAnswer(approval.id, if (approval.method == "confirm") false else null, null, if (approval.method == "confirm") null else true) }) {
        Text(if (approval.method == "confirm") "Deny" else "Cancel")
      }
    },
  )
}

@Composable
private fun ConnectionBanner(link: LinkState, authed: Boolean, bridgeStopped: Boolean) {
  val text =
    when {
      bridgeStopped -> "The bridge on your PC was stopped. Reconnecting when it is back…"
      link is LinkState.Connected && authed -> return
      link is LinkState.Failed && link.authRejected -> link.reason
      link is LinkState.Failed -> "Offline. Reconnecting…"
      else -> "Connecting…"
    }
  Text(
    text,
    color = PiCodeColors.Foreground,
    style = MaterialTheme.typography.bodySmall,
    modifier = Modifier.fillMaxWidth().background(PiCodeColors.Selection).padding(horizontal = 16.dp, vertical = 8.dp),
  )
}
