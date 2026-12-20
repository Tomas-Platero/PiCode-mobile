package dev.picode.mobile.ui.sessions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.picode.mobile.R
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.protocol.MobileSettings
import dev.picode.mobile.protocol.MobileWorkspace
import dev.picode.mobile.ui.chat.GlassNotice
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.PiCodeColors

/**
 * New session chooser: the workspace or project open in PiCode right now, then the recent ones.
 * One tap starts a session in that workspace's primary folder; the folder browser stays for the rest.
 */
@Composable
fun NewSessionScreen(
  workspaces: List<MobileWorkspace>,
  loaded: Boolean,
  openingId: String? = null,
  error: String?,
  defaults: MobileSettings? = null,
  onOpen: (MobileWorkspace) -> Unit,
  onQuickStart: (MobileWorkspace, String) -> Unit = { _, _ -> },
  onBrowse: () -> Unit,
  onRetry: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onCancel)
  val backLabel = stringResource(R.string.action_back)
  Box(
    modifier.fillMaxSize()
      .background(Brush.verticalGradient(listOf(PiCodeColors.Background, PiCodeColors.MidnightBottom))),
  ) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
          Modifier.size(40.dp).clip(CircleShape).background(PiCodeColors.GlassTranslucent)
            .border(1.dp, PiCodeColors.GlassBorderStrong, CircleShape)
            .semantics { contentDescription = backLabel }
            .clickable(onClick = onCancel),
          contentAlignment = Alignment.Center,
        ) { PiIcon(PiGlyph.Back, PiCodeColors.Foreground, 20.dp) }
        Text(
          stringResource(R.string.chat_new_session),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold,
          color = PiCodeColors.Foreground,
        )
      }
      Spacer(Modifier.height(8.dp))

      when {
        !loaded && error == null -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(color = PiCodeColors.Accent)
            Text(stringResource(R.string.workspace_loading), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
          }
        }
        else -> Column(
          Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          if (error != null) {
            GlassNotice(
              text = localized(error),
              icon = PiGlyph.Warning,
              container = PiCodeColors.DangerSoft,
              content = PiCodeColors.Danger,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          // Defaults come from PiCode's Remote Mobile panel; this screen only shows them.
          if (defaults?.hasSessionDefaults == true) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(stringResource(R.string.new_session_defaults), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelMedium)
              Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (defaults.defaultPlan) DefaultChip(stringResource(R.string.new_session_plan))
                defaults.defaultModel?.let { model -> DefaultChip(model) }
                defaults.defaultThinking?.let { level -> DefaultChip(stringResource(R.string.controls_thinking_chip, level)) }
              }
            }
          }
          val current = workspaces.firstOrNull { it.current }
          val recent = workspaces.filterNot { it.current }
          if (current != null) {
            SectionLabel(stringResource(R.string.workspace_current))
            WorkspaceCard(current, opening = openingId == current.id, enabled = openingId == null, onOpen = onOpen)
          }
          val quickTarget = current ?: recent.firstOrNull()
          if (quickTarget != null) {
            SectionLabel(stringResource(R.string.new_session_quick))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              QuickAction(PiGlyph.Folder, stringResource(R.string.quick_open_last), enabled = openingId == null) { onOpen(quickTarget) }
              QuickAction(PiGlyph.Pencil, stringResource(R.string.quick_uncommitted), enabled = openingId == null) { onQuickStart(quickTarget, QUICK_UNCOMMITTED_PROMPT) }
              QuickAction(PiGlyph.Terminal, stringResource(R.string.quick_tests), enabled = openingId == null) { onQuickStart(quickTarget, QUICK_TESTS_PROMPT) }
            }
          }
          if (recent.isNotEmpty()) {
            SectionLabel(stringResource(R.string.workspace_recent))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              recent.forEach { workspace ->
                WorkspaceCard(workspace, opening = openingId == workspace.id, enabled = openingId == null, onOpen = onOpen)
              }
            }
          }
          if (workspaces.isEmpty() && error == null) {
            Text(stringResource(R.string.workspace_none), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
          }
          if (error != null) {
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_refresh), color = PiCodeColors.Accent) }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
      OutlinedButton(
        onClick = onBrowse,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, PiCodeColors.GlassBorderStrong),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = PiCodeColors.Foreground),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        PiIcon(PiGlyph.Folder, PiCodeColors.Muted, 18.dp)
        Spacer(Modifier.size(8.dp))
        Text(stringResource(R.string.workspace_browse_folder), style = MaterialTheme.typography.labelLarge)
      }
    }
  }
}

@Composable
private fun DefaultChip(label: String) {
  val shape = RoundedCornerShape(50)
  Text(
    label,
    color = PiCodeColors.Accent,
    style = MaterialTheme.typography.labelMedium,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
    modifier = Modifier.clip(shape).background(PiCodeColors.Accent.copy(alpha = 0.12f))
      .border(1.dp, PiCodeColors.Accent.copy(alpha = 0.25f), shape)
      .padding(horizontal = 10.dp, vertical = 5.dp),
  )
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text.uppercase(),
    color = PiCodeColors.Muted,
    style = MaterialTheme.typography.labelMedium,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 0.6.sp,
  )
}

@Composable
private fun QuickAction(icon: PiGlyph, label: String, enabled: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface)
      .border(1.dp, PiCodeColors.Border, shape)
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    PiIcon(icon, PiCodeColors.Accent, 17.dp)
    Text(label, color = PiCodeColors.Foreground, style = MaterialTheme.typography.labelLarge, maxLines = 1)
  }
}

@Composable
private fun WorkspaceCard(workspace: MobileWorkspace, opening: Boolean, enabled: Boolean, onOpen: (MobileWorkspace) -> Unit) {
  val isWorkspace = workspace.kind == "workspace"
  val shape = RoundedCornerShape(14.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape)
      .background(PiCodeColors.Surface)
      .border(1.dp, if (workspace.current) PiCodeColors.Accent.copy(alpha = 0.65f) else PiCodeColors.Border, shape)
      .clickable(enabled = enabled) { onOpen(workspace) }
      .padding(horizontal = 12.dp, vertical = 11.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) { PiIcon(if (isWorkspace) PiGlyph.Workspace else PiGlyph.Folder, PiCodeColors.Accent, 19.dp) }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            workspace.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = PiCodeColors.Foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (workspace.current) {
            val pill = RoundedCornerShape(50)
            Text(
              stringResource(R.string.workspace_current),
              color = PiCodeColors.Accent,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier.clip(pill).background(PiCodeColors.Accent.copy(alpha = 0.12f))
                .border(1.dp, PiCodeColors.Border, pill).padding(horizontal = 6.dp, vertical = 1.dp),
            )
          }
        }
        val kind = stringResource(if (isWorkspace) R.string.workspace_kind_workspace else R.string.workspace_kind_project)
        Text(kind, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
      }
      if (opening) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
      else PiIcon(PiGlyph.ChevronRight, PiCodeColors.Muted, 18.dp)
    }
    Text(
      workspace.cwd,
      color = PiCodeColors.Muted,
      style = dev.picode.mobile.ui.theme.NumericTextStyle,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )
    if (isWorkspace && workspace.folders.size > 1) {
      Text(
        workspace.folders.joinToString(" · ") { folderName(it) },
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (workspace.current) {
      val ctaShape = RoundedCornerShape(10.dp)
      Row(
        Modifier.fillMaxWidth().clip(ctaShape).background(PiCodeColors.Primary)
          .clickable(enabled = enabled) { onOpen(workspace) }.padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(stringResource(R.string.sessions_new), color = androidx.compose.ui.graphics.Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

private const val QUICK_UNCOMMITTED_PROMPT =
  "Review the uncommitted changes in this repository, list the changed files and highlight anything risky."

private const val QUICK_TESTS_PROMPT =
  "Run the project's tests and report or fix any failures."

private fun folderName(path: String) = path.trimEnd('\\', '/').substringAfterLast('\\').substringAfterLast('/').ifEmpty { path }
