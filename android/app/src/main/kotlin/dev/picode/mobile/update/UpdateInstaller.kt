package dev.picode.mobile.update

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/** Where downloaded update files live and how the system installer is opened for them. */
object UpdateInstaller {
  private const val MIME_APK = "application/vnd.android.package-archive"

  fun updatesDir(context: Context): File = File(context.cacheDir, "updates").apply { mkdirs() }

  /** True when Android lets this app ask the system to install an APK. */
  fun canInstall(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

  /** Opens the system switch that allows installs from PiCode Mobile. */
  fun requestInstallPermission(context: Context): Boolean {
    val packageUri = Uri.parse("package:${context.packageName}")
    val direct = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return runCatching {
      context.startActivity(direct)
      true
    }.getOrElse {
      runCatching {
        context.startActivity(fallback)
        true
      }.getOrDefault(false)
    }
  }

  /** Hands a verified APK to Android's package installer; the installer still asks the person to update. */
  fun install(context: Context, apk: File): Boolean {
    if (!apk.isFile || !canInstall(context)) return false
    return runCatching {
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
      val intent = Intent(Intent.ACTION_VIEW)
      intent.setDataAndType(uri, MIME_APK)
      intent.clipData = ClipData.newRawUri("update", uri)
      intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      context.startActivity(intent)
      true
    }.getOrDefault(false)
  }

  /** The downloaded file must really be PiCode Mobile at the release's version before the installer opens. */
  fun isValidArchive(context: Context, apk: File, expectedVersion: String): Boolean {
    if (!apk.isFile) return false
    @Suppress("DEPRECATION")
    val archive = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
    val version = archive.versionName ?: return false
    return archive.packageName == context.packageName && compareVersions(version, expectedVersion) == 0
  }

  /** Keeps only the update being installed in the cache folder. */
  fun prune(context: Context, keepName: String) {
    val dir = updatesDir(context)
    dir.listFiles()?.forEach { file ->
      if (file.name != keepName && file.name != "$keepName.part") file.delete()
    }
  }
}

/** Version name of the app currently installed, as Android reports it. */
fun installedVersionName(context: Context): String {
  return runCatching {
    context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_META_DATA).versionName
  }.getOrNull()?.takeIf { it.isNotBlank() } ?: "1.0.0"
}
