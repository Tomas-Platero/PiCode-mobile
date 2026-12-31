package dev.picode.mobile.launcher

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.picode.mobile.LaunchRequest
import dev.picode.mobile.MainActivity
import dev.picode.mobile.R

/** Back to the last session, or a new one. It says nothing about what is running: that would be out of date. */
class SessionWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    manager.updateAppWidget(ids, views(context))
  }

  companion object {
    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    /** [name] is null when the app is locked: the home screen must not say what it hides. */
    fun remember(context: Context, sessionId: String?, name: String?) {
      val store = prefs(context)
      if (store.getString("id", null) == sessionId && store.getString("name", null) == name) return
      store.edit().putString("id", sessionId).putString("name", name).apply()
      val manager = AppWidgetManager.getInstance(context) ?: return
      val ids = manager.getAppWidgetIds(ComponentName(context, SessionWidget::class.java))
      if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context))
    }

    private fun views(context: Context): RemoteViews {
      val store = prefs(context)
      return RemoteViews(context.packageName, R.layout.widget_session).apply {
        setTextViewText(R.id.widget_title, store.getString("name", null) ?: context.getString(R.string.app_name))
        setOnClickPendingIntent(R.id.widget_open, open(context, 3, LaunchRequest.ACTION_OPEN, store.getString("id", null)))
        setOnClickPendingIntent(R.id.widget_new, open(context, 4, LaunchRequest.ACTION_NEW, null))
      }
    }

    private fun open(context: Context, code: Int, action: String, sessionId: String?) = PendingIntent.getActivity(
      context,
      code,
      Intent(context, MainActivity::class.java).setAction(action).putExtra(LaunchRequest.EXTRA_SESSION, sessionId),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
