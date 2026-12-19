package dev.picode.mobile.ui.chat

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.picode.mobile.R
import dev.picode.mobile.chat.ScheduleTimes
import dev.picode.mobile.chat.ScheduledState
import dev.picode.mobile.i18n.localized
import dev.picode.mobile.ui.theme.PiCodeColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Compose a message for later: quick offsets, a custom date/time, and the chat's pending schedule. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleSheet(
  initialMessage: String,
  scheduled: ScheduledState,
  onDismiss: () -> Unit,
  onSchedule: (String, Long) -> Unit,
  onCancelScheduled: (String) -> Unit,
) {
  val context = LocalContext.current
  val zone = remember { ZoneId.systemDefault() }
  val locale = LocalConfiguration.current.locales[0]
  var message by rememberSaveable { mutableStateOf(initialMessage) }
  var at by rememberSaveable { mutableStateOf(ScheduleTimes.inTenMinutes(System.currentTimeMillis())) }

  ModalBottomSheet(onDismissRequest = onDismiss, containerColor = PiCodeColors.Surface) {
    Column(
      Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
      OutlinedTextField(
        value = message,
        onValueChange = { message = it },
        label = { Text(stringResource(R.string.schedule_message)) },
        modifier = Modifier.fillMaxWidth(),
        maxLines = 5,
      )
      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        QuickOption(stringResource(R.string.schedule_quick_10)) { at = ScheduleTimes.inTenMinutes(System.currentTimeMillis()) }
        QuickOption(stringResource(R.string.schedule_quick_hour)) { at = ScheduleTimes.inOneHour(System.currentTimeMillis()) }
        QuickOption(stringResource(R.string.schedule_quick_tomorrow)) { at = ScheduleTimes.tomorrowAtNine(System.currentTimeMillis(), zone) }
      }
      Text(
        stringResource(R.string.schedule_when, ScheduleTimes.format(at, zone, locale)),
        style = MaterialTheme.typography.bodyMedium,
        color = PiCodeColors.Accent,
      )
      OutlinedButton(
        onClick = {
          val current = Instant.ofEpochMilli(at).atZone(zone)
          DatePickerDialog(
            context,
            { _, year, month, day ->
              TimePickerDialog(
                context,
                { _, hour, minute ->
                  at = LocalDateTime.of(year, month + 1, day, hour, minute).atZone(zone).toInstant().toEpochMilli()
                },
                current.hour,
                current.minute,
                true,
              ).show()
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
          ).show()
        },
      ) { Text(stringResource(R.string.schedule_custom)) }
      Button(
        onClick = { onSchedule(message.trim(), at) },
        enabled = message.isNotBlank() && at > System.currentTimeMillis() && !scheduled.adding,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
      ) {
        if (scheduled.adding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PiCodeColors.Foreground)
        else Text(stringResource(R.string.schedule_action))
      }
      scheduled.error?.let {
        Text(localized(it), color = PiCodeColors.Danger, style = MaterialTheme.typography.bodySmall)
      }
      Box(Modifier.fillMaxWidth().height(1.dp).background(PiCodeColors.Border))
      Text(stringResource(R.string.schedule_upcoming), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      when {
        scheduled.loading && scheduled.items.isEmpty() ->
          Text(stringResource(R.string.schedule_loading), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        scheduled.items.isEmpty() ->
          Text(stringResource(R.string.schedule_none), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        else ->
          scheduled.items.forEach { item ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Column(Modifier.weight(1f)) {
                Text(item.message, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ScheduleTimes.format(item.at, zone, locale), color = PiCodeColors.Muted, style = MaterialTheme.typography.labelSmall)
              }
              TextButton(onClick = { onCancelScheduled(item.id) }, enabled = scheduled.cancelling == null) {
                if (scheduled.cancelling == item.id) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = PiCodeColors.Accent)
                else Text(stringResource(R.string.action_cancel), color = PiCodeColors.Danger)
              }
            }
          }
      }
    }
  }
}

@Composable
private fun QuickOption(label: String, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Text(
    label,
    style = MaterialTheme.typography.labelLarge,
    modifier = Modifier.clip(shape).border(1.dp, PiCodeColors.Border, shape).clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 7.dp),
  )
}
