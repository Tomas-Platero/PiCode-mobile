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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
import dev.picode.mobile.ui.components.PiGlyph
import dev.picode.mobile.ui.components.PiIcon
import dev.picode.mobile.ui.theme.PiCodeColors
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Compose a message for later in the same Midnight Glass language as the dock. */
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

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    containerColor = PiCodeColors.Glass,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    dragHandle = { BottomSheetDefaults.DragHandle(color = PiCodeColors.GlassBorderStrong) },
  ) {
    Column(
      Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(PiCodeColors.Accent.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center,
        ) { PiIcon(PiGlyph.Clock, PiCodeColors.Accent, 19.dp) }
        Text(stringResource(R.string.schedule_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
      }

      val fieldShape = RoundedCornerShape(16.dp)
      Column(
        Modifier.fillMaxWidth().clip(fieldShape).background(PiCodeColors.GlassField)
          .border(1.dp, PiCodeColors.GlassBorder, fieldShape).padding(horizontal = 14.dp, vertical = 12.dp),
      ) {
        Text(stringResource(R.string.schedule_message), style = MaterialTheme.typography.labelSmall, color = PiCodeColors.Muted)
        BasicTextField(
          value = message,
          onValueChange = { message = it },
          textStyle = MaterialTheme.typography.bodyLarge.copy(color = PiCodeColors.Foreground, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
          cursorBrush = SolidColor(PiCodeColors.Accent),
          maxLines = 5,
          modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
      }

      Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        QuickOption(PiGlyph.Clock, stringResource(R.string.schedule_quick_10)) { at = ScheduleTimes.inTenMinutes(System.currentTimeMillis()) }
        QuickOption(PiGlyph.Clock, stringResource(R.string.schedule_quick_hour)) { at = ScheduleTimes.inOneHour(System.currentTimeMillis()) }
        QuickOption(PiGlyph.Calendar, stringResource(R.string.schedule_quick_tomorrow)) { at = ScheduleTimes.tomorrowAtNine(System.currentTimeMillis(), zone) }
      }

      val customShape = RoundedCornerShape(14.dp)
      Row(
        Modifier.fillMaxWidth().clip(customShape).background(PiCodeColors.OverlaySurface)
          .border(1.dp, PiCodeColors.GlassBorder, customShape)
          .clickable {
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
          }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        PiIcon(PiGlyph.Calendar, PiCodeColors.Muted, 18.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(stringResource(R.string.schedule_when, ScheduleTimes.format(at, zone, locale)), style = MaterialTheme.typography.bodyMedium, color = PiCodeColors.Accent, fontWeight = FontWeight.Medium)
          Text(stringResource(R.string.schedule_custom), style = MaterialTheme.typography.labelSmall, color = PiCodeColors.Muted)
        }
      }

      val canSchedule = message.isNotBlank() && at > System.currentTimeMillis() && !scheduled.adding
      val buttonShape = RoundedCornerShape(14.dp)
      Box(
        Modifier.fillMaxWidth().height(48.dp).clip(buttonShape)
          .background(
            if (canSchedule) Brush.horizontalGradient(listOf(PiCodeColors.Accent, PiCodeColors.Primary))
            else SolidColor(PiCodeColors.Selection.copy(alpha = 0.55f)),
          )
          .clickable(enabled = canSchedule) { onSchedule(message.trim(), at) },
        contentAlignment = Alignment.Center,
      ) {
        if (scheduled.adding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
        else Text(stringResource(R.string.schedule_action), color = if (canSchedule) Color.White else PiCodeColors.Disabled, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      }

      scheduled.error?.let {
        GlassNotice(
          text = localized(it),
          icon = PiGlyph.Warning,
          container = PiCodeColors.DangerSoft,
          content = PiCodeColors.Danger,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Box(Modifier.fillMaxWidth().height(1.dp).background(PiCodeColors.GlassBorder))

      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PiIcon(PiGlyph.Clock, PiCodeColors.Muted, 16.dp)
        Text(stringResource(R.string.schedule_upcoming), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      }
      when {
        scheduled.loading && scheduled.items.isEmpty() ->
          Text(stringResource(R.string.schedule_loading), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        scheduled.items.isEmpty() ->
          Text(stringResource(R.string.schedule_none), color = PiCodeColors.Muted, style = MaterialTheme.typography.bodySmall)
        else ->
          scheduled.items.forEach { item ->
            val itemShape = RoundedCornerShape(16.dp)
            Row(
              Modifier.fillMaxWidth().clip(itemShape).background(PiCodeColors.OverlaySurface)
                .border(1.dp, PiCodeColors.GlassBorder, itemShape).padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Box(
                Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(PiCodeColors.Accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) { PiIcon(PiGlyph.Clock, PiCodeColors.Accent, 16.dp) }
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.message.ifBlank { stringResource(R.string.schedule_message) }, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(ScheduleTimes.format(item.at, zone, locale), color = PiCodeColors.Accent, style = MaterialTheme.typography.labelSmall)
              }
              Box(
                Modifier.clip(RoundedCornerShape(50)).clickable(enabled = scheduled.cancelling == null) { onCancelScheduled(item.id) }
                  .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
              ) {
                if (scheduled.cancelling == item.id) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = PiCodeColors.Danger)
                else Text(stringResource(R.string.action_cancel), color = PiCodeColors.Danger, style = MaterialTheme.typography.labelMedium)
              }
            }
          }
      }
    }
  }
}

@Composable
private fun QuickOption(glyph: PiGlyph, label: String, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Row(
    Modifier.height(34.dp).clip(shape).background(PiCodeColors.OverlaySurface)
      .border(1.dp, PiCodeColors.GlassBorder, shape).clickable(onClick = onClick).padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    PiIcon(glyph, PiCodeColors.Muted, 14.dp)
    Text(label, style = MaterialTheme.typography.labelMedium, color = PiCodeColors.Foreground)
  }
}
