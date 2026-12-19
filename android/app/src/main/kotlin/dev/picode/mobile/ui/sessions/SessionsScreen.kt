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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.data.SessionStyle
import dev.picode.mobile.net.LinkState
import dev.picode.mobile.protocol.HistoryItem
import dev.picode.mobile.protocol.SessionInfo
import dev.picode.mobile.protocol.SessionOwner
import dev.picode.mobile.ui.components.rememberMotionAllowed
import dev.picode.mobile.ui.theme.CodeTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(
  link: LinkState,
  authed: Boolean,
  bridgeStopped: Boolean,
  sessions: List<SessionInfo>,
  history: List<HistoryItem>,
  error: String?,
  onOpen: (String) -> Unit,
  onResume: (HistoryItem) -> Unit,
  onNew: () -> Unit,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  style: SessionStyle = SessionStyle.Cards,
) {
  var refreshing by remember { mutableStateOf(false) }
  // The PC answers by sending fresh lists; stop the spinner when they arrive, with a small floor
  // so a very fast answer still reads as a refresh instead of a flicker.
  LaunchedEffect(sessions, history) { if (refreshing) refreshing = false }
  LaunchedEffect(refreshing) {
    if (refreshing) {
      delay(900)
      refreshing = false
    }
  }

  Column(modifier = modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.nav_sessions), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        ConnectionLine(link, authed, bridgeStopped)
      }
      if (sessions.isNotEmpty() || history.isNotEmpty()) PiScene(Scene.Wave, 72.dp)
    }

    if (error != null) Text(localized(error), color = PiCodeColors.Danger, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)

    Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
      // Sessions that are working right now come first, most recent activity on top.
      val ordered = remember(sessions) {
        sessions.sortedWith(
          compareByDescending<SessionInfo> { it.running && !it.exited }.thenByDescending { it.lastActivity },
        )
      }
      PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
          refreshing = true
          onRefresh()
        },
        modifier = Modifier.fillMaxSize(),
      ) {
        if (sessions.isEmpty() && history.isEmpty()) {
          // SceneState scrolls on its own, so the pull gesture still reaches the refresh box.
          SceneState(Scene.Wave, if (authed) stringResource(R.string.sessions_empty) else stringResource(R.string.status_connecting))
        } else if (style == SessionStyle.List) {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items(ordered, key = { it.sessionId }) { SessionRow(it, onClick = { onOpen(it.sessionId) }) }
            if (history.isNotEmpty()) {
              item(key = "history-header") {
                Text(
                  stringResource(R.string.sessions_earlier),
                  style = MaterialTheme.typography.labelLarge,
                  color = PiCodeColors.Muted,
                  modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp),
                )
              }
              items(history, key = { "h:" + it.id }) { HistoryRow(it, onClick = { onResume(it) }, enabled = authed) }
            }
          }
        } else {
          LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(ordered, key = { it.sessionId }) { SessionCard(it, onClick = { onOpen(it.sessionId) }) }
            if (history.isNotEmpty()) {
              item(key = "history-header") {
                Text(stringResource(R.string.sessions_earlier), style = MaterialTheme.typography.labelLarge, color = PiCodeColors.Muted, modifier = Modifier.padding(top = 10.dp))
              }
              items(history, key = { "h:" + it.id }) { HistoryCard(it, onClick = { onResume(it) }, enabled = authed) }
            }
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
private fun ConnectionLine(link: LinkState, authed: Boolean, bridgeStopped: Boolean) {
  val (color, label) =
    when {
      bridgeStopped -> PiCodeColors.Danger to stringResource(R.string.conn_stopped)
      link is LinkState.Connected && authed -> PiCodeColors.Added to stringResource(R.string.conn_connected)
      link is LinkState.Connected || link is LinkState.Connecting -> PiCodeColors.Accent to stringResource(R.string.conn_connecting)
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
  val working = session.running && !session.exited
  val shape = RoundedCornerShape(18.dp)
  val background: Brush =
    if (working) {
      Brush.verticalGradient(listOf(PiCodeColors.Accent.copy(alpha = 0.16f), PiCodeColors.GlassTranslucent))
    } else {
      SolidColor(PiCodeColors.GlassTranslucent)
    }
  val border = if (working) PiCodeColors.Accent.copy(alpha = 0.45f) else PiCodeColors.GlassBorder
  Column(
    Modifier.fillMaxWidth().clip(shape).background(background).border(1.dp, border, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = PiCodeColors.Foreground,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (session.owner == SessionOwner.Editor) PcBadge()
    }
    Text(session.cwd, style = CodeTextStyle, color = PiCodeColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val status =
      when {
        session.exited -> stringResource(R.string.session_ended)
        working -> stringResource(R.string.session_working)
        else -> stringResource(R.string.session_idle)
      }
    val time = session.lastActivity.takeIf { it > 0L }?.let { relativeTime(it) }
    if (working) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
          Modifier.clip(RoundedCornerShape(50)).background(PiCodeColors.Accent.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WorkingDots()
          Text(status, color = PiCodeColors.Accent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
        if (time != null) Text(time, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
      }
    } else {
      val dot = if (session.exited) PiCodeColors.Disabled else PiCodeColors.Added
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Text(
          listOfNotNull(status, time).joinToString(" · "),
          color = PiCodeColors.Muted,
          style = MaterialTheme.typography.labelMedium,
          modifier = Modifier.padding(start = 6.dp),
        )
      }
    }
  }
}

/** Compact row variant for the "List" sessions layout. */
@Composable
private fun SessionRow(session: SessionInfo, onClick: () -> Unit) {
  val working = session.running && !session.exited
  val shape = RoundedCornerShape(14.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape)
      .background(if (working) PiCodeColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
      .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(CircleShape)
        .background(if (working) PiCodeColors.Accent.copy(alpha = 0.16f) else PiCodeColors.OverlaySurface),
      contentAlignment = Alignment.Center,
    ) {
      when {
        working -> WorkingDots()
        session.exited -> Box(Modifier.size(8.dp).clip(CircleShape).background(PiCodeColors.Disabled))
        else -> Box(Modifier.size(8.dp).clip(CircleShape).background(PiCodeColors.Added))
      }
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          session.name?.takeIf { it.isNotBlank() } ?: folderName(session.cwd),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = PiCodeColors.Foreground,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        if (session.owner == SessionOwner.Editor) PcBadge()
      }
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          session.cwd,
          style = CodeTextStyle,
          color = PiCodeColors.Muted,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        val status =
          when {
            session.exited -> stringResource(R.string.session_ended)
            working -> stringResource(R.string.session_working)
            else -> stringResource(R.string.session_idle)
          }
        Text(
          status,
          color = if (working) PiCodeColors.Accent else PiCodeColors.Muted,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (working) FontWeight.SemiBold else FontWeight.Normal,
          maxLines = 1,
        )
        relativeTime(session.lastActivity)?.let { time ->
          Text(time, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
      }
    }
  }
}

/** Three quiet bouncing dots saying the agent is working right now; still when motion is off. */
@Composable
private fun WorkingDots(color: Color = PiCodeColors.Accent) {
  val motion = rememberMotionAllowed()
  if (motion) {
    val transition = rememberInfiniteTransition(label = "working")
    val phase by transition.animateFloat(
      0f, (2 * PI).toFloat(),
      infiniteRepeatable(tween(1100, easing = LinearEasing)),
      label = "workingPhase",
    )
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
      repeat(3) { index ->
        val alpha = 0.3f + 0.7f * ((sin(phase - index * 0.9) + 1) / 2).toFloat()
        Box(Modifier.size(4.dp).clip(CircleShape).background(color.copy(alpha = alpha)))
      }
    }
  } else {
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
      repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(color.copy(alpha = 0.55f))) }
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
    modifier = Modifier.clip(shape).background(PiCodeColors.Accent.copy(alpha = 0.12f))
      .border(1.dp, PiCodeColors.GlassBorder, shape).padding(horizontal = 8.dp, vertical = 3.dp),
  )
}

@Composable
private fun HistoryCard(item: HistoryItem, onClick: () -> Unit, enabled: Boolean) {
  val shape = RoundedCornerShape(16.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent).border(1.dp, PiCodeColors.GlassBorder, shape)
      .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    Text(
      listOfNotNull(folderName(item.cwd), relativeTime(item.modified)).joinToString(" · "),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}

/** Compact row variant for the stored history in the "List" sessions layout. */
@Composable
private fun HistoryRow(item: HistoryItem, onClick: () -> Unit, enabled: Boolean) {
  Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
      .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 9.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(
      listOfNotNull(folderName(item.cwd), relativeTime(item.modified)).joinToString(" · "),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}

private fun folderName(cwd: String) = cwd.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { cwd }
