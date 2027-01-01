package dev.picode.mobile

import dev.picode.mobile.share.sharedFrom
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
  private val vm: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    // Dark until the app applies the theme chosen in Settings.
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
    // Rebuilt or reopened from the recent apps: the intent is the old one and was already followed.
    if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) follow(intent)
    setContent { App(vm) }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    follow(intent)
  }

  private fun follow(intent: Intent) {
    sharedFrom(intent, this)?.let { (text, uris) -> vm.receiveShared(text, uris) }
    LaunchRequest.of(intent.action, intent.getStringExtra(LaunchRequest.EXTRA_SESSION), intent.getStringExtra(LaunchRequest.EXTRA_STORED))?.let(vm::launch)
  }

  override fun onStart() {
    super.onStart()
    vm.setForeground(true)
  }

  override fun onStop() {
    super.onStop()
    vm.setForeground(false)
  }
}
