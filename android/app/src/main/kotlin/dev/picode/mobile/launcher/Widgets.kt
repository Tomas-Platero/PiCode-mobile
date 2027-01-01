package dev.picode.mobile.launcher

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.AtomicFile
import dev.picode.mobile.UiState
import java.io.File
import java.io.IOException
import java.util.Calendar

/**
 * What the widgets show and when they are redrawn. The app leaves here the last thing the PC said; a
 * widget only draws it, because it can be looked at long after the app is gone.
 */
object Widgets {
  enum class Phase { Updating, Failed }

  private var cached: WidgetSnapshot? = null

  /** True while the app hears from the PC, which then vouches for what is shown. Lost with the process, on purpose. */
  var live = false
    private set

  /** How the last tap on "refresh" is going. */
  var phase: Phase? = null
    private set

  /** Outside the phone's backup: it holds the names of chats. */
  private fun file(context: Context) = AtomicFile(File(context.noBackupFilesDir, "widgets.json"))

  fun snapshot(context: Context): WidgetSnapshot = cached ?: try {
    readSnapshot(file(context).readFully().decodeToString())
  } catch (_: IOException) {
    WidgetSnapshot()
  }.also { cached = it }

  fun follow(context: Context, state: UiState, lastSession: String?, live: Boolean) {
    val old = snapshot(context)
    val now = System.currentTimeMillis()
    val next = when {
      state.bridge == null -> WidgetSnapshot()
      state.appLock || (state.authed && state.lastSyncAt != null) -> state.widgetSnapshot(lastSession, old, now)
      // Not connected yet: keep what the PC said last time.
      else -> old.copy(paired = true, locked = false)
    }
    val turned = live != this.live
    this.live = live
    if (!turned && next.copy(updatedAt = old.updatedAt) == old) return
    save(context, if (turned) next.copy(updatedAt = now) else next)
  }

  /** The phone is no longer paired. */
  fun forget(context: Context) {
    live = false
    save(context, WidgetSnapshot())
  }

  fun updating(context: Context) {
    phase = Phase.Updating
    redraw(context)
  }

  /** [snapshot] is null when the PC could not be reached. */
  fun updated(context: Context, snapshot: WidgetSnapshot?) {
    if (snapshot != null) return save(context, snapshot)
    phase = Phase.Failed
    redraw(context)
  }

  /** The alarm rang: the PC is still there and confirms it, or what was shown stops counting as current. */
  fun tick(context: Context) {
    val now = snapshot(context)
    if (live) save(context, now.copy(updatedAt = System.currentTimeMillis())) else {
      phase = null
      redraw(context)
    }
  }

  private fun save(context: Context, snapshot: WidgetSnapshot) {
    phase = null
    cached = snapshot
    val target = file(context)
    try {
      val out = target.startWrite()
      try {
        out.write(snapshot.toJson().encodeToByteArray())
        target.finishWrite(out)
      } catch (e: IOException) {
        target.failWrite(out)
        throw e
      }
    } catch (_: IOException) {
      // The widgets still show it until the process ends.
    }
    redraw(context)
  }

  fun redraw(context: Context) {
    val manager = AppWidgetManager.getInstance(context) ?: return // phones without widgets
    var any = false
    for (provider in listOf(SessionWidget(), SessionsWidget(), StatusWidget(), ShortcutsWidget())) {
      val ids = manager.getAppWidgetIds(ComponentName(context, provider.javaClass))
      if (ids.isEmpty()) continue
      any = true
      provider.draw(context, manager, ids)
    }
    if (any) scheduleTick(context)
  }

  /** Does not wake the phone: nobody reads a widget while it sleeps. */
  fun scheduleTick(context: Context) {
    val now = System.currentTimeMillis()
    val seen = snapshot(context)
    val next = when {
      live -> now + FRESH_MS / 2
      seen.isFresh(now) -> seen.updatedAt.coerceAtMost(now) + FRESH_MS
      else -> tomorrow() // "14:05" must not be read as today's
    }
    context.getSystemService(AlarmManager::class.java)?.set(AlarmManager.RTC, next, receiver(context, WidgetReceiver.ACTION_TICK))
  }

  fun receiver(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
    context,
    0,
    Intent(context, WidgetReceiver::class.java).setAction(action),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
  )

  private fun tomorrow(): Long = Calendar.getInstance().apply {
    add(Calendar.DAY_OF_YEAR, 1)
    set(Calendar.HOUR_OF_DAY, 0)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 1)
  }.timeInMillis
}
