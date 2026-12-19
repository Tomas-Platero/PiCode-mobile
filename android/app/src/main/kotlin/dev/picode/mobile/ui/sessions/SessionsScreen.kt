package dev.picode.mobile.ui.sessions

import dev.picode.mobile.ui.components.SceneState
import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.R
import dev.picode.mobile.i18n.relativeTime
import androidx.compose.ui.res.stringResource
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors

@Composable
fun SessionsScreen(
  host: String,
  link: LinkState,
  authed: Boolean,
  bridgeStopped: Boolean,
  sessions: List<SessionInfo>,
  history: List<HistoryItem>,
  error: String?,
  onOpen: (String) -> Unit,
  onResume: (HistoryItem) -> Unit,
  onNew: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.nav_sessions), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        ConnectionLine(host, link, authed, bridgeStopped)
      }
      if (sessions.isNotEmpty() || history.isNotEmpty()) PiScene(Scene.Wave, 72.dp)
    }

    if (error != null) Text(localized(error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
      if (sessions.isEmpty() && history.isEmpty()) {
        SceneState(Scene.Wave, if (authed) stringResource(R.string.sessions_empty) else stringResource(R.string.status_connecting))
      } else {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          items(sessions, key = { it.sessionId }) { SessionCard(it, onClick = { onOpen(it.sessionId) }) }
          if (history.isNotEmpty()) {
            item(key = "history-header") {
              Text(stringResource(R.string.sessions_earlier), style = MaterialTheme.typography.labelLarge, color = PiCodeColors.Muted, modifier = Modifier.padding(top = 10.dp))
            }
            items(history, key = { "h:" + it.id }) { HistoryCard(it, onClick = { onResume(it) }, enabled = authed) }
          }
        }
      }
    }

    Button(onClick = onNew, enabled = authed, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.sessions_new))
    }
  }
}

@Composable
private fun ConnectionLine(host: String, link: LinkState, authed: Boolean, bridgeStopped: Boolean) {
  val (color, label) =
    when {
      bridgeStopped -> PiCodeColors.Danger to stringResource(R.string.conn_stopped)
      link is LinkState.Connected && authed -> PiCodeColors.Added to stringResource(R.string.conn_connected,host)
      link is LinkState.Connected || link is LinkState.Connecting -> PiCodeColors.Accent to stringResource(R.string.conn_connecting,host)
      link is LinkState.Failed -> PiCodeColors.Danger to stringResource(R.string.conn_offline)
      else -> PiCodeColors.Disabled to stringResource(R.string.conn_disconnected)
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
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd),
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (session.owner == SessionOwner.Editor) PcBadge()
    }
    Text(session.cwd, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val (dot, status) =
      when {
        session.exited -> PiCodeColors.Disabled to stringResource(R.string.session_ended)
        session.running -> PiCodeColors.Accent to stringResource(R.string.session_working)
        else -> PiCodeColors.Added to stringResource(R.string.session_idle)
      }
    Row(verticalAlignment = Alignment.CenterVertically) {
      Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
      Text(
        listOfNotNull(status, relativeTime(session.lastActivity)).joinToString(" · "),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(start = 6.dp),
      )
    }
  }
}

/** Marks a conversation held by PiCode on the PC (the phone only reads it). */
@Composable
private fun PcBadge() {
  val shape = RoundedCornerShape(50)
  Text(
    stringResource(R.string.session_open_on_pc),
    color = PiCodeColors.Accent,
    style = MaterialTheme.typography.labelSmall,
    maxLines = 1,
    modifier = Modifier.clip(shape).border(1.dp, PiCodeColors.Border, shape).padding(horizontal = 8.dp, vertical = 3.dp),
  )
}

@Composable
private fun HistoryCard(item: HistoryItem, onClick: () -> Unit, enabled: Boolean) {
  val shape = RoundedCornerShape(12.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(
      listOfNotNull(folderName(item.cwd), relativeTime(item.modified)).joinToString(" · "),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}

private fun folderName(cwd: String) = cwd.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { cwd }
