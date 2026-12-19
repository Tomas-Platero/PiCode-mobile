package dev.picode.mobile.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.picode.mobile.MainActivity
import dev.picode.mobile.R

/** System notifications for session updates; still under the person's toggle and permission. */
object SystemNotifications {
  const val CHANNEL_ID = "session_updates"

  fun ensureChannel(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    if (manager.getNotificationChannel(CHANNEL_ID) != null) return
    val channel = NotificationChannel(
      CHANNEL_ID,
      context.getString(R.string.notifications_channel_name),
      NotificationManager.IMPORTANCE_DEFAULT,
    ).apply { description = context.getString(R.string.notifications_channel_description) }
    manager.createNotificationChannel(channel)
  }

  /** True when both the system permission (Android 13+) and the app notification switch allow posting. */
  fun canPost(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) return false
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
  }

  fun show(context: Context, alert: SessionAlert) {
    if (!canPost(context)) return
    ensureChannel(context)
    val (id, title, body) =
      when (alert) {
        is SessionAlert.SessionFinished -> Triple(
          ("finished:" + alert.sessionId).hashCode(),
          context.getString(R.string.notifications_finished_title),
          context.getString(R.string.notifications_finished_body, alert.sessionName),
        )
        is SessionAlert.ApprovalNeeded -> Triple(
          ("approval:" + alert.approvalId).hashCode(),
          context.getString(R.string.notifications_approval_title),
          alert.title,
        )
      }
    val intent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val pending = PendingIntent.getActivity(
      context,
      id,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_picode)
      .setContentTitle(title)
      .setContentText(body)
      .setContentIntent(pending)
      .setAutoCancel(true)
      .setOnlyAlertOnce(true)
      .build()
    NotificationManagerCompat.from(context).notify(id, notification)
  }
}
