package dev.picode.mobile.notifications

import android.app.Notification
import dev.picode.mobile.LaunchRequest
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
  const val CONNECTION_CHANNEL_ID = "connection"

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

  private fun finishedId(sessionId: String) = ("finished:$sessionId").hashCode()

  private fun approvalId(sessionId: String?) = ("approval:$sessionId").hashCode()

  private fun openIntent(context: Context, sessionId: String?) =
    Intent(context, MainActivity::class.java).setAction(LaunchRequest.ACTION_OPEN).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      if (sessionId != null) putExtra(LaunchRequest.EXTRA_SESSION, sessionId)
    }

  /** The person is looking at the chat, or its question was answered: what was announced is old news. */
  fun clear(context: Context, sessionId: String, onlyQuestion: Boolean = false) {
    val manager = NotificationManagerCompat.from(context)
    manager.cancel(approvalId(sessionId))
    if (!onlyQuestion) manager.cancel(finishedId(sessionId))
  }

  /** The quiet notification Android asks for while the app keeps the connection open in the background. */
  fun working(context: Context, count: Int): Notification {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (manager != null && manager.getNotificationChannel(CONNECTION_CHANNEL_ID) == null) {
      manager.createNotificationChannel(
        NotificationChannel(
          CONNECTION_CHANNEL_ID,
          context.getString(R.string.notifications_connection_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply { description = context.getString(R.string.notifications_connection_description) },
      )
    }
    return NotificationCompat.Builder(context, CONNECTION_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_picode)
      .setContentTitle(context.getString(R.string.notifications_working_title))
      .setContentText(context.getString(R.string.notifications_working_body, count))
      .setContentIntent(PendingIntent.getActivity(context, 0, openIntent(context, null), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
      .setOngoing(true)
      .setSilent(true)
      .build()
  }

  fun show(context: Context, alert: SessionAlert) {
    if (!canPost(context)) return
    ensureChannel(context)
    val session = when (alert) {
      is SessionAlert.SessionFinished -> alert.sessionId
      is SessionAlert.ApprovalNeeded -> alert.sessionId
    }
    val (id, title, body) =
      when (alert) {
        is SessionAlert.SessionFinished -> Triple(
          finishedId(alert.sessionId),
          context.getString(R.string.notifications_finished_title),
          context.getString(R.string.notifications_finished_body, alert.sessionName),
        )
        is SessionAlert.ApprovalNeeded -> Triple(
          approvalId(alert.sessionId),
          context.getString(R.string.notifications_approval_title),
          alert.title,
        )
      }
    val pending = PendingIntent.getActivity(
      context,
      id,
      openIntent(context, session),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_picode)
      .setContentTitle(title)
      .setContentText(body)
      .setSubText((alert as? SessionAlert.ApprovalNeeded)?.sessionName?.takeIf { it.isNotEmpty() })
      .setContentIntent(pending)
      .setAutoCancel(true)
      .build()
    NotificationManagerCompat.from(context).notify(id, notification)
  }
}
