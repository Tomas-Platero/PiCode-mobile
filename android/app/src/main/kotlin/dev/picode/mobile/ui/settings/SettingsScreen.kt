package dev.picode.mobile.ui.settings

import dev.picode.mobile.lock.canLock
import dev.picode.mobile.lock.rememberUnlock
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.components.PiScene
import dev.picode.mobile.ui.components.Scene
import android.Manifest
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.picode.mobile.R
import dev.picode.mobile.connectors.ConnectorsState
import dev.picode.mobile.data.SessionStyle
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.i18n.relativeTime
import dev.picode.mobile.protocol.MobileSettings
import dev.picode.mobile.artifacts.formatSize
import dev.picode.mobile.ui.artifacts.ArtifactFiles
import dev.picode.mobile.ui.connectors.ConnectorsList
import dev.picode.mobile.ui.theme.NumericTextStyle
import dev.picode.mobile.ui.theme.PiCodeColors
import dev.picode.mobile.update.UpdateMessages
import dev.picode.mobile.update.UpdateState
import kotlin.math.roundToInt

/** How the phone reaches the PC, said without jargon. */
enum class LinkKind { Direct, Away, Off }

/** Every category of Settings has its own page; the root screen is a menu into them. */
private enum class SettingsPage { Connection, Connectors, Appearance, Widgets, Voice, NewSessions, Sessions, Notifications, Language, Privacy, About }

private const val PRIVACY_POLICY_URL = "https://www.getpicode.app/legal/privacy"
private const val SUPPORT_URL = "https://github.com/Tomas-Platero/PiCode-mobile/issues"
private const val DISCORD_URL = "https://discord.gg/sZacr47FsY"

@Composable
fun SettingsScreen(
  link: LinkKind,
  themeMode: ThemeMode,
  onThemeMode: (ThemeMode) -> Unit,
  widgetLook: WidgetLook,
  onWidgetLook: (WidgetLook) -> Unit,
  /** Go straight to the widgets page, once. */
  openWidgets: Boolean,
  onWidgetsOpened: () -> Unit,
  animations: Boolean,
  onAnimations: (Boolean) -> Unit,
  voiceInput: Boolean,
  onVoiceInput: (Boolean) -> Unit,
  sessionStyle: SessionStyle,
  onSessionStyle: (SessionStyle) -> Unit,
  notifications: Boolean,
  onNotifications: (Boolean) -> Unit,
  appLock: Boolean,
  onAppLock: (Boolean) -> Unit,
  telemetry: Boolean,
  onTelemetry: (Boolean) -> Unit,
  mobileSettings: MobileSettings? = null,
  appVersion: String,
  update: UpdateState,
  onCheckUpdates: () -> Unit,
  onStartUpdate: () -> Unit,
  onOpenWhatsNew: () -> Unit,
  onPairAgain: () -> Unit,
  onUnpair: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  latencyMs: Long? = null,
  lastSyncAt: Long? = null,
  onProbeLatency: () -> Unit = {},
  onSync: () -> Unit = {},
  connectors: ConnectorsState = ConnectorsState(),
  onRefreshConnectors: () -> Unit = {},
  onOpenConnectors: () -> Unit = {},
) {
  val context = LocalContext.current
  var pageName by rememberSaveable { mutableStateOf<String?>(null) }
  val page = SettingsPage.entries.firstOrNull { it.name == pageName }
  LaunchedEffect(openWidgets) {
    if (openWidgets) {
      pageName = SettingsPage.Widgets.name
      onWidgetsOpened()
    }
  }
  var confirmUnpair by remember { mutableStateOf(false) }
  var cacheCleared by remember { mutableStateOf(false) }
  var cacheBytes by remember { mutableStateOf(ArtifactFiles.cacheBytes(context)) }
  var cacheFiles by remember { mutableStateOf(ArtifactFiles.cacheFiles(context)) }
  var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
  // True between asking for the system permission (or being blocked) and getting it granted.
  var pendingEnable by remember { mutableStateOf(false) }
  var permissionAsked by remember { mutableStateOf(false) }
  val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    notificationsAllowed = granted
    if (granted) {
      pendingEnable = false
      onNotifications(true)
    }
  }
  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    val allowed = canPostNotifications(context)
    notificationsAllowed = allowed
    if (allowed && pendingEnable) {
      pendingEnable = false
      onNotifications(true)
    }
  }

  BackHandler {
    if (page != null) pageName = null else onBack()
  }

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
    if (page == null) {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, color = PiCodeColors.Foreground)
          Text(stringResource(R.string.settings_subtitle), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
        }
        PiScene(Scene.Wrench, 84.dp, Modifier.padding(start = 12.dp))
      }

      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        MenuGroup(stringResource(R.string.settings_group_preferences)) {
          MenuRow(
            icon = PiGlyph.Sparkle,
            title = stringResource(R.string.settings_appearance),
            summary = themeLabel(themeMode),
            onClick = { pageName = SettingsPage.Appearance.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Cards,
            title = stringResource(R.string.settings_widgets),
            summary = themeLabel(widgetLook.mode),
            onClick = { pageName = SettingsPage.Widgets.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Mic,
            title = stringResource(R.string.settings_voice),
            summary = stringResource(if (voiceInput && mobileSettings?.voiceEnabled != false) R.string.settings_on else R.string.settings_off),
            onClick = { pageName = SettingsPage.Voice.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.FilePlus,
            title = stringResource(R.string.settings_new_sessions),
            summary = newSessionDefaultsSummary(mobileSettings),
            onClick = { pageName = SettingsPage.NewSessions.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Cards,
            title = stringResource(R.string.settings_sessions),
            summary = styleLabel(sessionStyle),
            onClick = { pageName = SettingsPage.Sessions.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Bell,
            title = stringResource(R.string.settings_notifications),
            summary = stringResource(
              when {
                notifications && !notificationsAllowed -> R.string.settings_notifications_permission_off
                notifications -> R.string.settings_on
                else -> R.string.settings_off
              },
            ),
            onClick = { pageName = SettingsPage.Notifications.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Book,
            title = stringResource(R.string.settings_language),
            summary = chosenLanguage(context) ?: stringResource(R.string.settings_language_now),
            onClick = { pageName = SettingsPage.Language.name },
          )
        }

        MenuGroup(stringResource(R.string.settings_connection)) {
          MenuRow(
            icon = PiGlyph.Plug,
            title = stringResource(R.string.settings_connection),
            summary = linkLabel(link),
            onClick = { pageName = SettingsPage.Connection.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Cube,
            title = stringResource(R.string.settings_connectors),
            summary = if (connectors.connected > 0) stringResource(R.string.connectors_count, connectors.connected) else stringResource(R.string.connectors_summary),
            onClick = { pageName = SettingsPage.Connectors.name; onRefreshConnectors() },
          )
        }

        MenuGroup(stringResource(R.string.settings_group_more)) {
          MenuRow(
            icon = PiGlyph.Sparkle,
            title = stringResource(R.string.whats_new_title),
            summary = stringResource(R.string.settings_whats_new_summary, versionName(context)),
            onClick = onOpenWhatsNew,
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Shield,
            title = stringResource(R.string.settings_privacy),
            summary = stringResource(R.string.settings_privacy_summary),
            onClick = { pageName = SettingsPage.Privacy.name },
          )
          MenuDivider()
          MenuRow(
            icon = PiGlyph.Info,
            title = stringResource(R.string.settings_about),
            summary = update.available?.let { stringResource(R.string.settings_update_available, it.version) }
              ?: stringResource(R.string.settings_version, versionName(context)),
            onClick = { pageName = SettingsPage.About.name },
          )
        }

        Spacer(Modifier.height(28.dp))
      }
    } else {
      PageHeader(
        title = stringResource(
          when (page) {
            SettingsPage.Connection -> R.string.settings_connection
            SettingsPage.Connectors -> R.string.settings_connectors
            SettingsPage.Appearance -> R.string.settings_appearance
            SettingsPage.Widgets -> R.string.settings_widgets
            SettingsPage.Voice -> R.string.settings_voice
            SettingsPage.NewSessions -> R.string.settings_new_sessions
            SettingsPage.Sessions -> R.string.settings_sessions
            SettingsPage.Notifications -> R.string.settings_notifications
            SettingsPage.Language -> R.string.settings_language
            SettingsPage.Privacy -> R.string.settings_privacy
            SettingsPage.About -> R.string.settings_about
          },
        ),
        onBack = { pageName = null },
      )

      Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (page) {
          SettingsPage.Connection -> Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val (dot, line) =
              when (link) {
                LinkKind.Direct -> PiCodeColors.Added to stringResource(R.string.settings_link_direct)
                LinkKind.Away -> PiCodeColors.Accent to stringResource(R.string.settings_link_away)
                LinkKind.Off -> PiCodeColors.Disabled to stringResource(R.string.settings_link_off)
              }
            SectionCard(PiGlyph.Plug, stringResource(R.string.settings_connection)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
                Text(line, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
              }
              CardDivider()
              InfoRow(
                icon = PiGlyph.Clock,
                title = stringResource(R.string.settings_latency),
                value = latencyMs?.let { "$it ms" } ?: "—",
              )
              CardDivider()
              InfoRow(
                icon = PiGlyph.Plug,
                title = stringResource(R.string.settings_sync_state),
                value = lastSyncAt?.let { relativeTime(it) } ?: "—",
              )
              Row(Modifier.padding(top = 12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = onProbeLatency, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                  Text(stringResource(R.string.settings_probe_latency), color = PiCodeColors.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(onClick = onSync, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                  Text(stringResource(R.string.settings_sync_now), color = PiCodeColors.Foreground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }
              OutlinedButton(onClick = onPairAgain, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 8.dp).fillMaxWidth()) {
                Text(stringResource(R.string.settings_pair_again), color = PiCodeColors.Foreground)
              }
            }
            SectionCard(PiGlyph.Warning, stringResource(R.string.settings_unpair_title)) {
              Text(stringResource(R.string.settings_unpair_note), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
              val dangerShape = RoundedCornerShape(12.dp)
              Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().clip(dangerShape).background(PiCodeColors.DangerSoft)
                  .border(1.dp, PiCodeColors.Danger.copy(alpha = 0.5f), dangerShape)
                  .clickable { confirmUnpair = true }.padding(vertical = 11.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(stringResource(R.string.settings_unpair), color = PiCodeColors.Danger, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
              }
            }
          }

          SettingsPage.Connectors -> SectionCard(PiGlyph.Cube, stringResource(R.string.settings_connectors)) {
            ConnectorsList(connectors, online = link != LinkKind.Off, onRefresh = onRefreshConnectors, onOpenOnPc = onOpenConnectors)
          }

          SettingsPage.Widgets -> SectionCard(PiGlyph.Cards, stringResource(R.string.settings_widgets)) {
            WidgetLookSettings(widgetLook, onWidgetLook)
          }

          SettingsPage.Appearance -> {
            SectionCard(PiGlyph.Sparkle, stringResource(R.string.settings_appearance)) {
              Text(stringResource(R.string.settings_theme), color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
              ThemeOptions(themeMode, onThemeMode)
              Note(stringResource(R.string.settings_theme_hint))
              CardDivider()
              ToggleRow(
                icon = PiGlyph.Sparkle,
                title = stringResource(R.string.settings_animations),
                hint = stringResource(R.string.settings_animations_hint),
                checked = animations,
                onCheckedChange = onAnimations,
              )
            }
          }

          SettingsPage.Voice -> {
            val pcVoiceOn = mobileSettings?.voiceEnabled != false
            val interimOn = mobileSettings?.voiceInterim != false
            val fixedLanguage = mobileSettings?.voiceLanguage
            SectionCard(PiGlyph.Mic, stringResource(R.string.settings_voice)) {
              ToggleRow(
                icon = PiGlyph.Mic,
                title = stringResource(R.string.settings_voice_input),
                hint = stringResource(R.string.settings_voice_hint),
                checked = voiceInput && pcVoiceOn,
                enabled = pcVoiceOn,
                onCheckedChange = { if (pcVoiceOn) onVoiceInput(it) },
              )
              if (!pcVoiceOn) Note(stringResource(R.string.settings_voice_pc_off))
              CardDivider()
              InfoRow(
                icon = PiGlyph.Book,
                title = stringResource(R.string.settings_language),
                value = fixedLanguage?.let { stringResource(R.string.settings_voice_language_pc, it) } ?: stringResource(R.string.settings_language_now),
              )
              CardDivider()
              InfoRow(
                icon = PiGlyph.Sparkle,
                title = stringResource(R.string.settings_voice_interim),
                value = stringResource(if (interimOn) R.string.settings_on else R.string.settings_off),
              )
            }
          }

          SettingsPage.NewSessions -> SectionCard(PiGlyph.FilePlus, stringResource(R.string.settings_new_sessions)) {
            InfoRow(
              icon = PiGlyph.Cube,
              title = stringResource(R.string.controls_model),
              value = mobileSettings?.defaultModel ?: stringResource(R.string.settings_pc_defaults),
            )
            CardDivider()
            InfoRow(
              icon = PiGlyph.Sparkle,
              title = stringResource(R.string.new_session_reasoning),
              value = mobileSettings?.defaultThinking ?: stringResource(R.string.settings_pc_defaults),
            )
            CardDivider()
            InfoRow(
              icon = PiGlyph.List,
              title = stringResource(R.string.new_session_plan),
              value = stringResource(if (mobileSettings?.defaultPlan == true) R.string.settings_on else R.string.settings_off),
            )
            Note(stringResource(R.string.settings_from_pc))
          }

          SettingsPage.Sessions -> SectionCard(PiGlyph.Cards, stringResource(R.string.settings_sessions)) {
            Text(stringResource(R.string.settings_session_style), color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Row(
              Modifier.fillMaxWidth().padding(top = 10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              StyleOption(
                modifier = Modifier.weight(1f),
                style = SessionStyle.Cards,
                label = stringResource(R.string.settings_style_cards),
                selected = sessionStyle == SessionStyle.Cards,
                onClick = { onSessionStyle(SessionStyle.Cards) },
              )
              StyleOption(
                modifier = Modifier.weight(1f),
                style = SessionStyle.List,
                label = stringResource(R.string.settings_style_list),
                selected = sessionStyle == SessionStyle.List,
                onClick = { onSessionStyle(SessionStyle.List) },
              )
            }
            Note(stringResource(R.string.settings_style_hint))
            Note(stringResource(R.string.settings_style_refresh_hint))
          }

          SettingsPage.Notifications -> SectionCard(PiGlyph.Bell, stringResource(R.string.settings_notifications)) {
            // The switch is only on when the app toggle AND the system permission allow notifications.
            ToggleRow(
              icon = PiGlyph.Bell,
              title = stringResource(R.string.settings_notifications_title),
              hint = stringResource(R.string.settings_notifications_hint),
              checked = notifications && notificationsAllowed,
              onCheckedChange = { want ->
                if (!want) {
                  pendingEnable = false
                  onNotifications(false)
                } else if (canPostNotifications(context)) {
                  pendingEnable = false
                  onNotifications(true)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionAsked) {
                  pendingEnable = true
                  permissionAsked = true
                  notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  // Already asked (or blocked): the system only lets the person allow it in its own settings.
                  pendingEnable = true
                  openNotificationSettings(context)
                }
              },
            )
            if (!notificationsAllowed && (notifications || pendingEnable)) {
              Note(stringResource(R.string.settings_notifications_blocked))
              OutlinedButton(onClick = { openNotificationSettings(context) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.settings_notifications_open), color = PiCodeColors.Foreground)
              }
            }
          }

          SettingsPage.Language -> SectionCard(PiGlyph.Book, stringResource(R.string.settings_language)) {
            Text(chosenLanguage(context) ?: stringResource(R.string.settings_language_now), color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              OutlinedButton(onClick = { openLanguageSettings(context) }, shape = RoundedCornerShape(12.dp), modifier = Modifier.padding(top = 10.dp)) {
                Text(stringResource(R.string.settings_language_change), color = PiCodeColors.Foreground)
              }
            }
          }

          SettingsPage.Privacy -> SectionCard(PiGlyph.Shield, stringResource(R.string.settings_privacy)) {
            val lockable = canLock(context)
            // Both ways need the owner: otherwise whoever holds an open phone could turn it off.
            val change = rememberUnlock { onAppLock(!appLock) }
            ToggleRow(
              icon = PiGlyph.Lock,
              title = stringResource(R.string.settings_lock_title),
              hint = stringResource(if (lockable) R.string.settings_lock_hint else R.string.settings_lock_unavailable),
              checked = appLock && lockable,
              onCheckedChange = { change() },
              enabled = lockable,
            )
            CardDivider()
            Body(stringResource(R.string.settings_privacy_note))
            Note(stringResource(R.string.settings_perf_note))
            CardDivider()
            InfoRow(
              icon = PiGlyph.File,
              title = stringResource(R.string.privacy_cache_title),
              value = stringResource(
                R.string.privacy_cache_summary,
                formatSize(cacheBytes, java.util.Locale.getDefault()),
                cacheFiles,
              ),
            )
            val clearShape = RoundedCornerShape(12.dp)
            Box(
              Modifier.padding(top = 10.dp).fillMaxWidth().clip(clearShape).background(PiCodeColors.DangerSoft)
                .border(1.dp, PiCodeColors.Danger.copy(alpha = 0.5f), clearShape)
                .clickable(enabled = cacheFiles > 0 || cacheBytes > 0) {
                  ArtifactFiles.clear(context)
                  cacheCleared = true
                  cacheBytes = 0
                  cacheFiles = 0
                }.padding(vertical = 11.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                stringResource(R.string.settings_clear_cache),
                color = if (cacheFiles > 0 || cacheBytes > 0) PiCodeColors.Danger else PiCodeColors.Disabled,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
              )
            }
            if (cacheCleared) Note(stringResource(R.string.settings_cache_cleared))
          }

          SettingsPage.About -> {
            UpdateCard(update, onCheckUpdates, onStartUpdate)
            SectionCard(PiGlyph.Info, stringResource(R.string.settings_about)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                  Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
                  contentAlignment = Alignment.Center,
                ) { PiIcon(PiGlyph.Cube, PiCodeColors.Accent, 22.dp) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                  Text("PiCode Mobile", color = PiCodeColors.Foreground, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                  Text(
                    stringResource(R.string.settings_version, appVersion.ifBlank { versionName(context) }),
                    color = PiCodeColors.Muted,
                    style = MaterialTheme.typography.bodySmall,
                  )
                }
              }
              CardDivider()
              LinkRow(
                icon = PiGlyph.Shield,
                title = stringResource(R.string.settings_privacy_policy),
                hint = stringResource(R.string.settings_privacy_policy_hint),
                onClick = { openUrl(context, PRIVACY_POLICY_URL) },
              )
              CardDivider()
              LinkRow(
                icon = PiGlyph.Bug,
                title = stringResource(R.string.settings_support),
                hint = stringResource(R.string.settings_support_hint),
                onClick = { openUrl(context, SUPPORT_URL) },
              )
              CardDivider()
              LinkRow(
                icon = PiGlyph.Chat,
                title = stringResource(R.string.settings_discord),
                hint = stringResource(R.string.settings_discord_hint),
                onClick = { openUrl(context, DISCORD_URL) },
              )
              CardDivider()
              ToggleRow(
                icon = PiGlyph.Sparkle,
                title = stringResource(R.string.settings_telemetry),
                hint = stringResource(R.string.settings_telemetry_hint),
                checked = telemetry,
                onCheckedChange = onTelemetry,
              )
            }
          }
        }

        Spacer(Modifier.height(28.dp))
      }
    }
  }

  if (confirmUnpair) {
    AlertDialog(
      onDismissRequest = { confirmUnpair = false },
      containerColor = PiCodeColors.Surface,
      title = { Text(stringResource(R.string.settings_unpair_title)) },
      text = { Text(stringResource(R.string.settings_unpair_body), color = PiCodeColors.Muted) },
      confirmButton = {
        TextButton(onClick = { confirmUnpair = false; onUnpair() }) { Text(stringResource(R.string.action_unpair), color = PiCodeColors.Danger) }
      },
      dismissButton = { TextButton(onClick = { confirmUnpair = false }) { Text(stringResource(R.string.action_cancel), color = PiCodeColors.Muted) } },
    )
  }
}

@Composable
private fun UpdateCard(update: UpdateState, onCheck: () -> Unit, onStartUpdate: () -> Unit) {
  val info = update.available
  val percent = ((update.progress ?: 0f) * 100f).roundToInt().coerceIn(0, 100)
  SectionCard(PiGlyph.Sparkle, stringResource(R.string.settings_updates)) {
    val headline = when {
      update.downloading -> stringResource(R.string.settings_update_downloading, percent)
      update.checking -> stringResource(R.string.settings_checking_updates)
      info != null -> stringResource(R.string.settings_update_available, info.version)
      update.message != null -> localized(update.message)
      update.lastChecked != null -> stringResource(R.string.settings_up_to_date)
      else -> ""
    }
    if (headline.isNotEmpty()) {
      Text(
        headline,
        color = when {
          info == null && update.message != null && update.message != UpdateMessages.LATEST -> PiCodeColors.Danger
          else -> PiCodeColors.Foreground
        },
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
      )
    }
    if (update.downloading) {
      LinearProgressIndicator(
        progress = { update.progress ?: 0f },
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).clip(RoundedCornerShape(50)),
        color = PiCodeColors.Accent,
        trackColor = PiCodeColors.GlassBorder,
      )
    }
    update.message?.let { message ->
      if (info != null && !update.downloading) {
        val notice = message == UpdateMessages.ALLOW_INSTALLS || message == UpdateMessages.OPENING_INSTALLER
        Text(
          localized(message),
          color = if (notice) PiCodeColors.Muted else PiCodeColors.Danger,
          style = MaterialTheme.typography.bodySmall,
          modifier = Modifier.padding(top = 8.dp),
        )
      }
    }
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
      if (info != null && !update.downloading && !update.checking) {
        Button(onClick = onStartUpdate, shape = RoundedCornerShape(12.dp)) {
          Text(
            when {
              update.waitingPermission -> stringResource(R.string.settings_update_allow)
              update.readyPath != null -> stringResource(R.string.settings_update_install)
              else -> stringResource(R.string.settings_update_button, info.version)
            },
          )
        }
      } else {
        OutlinedButton(
          onClick = onCheck,
          enabled = !update.checking && !update.downloading,
          shape = RoundedCornerShape(12.dp),
        ) {
          Text(stringResource(R.string.settings_check_updates), color = PiCodeColors.Foreground)
        }
      }
    }
    Note(stringResource(R.string.settings_updates_note))
  }
}

@Composable
private fun themeLabel(mode: ThemeMode): String = stringResource(
  when (mode) {
    ThemeMode.Dark -> R.string.settings_theme_dark
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.System -> R.string.settings_theme_system
  },
)

@Composable
private fun styleLabel(style: SessionStyle): String = stringResource(
  when (style) {
    SessionStyle.Cards -> R.string.settings_style_cards
    SessionStyle.List -> R.string.settings_style_list
  },
)

@Composable
private fun linkLabel(link: LinkKind): String = stringResource(
  when (link) {
    LinkKind.Direct -> R.string.settings_link_direct
    LinkKind.Away -> R.string.settings_link_away
    LinkKind.Off -> R.string.settings_link_off
  },
)

@Composable
private fun newSessionDefaultsSummary(settings: MobileSettings?): String {
  if (settings?.defaultPlan == true) return stringResource(R.string.new_session_plan)
  settings?.defaultModel?.let { return it }
  settings?.defaultThinking?.let { return it }
  return stringResource(R.string.settings_pc_defaults)
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit) {
  val backLabel = stringResource(R.string.action_back)
  Row(
    Modifier.fillMaxWidth().padding(bottom = 2.dp),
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
    Text(
      title,
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.SemiBold,
      color = PiCodeColors.Foreground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun MenuGroup(title: String, content: @Composable () -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(
      title.uppercase(),
      color = PiCodeColors.Muted,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      letterSpacing = 0.8.sp,
      modifier = Modifier.padding(start = 4.dp),
    )
    val shape = RoundedCornerShape(20.dp)
    Column(
      Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
        .border(1.dp, PiCodeColors.GlassBorder, shape),
    ) { content() }
  }
}

@Composable
private fun MenuRow(icon: PiGlyph, title: String, summary: String, onClick: () -> Unit) {
  Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(PiCodeColors.Accent.copy(alpha = 0.12f)),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, PiCodeColors.Accent, 19.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(summary, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    PiIcon(PiGlyph.ChevronRight, PiCodeColors.Muted.copy(alpha = 0.7f), 18.dp)
  }
}

@Composable
private fun MenuDivider() {
  HorizontalDivider(color = PiCodeColors.GlassBorder, modifier = Modifier.padding(horizontal = 14.dp))
}

/** The language the person picked for this app, named in itself; null while the app follows the phone. */
@Composable
private fun chosenLanguage(context: Context): String? {
  LocalConfiguration.current // recompose when the language changes
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
  val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
  if (locales.isEmpty) return null
  val locale = locales[0]
  return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
}

private fun openLanguageSettings(context: Context) {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
    context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
  }
}

private fun openNotificationSettings(context: Context) {
  runCatching {
    context.startActivity(
      Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
  }.onFailure {
    runCatching {
      context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
      )
    }
  }
}

private fun openUrl(context: Context, url: String) {
  runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun canPostNotifications(context: Context): Boolean =
  Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

private fun versionName(context: Context): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

@Composable
private fun SectionCard(icon: PiGlyph, title: String, content: @Composable () -> Unit) {
  val shape = RoundedCornerShape(20.dp)
  Column(
    Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.GlassTranslucent)
      .border(1.dp, PiCodeColors.GlassBorder, shape).padding(14.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.padding(bottom = 10.dp),
    ) {
      Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) { PiIcon(icon, PiCodeColors.Accent, 15.dp) }
      Text(
        title.uppercase(),
        color = PiCodeColors.Muted,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
      )
    }
    content()
  }
}

@Composable
internal fun CardDivider() {
  HorizontalDivider(color = PiCodeColors.GlassBorder, modifier = Modifier.padding(vertical = 12.dp))
}

@Composable
private fun ToggleRow(
  icon: PiGlyph,
  title: String,
  hint: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  enabled: Boolean = true,
) {
  Row(
    Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.55f),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.OverlaySurface),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, PiCodeColors.Foreground.copy(alpha = 0.85f), 18.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(hint, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
    PiSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
  }
}

@Composable
private fun PiSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
  Switch(
    checked = checked,
    onCheckedChange = onCheckedChange,
    enabled = enabled,
    colors = SwitchDefaults.colors(
      checkedThumbColor = Color.White,
      checkedTrackColor = PiCodeColors.Primary,
      checkedBorderColor = PiCodeColors.Primary,
      uncheckedThumbColor = PiCodeColors.Muted,
      uncheckedTrackColor = PiCodeColors.OverlaySurface,
      uncheckedBorderColor = PiCodeColors.GlassBorderStrong,
    ),
  )
}

@Composable
internal fun ThemeOptions(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
  Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    for ((mode, icon) in listOf(ThemeMode.Dark to PiGlyph.Moon, ThemeMode.Light to PiGlyph.Sun, ThemeMode.System to PiGlyph.Monitor)) {
      ThemeOption(mode, themeLabel(mode), icon, selected = selected == mode, onClick = { onSelect(mode) }, modifier = Modifier.weight(1f))
    }
  }
}

@Composable
private fun RowScope.ThemeOption(
  mode: ThemeMode,
  label: String,
  icon: PiGlyph,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(15.dp)
  val tint = if (selected) PiCodeColors.Accent else PiCodeColors.Foreground
  Column(
    modifier.clip(shape)
      .background(if (selected) PiCodeColors.Accent.copy(alpha = 0.14f) else PiCodeColors.OverlaySurface)
      .border(1.dp, if (selected) PiCodeColors.Accent.copy(alpha = 0.6f) else PiCodeColors.GlassBorder, shape)
      .clickable(onClick = onClick).padding(vertical = 11.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    // A tiny swatch of each look: dark, light, or the system's split.
    val swatch: Brush = when (mode) {
      ThemeMode.Dark -> SolidColor(Color(0xFF070B12))
      ThemeMode.Light -> SolidColor(Color(0xFFF8FAFC))
      ThemeMode.System -> Brush.horizontalGradient(listOf(Color(0xFF070B12), Color(0xFFF8FAFC)))
    }
    Box(
      Modifier.size(width = 30.dp, height = 17.dp).clip(RoundedCornerShape(5.dp)).background(swatch)
        .border(1.dp, PiCodeColors.GlassBorderStrong, RoundedCornerShape(5.dp)),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, if (mode == ThemeMode.Light) Color(0xFF0F172A) else Color(0xFFF3F4F6), 11.dp) }
    Text(label, color = tint, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
  }
}

@Composable
private fun RowScope.StyleOption(
  style: SessionStyle,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val shape = RoundedCornerShape(15.dp)
  val tint = if (selected) PiCodeColors.Accent else PiCodeColors.Muted
  Row(
    modifier.clip(shape)
      .background(if (selected) PiCodeColors.Accent.copy(alpha = 0.14f) else PiCodeColors.OverlaySurface)
      .border(1.dp, if (selected) PiCodeColors.Accent.copy(alpha = 0.6f) else PiCodeColors.GlassBorder, shape)
      .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    StylePreview(style, tint)
    Text(
      label,
      color = if (selected) PiCodeColors.Accent else PiCodeColors.Foreground,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
      maxLines = 1,
    )
  }
}

@Composable
private fun StylePreview(style: SessionStyle, tint: Color) {
  when (style) {
    SessionStyle.Cards -> Column(Modifier.width(30.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      repeat(2) {
        Column(
          Modifier.fillMaxWidth().height(15.dp).clip(RoundedCornerShape(4.dp))
            .background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .padding(horizontal = 3.dp, vertical = 3.dp),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Box(Modifier.fillMaxWidth(0.7f).height(3.dp).clip(RoundedCornerShape(50)).background(tint))
          Box(Modifier.fillMaxWidth(0.45f).height(2.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.5f)))
        }
      }
    }
    SessionStyle.List -> Column(Modifier.width(30.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      repeat(3) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
          Box(Modifier.size(4.dp).clip(CircleShape).background(tint))
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Box(Modifier.fillMaxWidth(0.8f).height(2.5.dp).clip(RoundedCornerShape(50)).background(tint))
            Box(Modifier.fillMaxWidth(0.5f).height(2.dp).clip(RoundedCornerShape(50)).background(tint.copy(alpha = 0.45f)))
          }
        }
      }
    }
  }
}

@Composable
private fun LinkRow(icon: PiGlyph, title: String, hint: String, onClick: () -> Unit) {
  val shape = RoundedCornerShape(12.dp)
  Row(
    Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.OverlaySurface),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, PiCodeColors.Foreground.copy(alpha = 0.85f), 18.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
      Text(hint, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
    }
    PiIcon(PiGlyph.External, PiCodeColors.Muted, 16.dp)
  }
}

/** A read-only value owned by PiCode on the PC: label over its current value. */
@Composable
private fun InfoRow(icon: PiGlyph, title: String, value: String) {
  Row(
    Modifier.fillMaxWidth().padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(PiCodeColors.OverlaySurface),
      contentAlignment = Alignment.Center,
    ) { PiIcon(icon, PiCodeColors.Foreground.copy(alpha = 0.85f), 18.dp) }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(title, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
      Text(
        value,
        color = PiCodeColors.Foreground,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun Body(text: String) = Text(text, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge)

@Composable
internal fun Note(text: String) =
  Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp))
