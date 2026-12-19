package dev.picode.mobile.data

import java.io.File

/**
 * A way to pair a debug build without a camera, for tests driven from a PC over adb:
 * `adb exec-in run-as dev.picode.mobile sh -c 'cat > files/debug-pair.txt' < link.txt`.
 * The file lives in the app's private directory, so only the app itself and `run-as` (debuggable builds
 * only) can write it: no other app on the phone can reach it, which a `picode://` intent filter could not
 * promise. The app ignores it entirely unless it is a debuggable build (see AppViewModel).
 */
object DebugPairFile {
  const val NAME = "debug-pair.txt"
  const val MAX_BYTES = 4096

  /** The link written for us, or null. The file is deleted either way, so a link is used once. */
  fun take(dir: File): String? {
    val file = File(dir, NAME)
    if (!file.isFile) return null
    return try {
      if (file.length() > MAX_BYTES) null else file.readText().trim().takeIf { it.isNotEmpty() }
    } finally {
      file.delete()
    }
  }
}
