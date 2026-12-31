package dev.picode.mobile.launcher

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.picode.mobile.LaunchRequest
import dev.picode.mobile.MainActivity

/** "New session" in the quick settings panel. */
class NewSessionTile : TileService() {
  override fun onStartListening() {
    // It opens something rather than being on or off.
    qsTile?.apply { state = Tile.STATE_INACTIVE }?.updateTile()
  }

  override fun onClick() = unlockAndRun(::open)

  @SuppressLint("StartActivityAndCollapseDeprecated")
  private fun open() {
    val intent = Intent(this, MainActivity::class.java).setAction(LaunchRequest.ACTION_NEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startActivityAndCollapse(PendingIntent.getActivity(this, 2, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }
}
