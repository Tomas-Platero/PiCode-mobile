package dev.picode.mobile.ui.connectors

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.ProviderHint
import dev.picode.mobile.R
import dev.picode.mobile.chat.AttachedIssue
import dev.picode.mobile.connectors.Connector
import dev.picode.mobile.connectors.ConnectorKind
import dev.picode.mobile.connectors.ConnectorStatus
import dev.picode.mobile.connectors.ConnectorsState
import dev.picode.mobile.connectors.Issue
import dev.picode.mobile.connectors.IssuePicker
import dev.picode.mobile.connectors.IssueSource
import dev.picode.mobile.connectors.IssuesStatus
import dev.picode.mobile.connectors.MAX_ISSUES
import dev.picode.mobile.connectors.matching
import dev.picode.mobile.connectors.sorted
import dev.picode.mobile.i18n.relativeTime
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.PiCodeColors

/** The PC's connectors, so a tool card deep in the chat can name its tool the way PiCode does. */
val LocalConnectors = staticCompositionLocalOf<List<Connector>> { emptyList() }

// ---- Settings page ----

/** The connectors of PiCode on the PC, read only, and the way to its Connectors page. */
@Composable
fun ConnectorsList(state: ConnectorsState, online: Boolean, onRefresh: () -> Unit, onOpenOnPc: () -> Unit) {
  val items = state.items.orEmpty()
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val message = when {
      !online -> R.string.err_pc_offline
      state.unsupported -> R.string.connectors_old
      state.loading && state.items == null -> R.string.connectors_loading
      state.failed -> R.string.err_generic
      !state.available -> R.string.connectors_no_window
      items.isEmpty() -> R.string.connectors_empty
      else -> null
    }
    if (message != null) Text(stringResource(message), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
    else sorted(items).forEach { ConnectorRow(it) }

    if (online && !state.unsupported) {
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SheetButton(R.string.action_refresh, Modifier.weight(1f), onRefresh)
        SheetButton(R.string.connectors_open, Modifier.weight(1f), onOpenOnPc)
      }
      OpenedHint(state.hint)
    }
    if (items.orEmpty().any { it.kind == ConnectorKind.App }) {
      Text(stringResource(R.string.connectors_scope), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
    Text(stringResource(R.string.connectors_note), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
  }
}

@Composable
private fun ConnectorRow(connector: Connector) {
  val (dot, label) = when (connector.state) {
    ConnectorStatus.Connected -> PiCodeColors.Added to R.string.connector_connected
    ConnectorStatus.SignedOut -> PiCodeColors.ThinkingText to R.string.connector_signed_out
    ConnectorStatus.Unavailable -> PiCodeColors.Disabled to R.string.connector_unavailable
  }
  Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(
      Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
      contentAlignment = Alignment.Center,
    ) {
      Text(connector.name.take(1).uppercase(), color = PiCodeColors.Accent, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    }
    Text(
      connector.name,
      color = PiCodeColors.Foreground,
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.Medium,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
    Text(stringResource(label), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
  }
}

@Composable
private fun OpenedHint(hint: ProviderHint?) {
  when (hint) {
    ProviderHint.OpenedOnPc -> Text(stringResource(R.string.connectors_opened), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
    ProviderHint.DoItOnPc -> Text(stringResource(R.string.connectors_manual), color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall)
    null -> Unit
  }
}

@Composable
private fun SheetButton(@StringRes label: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
  OutlinedButton(onClick = onClick, shape = RoundedCornerShape(12.dp), modifier = modifier) {
    Text(stringResource(label), color = PiCodeColors.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
}

// ---- Attach issue ----

@StringRes
private fun explain(status: IssuesStatus): Int = when (status) {
  IssuesStatus.Ok -> R.string.issue_none
  IssuesStatus.NotConnected -> R.string.issue_not_connected
  IssuesStatus.Reconnect -> R.string.issue_reconnect
  IssuesStatus.Offline -> R.string.issue_offline
  IssuesStatus.RateLimited -> R.string.issue_rate
  IssuesStatus.NotPro -> R.string.issue_not_pro
  IssuesStatus.NoAccess -> R.string.issue_no_access
  IssuesStatus.NoRepository -> R.string.issue_no_repository
  IssuesStatus.NoWindow -> R.string.issue_no_window
  IssuesStatus.Failed -> R.string.issue_failed
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IssuePickerSheet(
  picker: IssuePicker,
  sources: List<IssueSource>,
  chosen: List<Issue>,
  hint: ProviderHint?,
  onSource: (IssueSource) -> Unit,
  onToggle: (Issue) -> Unit,
  onOpenOnPc: () -> Unit,
  onDismiss: () -> Unit,
) {
  var query by remember(picker.source) { mutableStateOf("") }
  val shown = matching(picker.items, query)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(Modifier.navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.issue_attach), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = PiCodeColors.Foreground)
          Text(stringResource(R.string.issue_limit, MAX_ISSUES), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onDismiss) { Text(stringResource(R.string.issue_done), color = PiCodeColors.Accent) }
      }
      if (sources.size > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          sources.forEach { source -> SourcePill(source.label, source == picker.source) { if (source != picker.source) onSource(source) } }
        }
      }
      if (picker.items.isNotEmpty()) SearchField(query) { query = it }
      if (picker.stale) Text(stringResource(R.string.issue_stale), color = PiCodeColors.ThinkingText, style = MaterialTheme.typography.bodySmall)
      when {
        picker.loading -> Row(Modifier.padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
          Text(stringResource(R.string.issue_loading), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        picker.items.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(stringResource(explain(picker.status)), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
          if (picker.status.fixedOnPc) {
            SheetButton(R.string.connectors_open, onClick = onOpenOnPc)
            OpenedHint(hint)
          }
          SheetButton(R.string.action_check_again) { onSource(picker.source) }
        }
        shown.isEmpty() -> Text(stringResource(R.string.issue_no_match), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        else -> LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          items(shown, key = { it.key }) { issue ->
            val picked = chosen.any { it.source == issue.source && it.key == issue.key }
            IssueRow(issue, picked, enabled = picked || chosen.size < MAX_ISSUES) { onToggle(issue) }
          }
        }
      }
    }
  }
}

@Composable
private fun SourcePill(label: String, selected: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape).background(if (selected) PiCodeColors.Accent.copy(alpha = 0.16f) else PiCodeColors.OverlaySurface)
      .border(1.dp, if (selected) PiCodeColors.Accent.copy(alpha = 0.6f) else PiCodeColors.GlassBorder, shape)
      .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
  ) { Text(label, color = if (selected) PiCodeColors.Accent else PiCodeColors.Foreground, style = MaterialTheme.typography.labelLarge) }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorder, shape).padding(horizontal = 12.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PiIcon(PiGlyph.Search, PiCodeColors.Muted, 17.dp)
    BasicTextField(
      value = query,
      onValueChange = onQuery,
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyMedium.copy(color = PiCodeColors.Foreground),
      cursorBrush = SolidColor(PiCodeColors.Accent),
      modifier = Modifier.weight(1f),
      decorationBox = { inner ->
        if (query.isEmpty()) Text(stringResource(R.string.issue_search), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        inner()
      },
    )
  }
}

@Composable
private fun IssueRow(issue: Issue, picked: Boolean, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape)
      .background(if (picked) PiCodeColors.Accent.copy(alpha = 0.14f) else PiCodeColors.OverlaySurface)
      .border(1.dp, if (picked) PiCodeColors.Accent.copy(alpha = 0.6f) else PiCodeColors.GlassBorder, shape)
      .clickable(enabled = enabled, onClick = onClick).padding(12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(issue.title, color = if (enabled) PiCodeColors.Foreground else PiCodeColors.Disabled, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
      Text(
        listOfNotNull(issue.key, issue.updatedAt?.let { relativeTime(it) }, issue.labels.take(3).joinToString(", ").ifEmpty { null }).joinToString(" · "),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (issue.external) Text(stringResource(R.string.issue_external), color = PiCodeColors.ThinkingText, style = MaterialTheme.typography.labelSmall)
    }
    if (picked) PiIcon(PiGlyph.Check, PiCodeColors.Accent, 18.dp)
  }
}

/** Issues waiting in the composer. */
@Composable
fun PendingIssuesRow(issues: List<Issue>, onRemove: ((Issue) -> Unit)?, modifier: Modifier = Modifier) {
  val remove = stringResource(R.string.chat_remove_attachment)
  Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    issues.forEach { issue ->
      val shape = RoundedCornerShape(14.dp)
      Row(
        Modifier.clip(shape).background(PiCodeColors.GlassField).border(1.dp, PiCodeColors.GlassBorder, shape).padding(start = 10.dp, end = if (onRemove == null) 12.dp else 4.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        PiIcon(PiGlyph.Bug, PiCodeColors.Accent, 16.dp)
        Column(Modifier.widthIn(max = 180.dp)) {
          Text(issue.key, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text(issue.title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) Box(
          Modifier.size(32.dp).clip(CircleShape).semantics { contentDescription = remove }.clickable { onRemove(issue) },
          contentAlignment = Alignment.Center,
        ) { PiIcon(PiGlyph.Close, PiCodeColors.Muted, 13.dp) }
      }
    }
  }
}

/** Issues inside a sent message, in place of the text the PC added for the agent. */
@Composable
fun UserIssueCards(issues: List<AttachedIssue>) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    issues.forEach { issue ->
      val shape = RoundedCornerShape(12.dp)
      Row(
        Modifier.clip(shape).background(Color.White.copy(alpha = 0.10f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PiIcon(PiGlyph.Bug, Color.White.copy(alpha = 0.9f), 18.dp)
        Column {
          Text(issue.key, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
          if (issue.title.isNotEmpty()) Text(issue.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
      }
    }
  }
}
