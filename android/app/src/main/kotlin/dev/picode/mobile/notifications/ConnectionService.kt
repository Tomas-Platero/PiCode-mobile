package dev.picode.mobile.notifications

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Keeps the process, and with it the connection to the PC, while a session works and the app is out of
 * sight. It does nothing by itself: the view model starts it when there is something to wait for and
 * stops it when there is not.
 */
class ConnectionService : Service() {
  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val count = intent?.getIntExtra(EXTRA_COUNT, 1) ?: 1
    val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
    try {
      ServiceCompat.startForeground(this, NOTIFICATION_ID, SystemNotifications.working(this, count), type)
    } catch (_: IllegalStateException) {
      stopSelf() // Android no longer lets this app start from the background
    }
    return START_NOT_STICKY
  }

  /** Swiped away: the person closed the app, and the connection goes with it. */
  override fun onTaskRemoved(rootIntent: Intent?) = stopSelf()

  companion object {
    private const val NOTIFICATION_ID = 1
    private const val EXTRA_COUNT = "count"

    /** False when Android refuses, which it may do once the app has been out of sight for a while. */
    fun start(context: Context, count: Int): Boolean = try {
      ContextCompat.startForegroundService(context, Intent(context, ConnectionService::class.java).putExtra(EXTRA_COUNT, count))
      true
    } catch (_: IllegalStateException) {
      false
    }

    @SuppressLint("MissingPermission") // canPost has just checked it
    fun update(context: Context, count: Int) {
      if (SystemNotifications.canPost(context)) {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, SystemNotifications.working(context, count))
      }
    }

    fun stop(context: Context) {
      context.stopService(Intent(context, ConnectionService::class.java))
    }
  }
}
