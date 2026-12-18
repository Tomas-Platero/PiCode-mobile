package dev.picode.mobile.ui.sessions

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

@Composable
fun SessionsScreen(
  host: String,
  link: LinkState,
  authed: Boolean,
  sessions: List<SessionInfo>,
  error: String?,
  onOpen: (String) -> Unit,
  onNew: () -> Unit,
  onUnpair: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text("Sessions", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        ConnectionLine(host, link, authed)
      }
      TextButton(onClick = onUnpair) { Text("Unpair", color = PiCodeColors.Muted) }
    }

    if (error != null) Text(error, color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
      if (sessions.isEmpty()) {
        Text(
          if (authed) "No sessions yet. Start one to work with the agent on your PC." else "Connecting…",
          color = PiCodeColors.Muted,
          modifier = Modifier.align(Alignment.Center).padding(24.dp),
          style = MaterialTheme.typography.bodyLarge,
        )
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(sessions, key = { it.sessionId }) { SessionCard(it, onClick = { onOpen(it.sessionId) }) }
        }
      }
    }

    Button(onClick = onNew, enabled = authed, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
      Text("New session")
    }
  }
}

@Composable
private fun ConnectionLine(host: String, link: LinkState, authed: Boolean) {
  val (color, label) =
    when {
      link is LinkState.Connected && authed -> PiCodeColors.Added to "Connected to $host"
      link is LinkState.Connected || link is LinkState.Connecting -> PiCodeColors.Accent to "Connecting to $host…"
      link is LinkState.Failed -> PiCodeColors.Danger to "Offline · retrying"
      else -> PiCodeColors.Disabled to "Disconnected"
    }
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(label, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp))
  }
}

@Composable
private fun SessionCard(session: SessionInfo, onClick: () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable(onClick = onClick).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd),
      style = MaterialTheme.typography.titleMedium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(session.cwd, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (session.exited) Text("Ended", color = PiCodeColors.Disabled, style = MaterialTheme.typography.labelMedium)
  }
}

private fun folderName(cwd: String) = cwd.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { cwd }
