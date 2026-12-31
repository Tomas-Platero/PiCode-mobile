package dev.picode.mobile.lock

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import dev.picode.mobile.R

/** Out of sight for less than this, the app stays open: enough to copy a code or take a photo. */
const val LOCK_AFTER_MS = 60_000L

/** [hiddenAt] is when the app left the screen, or null if it has not been unlocked since it started. */
fun shouldLock(enabled: Boolean, hiddenAt: Long?, now: Long): Boolean =
  enabled && (hiddenAt == null || now - hiddenAt >= LOCK_AFTER_MS)

/** Without a screen lock on the phone there is nothing to ask for. */
fun canLock(context: Context): Boolean =
  context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

/** Asks for the fingerprint, the face or the phone's own PIN, and calls [onUnlocked] only when Android accepts it. */
@Composable
fun rememberUnlock(onUnlocked: () -> Unit): () -> Unit {
  val context = LocalContext.current
  val done by rememberUpdatedState(onUnlocked)
  val title = stringResource(R.string.app_name)
  val confirm = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
    if (result.resultCode == Activity.RESULT_OK) done()
  }
  return {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      BiometricPrompt.Builder(context)
        .setTitle(title)
        .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        .build()
        .authenticate(
          CancellationSignal(),
          context.mainExecutor,
          object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = done()
          },
        )
    } else {
      @Suppress("DEPRECATION")
      context.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)?.let(confirm::launch)
    }
  }
}
