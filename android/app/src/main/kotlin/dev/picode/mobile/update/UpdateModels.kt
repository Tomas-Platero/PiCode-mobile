package dev.picode.mobile.update

/** One file attached to a GitHub release. */
data class ReleaseAsset(
  val name: String,
  val url: String,
  val size: Long,
)

/** A release as GitHub describes it, after checking the pieces the app needs. */
data class ReleaseInfo(
  val tag: String,
  val version: String,
  val title: String,
  val body: String,
  val pageUrl: String,
  val apk: ReleaseAsset?,
  val checksum: ReleaseAsset?,
)

/** An update the phone can download and install. */
data class UpdateInfo(
  val version: String,
  val title: String,
  val notes: List<String>,
  val pageUrl: String,
  val apkName: String,
  val apkUrl: String,
  val checksumUrl: String?,
  val apkSize: Long,
)

/** Where the app is with checking, downloading and installing an update. */
data class UpdateState(
  val checking: Boolean = false,
  val available: UpdateInfo? = null,
  val downloading: Boolean = false,
  /** 0..1 while downloading, or null when the size is unknown. */
  val progress: Float? = null,
  /** The verified APK waiting in the app's cache for the system installer. */
  val readyPath: String? = null,
  /** Android needs the person to allow installs from this app before the installer can open. */
  val waitingPermission: Boolean = false,
  val lastChecked: Long? = null,
  val message: String? = null,
  /** Show the update dialog (first found at launch or started from Settings). */
  val prompt: Boolean = false,
)

/** Every error or notice the update code puts in state, so the UI can translate it (see i18n/Messages.kt). */
object UpdateMessages {
  const val CHECK_FAILED = "Couldn't check for a new version. Try again in a moment."
  const val LATEST = "You're up to date."
  const val DOWNLOAD_FAILED = "The update couldn't be downloaded. Try again in a moment."
  const val CHECKSUM_MISMATCH = "The download didn't look right, so it wasn't installed."
  const val INVALID_FILE = "The download isn't a valid PiCode Mobile update."
  const val NO_APP = "This release doesn't include an app to install."
  const val OPEN_FAILED = "The installer didn't open. Try again from Settings > About."
  const val ALLOW_INSTALLS = "Allow PiCode Mobile to install apps, then come back."
  const val OPENING_INSTALLER = "Opening the install screen…"
}
