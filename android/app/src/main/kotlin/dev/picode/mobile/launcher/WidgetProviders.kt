package dev.picode.mobile.launcher

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.picode.mobile.LaunchRequest
import dev.picode.mobile.MainActivity
import dev.picode.mobile.R
import dev.picode.mobile.data.PreferencesStore
import dev.picode.mobile.data.ThemeMode
import dev.picode.mobile.data.WidgetLook
import dev.picode.mobile.ui.theme.PiCodeDarkPalette
import dev.picode.mobile.ui.theme.PiCodeLightPalette
import java.text.DateFormat

/** What res/values/colors.xml repeats of the dark palette, for the previews in the widget picker. */
internal val WIDGET_PREVIEW_COLORS: Map<String, Int> = mapOf(
  "picode_foreground" to PiCodeDarkPalette.foreground,
  "picode_primary" to PiCodeDarkPalette.primary,
  "widget_surface" to PiCodeDarkPalette.surface,
  "widget_raised" to PiCodeDarkPalette.selection,
  "widget_muted" to PiCodeDarkPalette.muted,
  "widget_accent" to PiCodeDarkPalette.accent,
  "widget_warning" to PiCodeDarkPalette.warning,
  "widget_mark" to PiCodeDarkPalette.markBody,
  "widget_mark_light" to PiCodeLightPalette.markBody,
  "widget_mark_accent_light" to PiCodeLightPalette.markAccent,
).mapValues { it.value.toArgb() }

/** What all the widgets share: the look chosen in Settings, what is known and how it is drawn. */
abstract class PiCodeWidget : AppWidgetProvider() {
  override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
    draw(context, manager, ids)
    Widgets.scheduleTick(context)
  }

  override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
    draw(context, manager, intArrayOf(id))

  fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
    val brush = WidgetBrush(context, PreferencesStore(context).widgetLook)
    for (id in ids) {
      val options = manager.getAppWidgetOptions(id)
      fun size(width: String, height: String) = WidgetSize(options.getInt(width), options.getInt(height))
      // Upright the widget is as narrow and tall as it gets; lying down, as wide and short.
      val upright = views(brush, size(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
      val lying = views(brush, size(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT))
      manager.updateAppWidget(id, RemoteViews(lying, upright))
    }
  }

  internal abstract fun views(brush: WidgetBrush, size: WidgetSize): RemoteViews
}

/** What the launcher gives a widget, in dp; 0 while it has not said. */
internal data class WidgetSize(val width: Int, val height: Int) {
  fun narrowerThan(dp: Int) = width in 1 until dp
}

/** Back to the last chat, or a new one. */
class SessionWidget : PiCodeWidget() {
  override fun views(brush: WidgetBrush, size: WidgetSize) = brush.views(
    if (stacksLastSession(size.height)) R.layout.widget_session_tall else R.layout.widget_session,
  ) {
    if (stacksLastSession(size.height)) {
      setInt(R.id.widget_title, "setMaxLines", if (size.height >= 150) 3 else 1)
    } else {
      // The chat's name matters most: the mark gives way first, then the button.
      setViewVisibility(R.id.widget_mark, if (size.narrowerThan(190)) View.GONE else View.VISIBLE)
      setViewVisibility(R.id.widget_new, if (size.narrowerThan(160)) View.GONE else View.VISIBLE)
    }
    val chat = brush.seen.last
    setTextViewText(R.id.widget_title, chat?.title?.ifEmpty { null } ?: brush.text(R.string.app_name))
    brush.color(this, R.id.widget_title) { foreground }
    val detail = chat?.let(brush::detail).orEmpty()
    setTextViewText(R.id.widget_detail, detail)
    setViewVisibility(R.id.widget_detail, if (detail.isEmpty()) View.GONE else View.VISIBLE)
    brush.detailColor(this, chat)
    setOnClickPendingIntent(R.id.widget_open, if (chat == null) brush.open(LaunchRequest.ACTION_SESSIONS) else brush.open(chat))
    setOnClickPendingIntent(R.id.widget_new, brush.open(LaunchRequest.ACTION_NEW))
  }
}

/** The chats, those that need the person first. */
class SessionsWidget : PiCodeWidget() {
  override fun views(brush: WidgetBrush, size: WidgetSize) = brush.views(R.layout.widget_sessions) {
    brush.header(this, narrow = size.narrowerThan(230))
    // The name and the button for a new chat stay; the rest gives way.
    if (size.narrowerThan(190)) setViewVisibility(R.id.widget_refresh, View.GONE)
    setViewVisibility(R.id.widget_mark, if (size.narrowerThan(230)) View.GONE else View.VISIBLE)
    setOnClickPendingIntent(R.id.widget_new, brush.open(LaunchRequest.ACTION_NEW))
    val chats = brush.seen.chats.take(rowsFor(size.height))
    brush.message(this, R.id.widget_rows, if (chats.isEmpty()) brush.text(R.string.sessions_empty) else null)
    removeAllViews(R.id.widget_rows)
    for (chat in chats) addView(R.id.widget_rows, row(brush, chat))
  }

  private fun row(brush: WidgetBrush, chat: WidgetChat) = RemoteViews(brush.context.packageName, R.layout.widget_row).apply {
    setTextViewText(R.id.widget_title, chat.title)
    brush.color(this, R.id.widget_title) { foreground }
    setTextViewText(R.id.widget_detail, brush.detail(chat))
    brush.detailColor(this, chat)
    brush.color(this, R.id.widget_dot, WidgetBrush.FILTER) {
      when (brush.statusOf(chat)) {
        WidgetStatus.Waiting -> warning
        WidgetStatus.Working -> accent
        WidgetStatus.Idle -> idle
      }
    }
    setOnClickPendingIntent(R.id.widget_row, brush.open(chat))
  }
}

/** How many chats wait for the person and how many work. */
class StatusWidget : PiCodeWidget() {
  override fun views(brush: WidgetBrush, size: WidgetSize) = brush.views(
    if (statusInOneLine(size.height)) R.layout.widget_status_line else R.layout.widget_status,
  ) {
    brush.header(this, narrow = size.width < 230)
    if (statusInOneLine(size.height) && size.narrowerThan(190)) setViewVisibility(R.id.widget_refresh, View.GONE)
    if (!statusInOneLine(size.height)) {
      val digits = if (size.height >= 190) 40f else 26f
      setTextViewTextSize(R.id.widget_waiting_count, TypedValue.COMPLEX_UNIT_SP, digits)
      setTextViewTextSize(R.id.widget_working_count, TypedValue.COMPLEX_UNIT_SP, digits)
    }
    brush.message(this, R.id.widget_stats, null)
    val seen = brush.seen
    count(brush, R.id.widget_waiting_count, R.id.widget_waiting_label, seen.waiting) { warning }
    count(brush, R.id.widget_working_count, R.id.widget_working_label, seen.working) { accent }
    val asking = seen.chats.firstOrNull { brush.statusOf(it) == WidgetStatus.Waiting }
    setOnClickPendingIntent(R.id.widget_waiting, if (asking == null) brush.open(LaunchRequest.ACTION_SESSIONS) else brush.open(asking))
    setOnClickPendingIntent(R.id.widget_working, brush.open(LaunchRequest.ACTION_SESSIONS))
  }

  private fun RemoteViews.count(brush: WidgetBrush, number: Int, label: Int, count: Int, color: WidgetColors.() -> Color) {
    setTextViewText(number, if (brush.fresh) count.toString() else "–")
    brush.color(this, number) { if (brush.fresh && count > 0) color() else muted }
    brush.color(this, label) { muted }
  }
}

/** The places people go to most. It says nothing about any chat, so a locked app changes nothing here. */
class ShortcutsWidget : PiCodeWidget() {
  private class Shortcut(val label: Int, val icon: Int, val action: String)

  private val shortcuts = listOf(
    Shortcut(R.string.sessions_new, R.drawable.ic_plus, LaunchRequest.ACTION_NEW),
    Shortcut(R.string.nav_library, R.drawable.widget_library, LaunchRequest.ACTION_ARTIFACTS),
    Shortcut(R.string.nav_performance, R.drawable.widget_performance, LaunchRequest.ACTION_PERFORMANCE),
    Shortcut(R.string.nav_memory, R.drawable.widget_memory, LaunchRequest.ACTION_MEMORY),
  )

  override fun views(brush: WidgetBrush, size: WidgetSize) = brush.views(R.layout.widget_shortcut_grid) {
    val grid = shortcutGrid(size.width, size.height)
    removeAllViews(R.id.widget_rows)
    for (line in shortcuts.take(grid.columns * grid.rows).chunked(grid.columns)) {
      val row = RemoteViews(brush.context.packageName, R.layout.widget_shortcut_row)
      for (shortcut in line) row.addView(R.id.widget_row, button(brush, shortcut, grid.labels))
      addView(R.id.widget_rows, row)
    }
  }

  private fun button(brush: WidgetBrush, shortcut: Shortcut, label: Boolean) =
    RemoteViews(brush.context.packageName, R.layout.widget_shortcut).apply {
      val new = shortcut.action == LaunchRequest.ACTION_NEW
      setTextViewText(R.id.widget_shortcut_label, brush.text(shortcut.label))
      setViewVisibility(R.id.widget_shortcut_label, if (label) View.VISIBLE else View.GONE)
      setContentDescription(R.id.widget_shortcut, brush.text(shortcut.label))
      setImageViewResource(R.id.widget_shortcut_icon, shortcut.icon)
      brush.color(this, R.id.widget_shortcut_label) { foreground }
      if (!new) {
        brush.color(this, R.id.widget_shortcut_circle, WidgetBrush.FILTER) { raised }
        brush.color(this, R.id.widget_shortcut_icon, WidgetBrush.FILTER) { foreground }
      }
      setOnClickPendingIntent(R.id.widget_shortcut, brush.open(shortcut.action))
    }
}

/** One redraw: what is known at this moment, in the colours the person chose. */
internal class WidgetBrush(val context: Context, private val look: WidgetLook) {
  val seen = Widgets.snapshot(context)
  val fresh = seen.isFresh(System.currentTimeMillis())

  private val dark = look.mode.resolveDark(
    context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES,
  )

  private val night = widgetColors(look, dark = true)
  private val day = widgetColors(look, dark = false)

  /** The launcher switches colours by itself when the phone goes dark; older Androids wait for the next redraw. */
  private val followsPhone = look.mode == ThemeMode.System && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

  fun text(id: Int): String = context.getString(id)

  fun views(layout: Int, block: RemoteViews.() -> Unit) = RemoteViews(context.packageName, layout).apply {
    color(this, R.id.widget_surface, FILTER) { surface }
    setInt(R.id.widget_surface, "setImageAlpha", look.surfaceAlpha)
    if (layout != R.layout.widget_shortcut_grid) mark(this)
    block()
  }

  fun color(views: RemoteViews, id: Int, method: String = TEXT, pick: WidgetColors.() -> Color) {
    val night = night.pick().toArgb()
    val day = day.pick().toArgb()
    if (followsPhone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) views.setColorInt(id, method, day, night)
    else views.setInt(id, method, if (dark) night else day)
  }

  private fun mark(views: RemoteViews) {
    if (followsPhone && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      fun icon(id: Int) = Icon.createWithResource(context, id)
      views.setIcon(R.id.widget_mark, "setImageIcon", icon(R.drawable.widget_mark_light), icon(R.drawable.widget_mark))
    } else {
      views.setImageViewResource(R.id.widget_mark, if (dark) R.drawable.widget_mark else R.drawable.widget_mark_light)
    }
  }

  /** The mark, when the PC last confirmed all this, and the button to ask again. [narrow] has room for the hour alone. */
  fun header(views: RemoteViews, narrow: Boolean = false) {
    color(views, R.id.widget_heading) { foreground }
    val line = when (Widgets.phase) {
      Widgets.Phase.Updating -> text(R.string.widget_updating)
      Widgets.Phase.Failed -> text(R.string.widget_failed)
      null -> if (seen.updatedAt == 0L || seen.locked) "" else context.getString(R.string.widget_updated, time(seen.updatedAt))
    }
    val short = if (narrow && Widgets.phase == null && line.isNotEmpty()) time(seen.updatedAt) else line
    views.setViewVisibility(R.id.widget_heading, if (narrow && Widgets.phase != null) View.GONE else View.VISIBLE)
    views.setTextViewText(R.id.widget_updated, short)
    views.setContentDescription(R.id.widget_updated, line)
    views.setViewVisibility(R.id.widget_updated, if (line.isEmpty()) View.GONE else View.VISIBLE)
    color(views, R.id.widget_updated) { if (Widgets.phase == Widgets.Phase.Failed) warning else muted }
    color(views, R.id.widget_refresh, FILTER) { muted }
    views.setViewVisibility(R.id.widget_refresh, if (seen.paired && !seen.locked) View.VISIBLE else View.GONE)
    views.setOnClickPendingIntent(R.id.widget_refresh, Widgets.receiver(context, WidgetReceiver.ACTION_REFRESH))
    views.setOnClickPendingIntent(R.id.widget_open, open(LaunchRequest.ACTION_SESSIONS))
  }

  /** Instead of [content] when there is none to show: the app is locked, not paired, or [empty] says why. */
  fun message(views: RemoteViews, content: Int, empty: String?) {
    val message = when {
      seen.locked -> text(R.string.lock_title)
      !seen.paired -> text(R.string.widget_unpaired)
      else -> empty
    }
    views.setTextViewText(R.id.widget_message, message.orEmpty())
    color(views, R.id.widget_message) { muted }
    views.setViewVisibility(R.id.widget_message, if (message == null) View.GONE else View.VISIBLE)
    views.setViewVisibility(content, if (message == null) View.VISIBLE else View.GONE)
    views.setOnClickPendingIntent(R.id.widget_message, open(LaunchRequest.ACTION_SESSIONS))
  }

  /** What a chat was doing counts only while the PC confirms it. */
  fun statusOf(chat: WidgetChat): WidgetStatus = if (fresh) chat.status else WidgetStatus.Idle

  fun detail(chat: WidgetChat): String {
    val now = when (statusOf(chat)) {
      WidgetStatus.Waiting -> text(R.string.session_waiting)
      WidgetStatus.Working -> text(R.string.session_working)
      WidgetStatus.Idle -> if (chat.at > 0) time(chat.at) else ""
    }
    return listOf(chat.project.takeIf { it != chat.title }.orEmpty(), now).filter { it.isNotBlank() }.joinToString(" · ")
  }

  fun detailColor(views: RemoteViews, chat: WidgetChat?) = color(views, R.id.widget_detail) {
    when (chat?.let(::statusOf)) {
      WidgetStatus.Waiting -> warning
      WidgetStatus.Working -> accent
      else -> muted
    }
  }

  /** The hour today, the date before: "5 min ago" would be wrong a moment later. */
  private fun time(at: Long): CharSequence = DateUtils.formatSameDayTime(at, System.currentTimeMillis(), DateFormat.SHORT, DateFormat.SHORT)

  fun open(chat: WidgetChat): PendingIntent = open(LaunchRequest.ACTION_OPEN, chat)

  fun open(action: String, chat: WidgetChat? = null): PendingIntent = PendingIntent.getActivity(
    context,
    WIDGET_REQUEST,
    Intent(context, MainActivity::class.java).setAction(action).apply {
      if (chat != null) {
        // Extras do not tell two intents apart; the address does.
        data = Uri.fromParts("picode-widget", chat.id, null)
        putExtra(LaunchRequest.EXTRA_SESSION, chat.id)
        putExtra(LaunchRequest.EXTRA_STORED, chat.stored)
      }
    },
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )

  companion object {
    const val TEXT = "setTextColor"
    const val FILTER = "setColorFilter"
    private const val WIDGET_REQUEST = 3
  }
}
