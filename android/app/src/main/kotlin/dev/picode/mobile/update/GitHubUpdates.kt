package dev.picode.mobile.update

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** Where new builds of PiCode Mobile are published. */
object GitHubReleases {
  const val LATEST_API = "https://api.github.com/repos/Tomas-Platero/PiCode-mobile/releases/latest"
  const val RELEASES_PAGE = "https://github.com/Tomas-Platero/PiCode-mobile/releases/latest"
  const val USER_AGENT = "PiCode-Mobile"
}

private val versionPattern = Regex("""^\d+(\.\d+)*$""")
private val checksumLine = Regex("""^([0-9a-fA-F]{64})(?:\s+[*]?(.+))?$""")

/** `v1.0.1` or `1.0.1` as plain version text; null when it is not a dotted number. */
fun versionOfTag(tag: String): String? {
  val clean = tag.trim().removePrefix("v").removePrefix("V")
  return clean.takeIf { versionPattern.matches(it) }
}

/** The numeric parts of a version, or null when it is not a dotted number. */
fun versionParts(version: String): List<Int>? {
  val clean = version.trim().removePrefix("v").removePrefix("V")
  if (!versionPattern.matches(clean)) return null
  return clean.split('.').map { it.toIntOrNull() ?: return null }
}

/** Compares two dotted versions number by number; missing parts count as zero. */
fun compareVersions(a: String, b: String): Int {
  val left = versionParts(a) ?: return 0
  val right = versionParts(b) ?: return 0
  val length = maxOf(left.size, right.size)
  for (index in 0 until length) {
    val diff = left.getOrElse(index) { 0 } - right.getOrElse(index) { 0 }
    if (diff != 0) return if (diff > 0) 1 else -1
  }
  return 0
}

/** True when [latest] is a real newer version than [current]. */
fun isNewerVersion(current: String, latest: String): Boolean =
  versionParts(current) != null && versionParts(latest) != null && compareVersions(latest, current) > 0

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull

private fun parseAsset(element: JsonObject?): ReleaseAsset? {
  if (element == null) return null
  val name = element.string("name")?.takeIf { it.isNotBlank() } ?: return null
  val url = element.string("browser_download_url")?.takeIf { it.isNotBlank() } ?: return null
  val size = (element["size"] as? JsonPrimitive)?.longOrNull ?: 0L
  return ReleaseAsset(name, url, size)
}

/** Reads the GitHub "latest release" answer without trusting its shape. */
fun parseLatestRelease(jsonText: String): ReleaseInfo? {
  val root = runCatching { Json.parseToJsonElement(jsonText) as? JsonObject }.getOrNull() ?: return null
  val tag = root.string("tag_name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
  val version = versionOfTag(tag) ?: return null
  val assets = (root["assets"] as? JsonArray)
    ?.mapNotNull { parseAsset(it as? JsonObject) }
    .orEmpty()
  val apk = assets.firstOrNull { it.name.startsWith("PiCode-Mobile-", ignoreCase = true) && it.name.endsWith(".apk", ignoreCase = true) }
    ?: assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
  val checksum = apk?.let { file ->
    assets.firstOrNull { it.name == "${file.name}.sha256" }
      ?: assets.firstOrNull { it.name.endsWith(".apk.sha256", ignoreCase = true) }
  }
  return ReleaseInfo(
    tag = tag,
    version = version,
    title = root.string("name")?.takeIf { it.isNotBlank() } ?: "PiCode Mobile $tag",
    body = root.string("body").orEmpty(),
    pageUrl = root.string("html_url")?.takeIf { it.isNotBlank() } ?: GitHubReleases.RELEASES_PAGE,
    apk = apk,
    checksum = checksum,
  )
}

/** A SHA-256 checksum file as printed by `sha256sum`, or null when it is not one for [assetName]. */
fun parseChecksum(text: String, assetName: String? = null): String? {
  for (raw in text.lines()) {
    val match = checksumLine.matchEntire(raw.trim()) ?: continue
    val listed = match.groupValues[2].trim().takeIf { it.isNotEmpty() }
    if (listed != null && assetName != null && listed != assetName) continue
    return match.groupValues[1].lowercase(Locale.ROOT)
  }
  return null
}

/** Turns a release body into short readable lines for the update dialog. */
fun releaseNoteLines(body: String): List<String> {
  return body.lines()
    .map { raw ->
      raw.trim()
        .replace(Regex("""^#+\s*"""), "")
        .replace(Regex("""^[-*]\s+"""), "")
        .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
        .replace("**", "")
        .replace("`", "")
        .trim()
    }
    .filter { it.isNotEmpty() }
    .distinct()
}

fun updateInfoOf(release: ReleaseInfo): UpdateInfo? {
  val apk = release.apk ?: return null
  return UpdateInfo(
    version = release.version,
    title = release.title,
    notes = releaseNoteLines(release.body).take(12),
    pageUrl = release.pageUrl,
    apkName = apk.name,
    apkUrl = apk.url,
    checksumUrl = release.checksum?.url,
    apkSize = apk.size,
  )
}

/** Talks to GitHub and downloads the APK. Blocking call: run it off the main thread. */
class UpdateRepository(
  private val client: OkHttpClient,
  private val apiUrl: String = GitHubReleases.LATEST_API,
  private val userAgent: String = GitHubReleases.USER_AGENT,
) {
  fun latestRelease(): ReleaseInfo {
    val request = Request.Builder()
      .url(apiUrl)
      .header("User-Agent", userAgent)
      .header("Accept", "application/vnd.github+json")
      .header("X-GitHub-Api-Version", "2022-11-28")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
      val text = response.body.string()
      return parseLatestRelease(text) ?: throw IOException("GitHub sent a release the app cannot read")
    }
  }

  fun downloadText(url: String): String {
    val request = Request.Builder()
      .url(url)
      .header("User-Agent", userAgent)
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
      return response.body.string()
    }
  }

  /** Downloads [url] into [destination] and returns its SHA-256 in lowercase hex. */
  fun downloadApk(url: String, destination: File, onProgress: (Float?) -> Unit = {}): String {
    val request = Request.Builder()
      .url(url)
      .header("User-Agent", userAgent)
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("GitHub answered ${response.code}")
      val total = response.body.contentLength().takeIf { it > 0 }
      val digest = MessageDigest.getInstance("SHA-256")
      destination.parentFile?.mkdirs()
      var readTotal = 0L
      var lastPercent = -1
      response.body.byteStream().use { input ->
        FileOutputStream(destination).use { output ->
          val buffer = ByteArray(64 * 1024)
          while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            output.write(buffer, 0, read)
            digest.update(buffer, 0, read)
            readTotal += read
            val fraction = total?.let { (readTotal.toDouble() / it.toDouble()).toFloat().coerceIn(0f, 1f) }
            val percent = fraction?.let { (it * 100).toInt() } ?: -1
            if (percent != lastPercent) {
              lastPercent = percent
              onProgress(fraction)
            }
          }
        }
      }
      return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }
  }

  companion object {
    fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(30, TimeUnit.SECONDS)
      .build()
  }
}
