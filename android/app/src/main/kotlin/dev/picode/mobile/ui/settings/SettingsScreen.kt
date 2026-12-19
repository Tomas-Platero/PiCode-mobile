package dev.picode.mobile.ui.settings

import dev.picode.mobile.ui.components.Scene
import dev.picode.mobile.ui.components.PiScene
import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.ui.artifacts.ArtifactFiles
import dev.picode.mobile.ui.theme.PiCodeColors

/** How the phone reaches the PC, said without jargon. */
enum class LinkKind { Direct, Away, Off }

@Composable
fun SettingsScreen(
  link: LinkKind,
  pcName: String?,
  animations: Boolean,
  onAnimations: (Boolean) -> Unit,
  onPairAgain: () -> Unit,
  onUnpair: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onBack)
  val context = LocalContext.current
  var confirmUnpair by remember { mutableStateOf(false) }
  var cacheCleared by remember { mutableStateOf(false) }

  Column(modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.nav_settings), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(stringResource(R.string.settings_subtitle), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodyMedium)
      }
      PiScene(Scene.Wrench, 80.dp, Modifier.padding(start = 12.dp))
    }

    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Group(stringResource(R.string.settings_connection)) {
        Body(
          stringResource(
            when (link) {
              LinkKind.Direct -> R.string.settings_link_direct
              LinkKind.Away -> R.string.settings_link_away
              LinkKind.Off -> R.string.settings_link_off
            },
          ),
        )
        if (pcName != null) Note("${stringResource(R.string.settings_pc)}: $pcName")
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedButton(onClick = onPairAgain) { Text(stringResource(R.string.settings_pair_again), color = PiCodeColors.Foreground) }
        }
        TextButton(onClick = { confirmUnpair = true }) { Text(stringResource(R.string.settings_unpair), color = PiCodeColors.Danger) }
      }

      Group(stringResource(R.string.settings_language)) {
        Body(chosenLanguage(context) ?: stringResource(R.string.settings_language_now))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          OutlinedButton(onClick = { openLanguageSettings(context) }, modifier = Modifier.padding(top = 10.dp)) {
            Text(stringResource(R.string.settings_language_change), color = PiCodeColors.Foreground)
          }
        }
      }

      Group(stringResource(R.string.settings_appearance)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Body(stringResource(R.string.settings_animations))
            Note(stringResource(R.string.settings_animations_hint))
          }
          Switch(checked = animations, onCheckedChange = onAnimations)
        }
      }

      Group(stringResource(R.string.settings_privacy)) {
        Body(stringResource(R.string.settings_privacy_note))
        Note(stringResource(R.string.settings_perf_note))
        OutlinedButton(onClick = { ArtifactFiles.clear(context); cacheCleared = true }, modifier = Modifier.padding(top = 10.dp)) {
          Text(stringResource(R.string.settings_clear_cache), color = PiCodeColors.Foreground)
        }
        if (cacheCleared) Note(stringResource(R.string.settings_cache_cleared))
      }

      Group(stringResource(R.string.settings_about)) {
        Body("PiCode Mobile")
        Note(stringResource(R.string.settings_version, versionName(context)))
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

private fun versionName(context: Context): String = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
  val shape = RoundedCornerShape(14.dp)
  Column(Modifier.fillMaxWidth().clip(shape).background(PiCodeColors.Surface).border(1.dp, PiCodeColors.Border, shape).padding(16.dp)) {
    Text(title, color = PiCodeColors.Muted, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 8.dp))
    content()
  }
}

@Composable
private fun Body(text: String) = Text(text, color = PiCodeColors.Foreground, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Note(text: String) =
  Text(text, color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
