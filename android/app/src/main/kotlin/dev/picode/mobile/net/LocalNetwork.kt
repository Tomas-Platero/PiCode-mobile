package dev.picode.mobile.net

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Shown translated; see i18n/Messages. */
const val LOCAL_NETWORK_OFF = "Android is keeping PiCode Mobile off your local network. Allow \u201cNearby devices\u201d to reach your PC."

/**
 * From Android 17 an app reaches the devices of the local network only if the person allows it; without
 * that, a connection to the PC just times out. Older versions need nothing, and neither does a tunnel.
 */
object LocalNetwork {
  const val PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
  private const val FIRST_SDK = 37

  fun blocks(context: Context, target: Target): Boolean =
    needsPermission(Build.VERSION.SDK_INT, target) && !allowed(context)

  fun allowed(context: Context): Boolean =
    Build.VERSION.SDK_INT < FIRST_SDK || context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

  fun needsPermission(sdk: Int, target: Target): Boolean = sdk >= FIRST_SDK && target is Target.Direct && isLocal(target.host)

  /** A name without numbers counts as local: a direct link is made for the PC at home. */
  private fun isLocal(host: String): Boolean {
    val name = host.removeSurrounding("[", "]").lowercase()
    if (name == "localhost" || name == "::1") return false
    if (':' in name) return LOCAL_IPV6.containsMatchIn(name)
    val parts = name.split('.').map { it.toIntOrNull() ?: return true }
    if (parts.size != 4) return true
    val (a, b) = parts
    return when (a) {
      10 -> true
      172 -> b in 16..31
      192 -> b == 168
      169 -> b == 254
      100 -> b in 64..127
      else -> false
    }
  }

  /** fc00::/7 and fe80::/10. */
  private val LOCAL_IPV6 = Regex("^(f[cd]|fe[89ab])")
}
