package dev.picode.mobile.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.picode.mobile.net.LocalNetwork

/**
 * Shows the system's question when [ask] turns on. After a final "no" Android answers without showing it;
 * [onAnswered] is told so, and says whether the app's page in the phone's settings should open instead.
 */
@Composable
fun LocalNetworkRequest(ask: Boolean, onAnswered: (unseen: Boolean) -> Boolean) {
  val activity = LocalActivity.current ?: return
  // Survives turning the phone: the question is still on screen and its answer arrives here.
  var asking by rememberSaveable { mutableStateOf(false) }
  var deniedOnce by rememberSaveable { mutableStateOf(false) }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
    asking = false
    val unseen = !granted && !deniedOnce && !activity.shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION)
    if (onAnswered(unseen)) activity.openAppSettings()
  }
  LaunchedEffect(ask) {
    if (ask && !asking) {
      asking = true
      deniedOnce = activity.shouldShowRequestPermissionRationale(LocalNetwork.PERMISSION)
      launcher.launch(LocalNetwork.PERMISSION)
    }
  }
}

private fun Activity.openAppSettings() {
  runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))) }
}
