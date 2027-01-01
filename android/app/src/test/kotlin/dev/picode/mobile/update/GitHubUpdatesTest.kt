package dev.picode.mobile.update

import java.io.File
import java.net.ServerSocket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubUpdatesTest {
  private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private fun serve(server: ServerSocket, routes: Map<String, ByteArray>): Thread {
    return thread(isDaemon = true) {
      while (!server.isClosed) {
        try {
          val socket = server.accept()
          socket.use { connection ->
            val reader = connection.getInputStream().bufferedReader()
            val requestLine = reader.readLine().orEmpty()
            val path = requestLine.split(' ').getOrNull(1)?.substringBefore('?').orEmpty()
            while (true) {
              val line = reader.readLine() ?: break
              if (line.isEmpty()) break
            }
            val body = routes[path]
            val out = connection.getOutputStream()
            if (body == null) {
              out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            } else {
              out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
              out.write(body)
            }
            out.flush()
          }
        } catch (_: Throwable) {
          if (server.isClosed) break
        }
      }
    }
  }

  @Test
  fun versionTagsAndComparisonsFollowDottedNumbers() {
    assertEquals("1.2.3", versionOfTag("v1.2.3"))
    assertEquals("1.2.3", versionOfTag("1.2.3"))
    assertNull(versionOfTag("nightly"))
    assertTrue(compareVersions("1.0.10", "1.0.9") > 0)
    assertTrue(compareVersions("1.1.0", "1.1") == 0)
    assertTrue(compareVersions("1.0.0", "1.1.0") < 0)
    assertTrue(isNewerVersion("1.0.0", "1.1.0"))
    assertFalse(isNewerVersion("1.1.0", "1.1.0"))
    assertFalse(isNewerVersion("1.2.0", "1.1.9"))
    assertFalse(isNewerVersion("1.1.0", "latest"))
  }

  @Test
  fun parsesTheLatestReleaseApkAndChecksum() {
    val json = """
      {
        "tag_name": "v1.1.0",
        "name": "PiCode Mobile v1.1.0",
        "body": "## What's new\n- Faster updates\n- Better sessions",
        "html_url": "https://github.com/Tomas-Platero/PiCode-mobile/releases/tag/v1.1.0",
        "assets": [
          { "name": "PiCode-Mobile-v1.1.0.aab", "browser_download_url": "https://example.test/app.aab", "size": 99 },
          { "name": "PiCode-Mobile-v1.1.0.apk", "browser_download_url": "https://example.test/app.apk", "size": 12345 },
          { "name": "PiCode-Mobile-v1.1.0.apk.sha256", "browser_download_url": "https://example.test/app.apk.sha256", "size": 91 }
        ]
      }
    """.trimIndent()
    val release = parseLatestRelease(json)
    assertNotNull(release)
    release!!
    assertEquals("1.1.0", release.version)
    assertEquals("v1.1.0", release.tag)
    assertEquals("https://example.test/app.apk", release.apk?.url)
    assertEquals(12345L, release.apk?.size)
    assertEquals("https://example.test/app.apk.sha256", release.checksum?.url)
    val info = updateInfoOf(release)
    assertNotNull(info)
    assertEquals(listOf("What's new", "Faster updates", "Better sessions"), info!!.notes)
    assertNull(parseLatestRelease("not json"))
    assertNull(parseLatestRelease("""{"tag_name":"nope"}"""))
  }

  @Test
  fun checksumFilesAndBodiesAreValidated() {
    val hash = "a".repeat(64)
    assertEquals(hash, parseChecksum("$hash  PiCode-Mobile-v1.1.0.apk\n", "PiCode-Mobile-v1.1.0.apk"))
    assertNull(parseChecksum("$hash  other.apk\n", "PiCode-Mobile-v1.1.0.apk"))
    assertEquals(hash, parseChecksum("$hash other.apk\n"))
    assertNull(parseChecksum("not a checksum"))
    assertEquals(listOf("One", "Two", "Bold code link"), releaseNoteLines("# One\n\n* Two\n**Bold** `code` [link](https://example.test)"))
  }

  @Test
  fun releaseHighlightsMatchTheInstalledVersionLine() {
    assertNotNull(ReleaseHighlights.forVersion("1.1.0"))
    assertNotNull(ReleaseHighlights.forVersion("1.1.4"))
    assertNull(ReleaseHighlights.forVersion("1.0.0"))
    assertNull(ReleaseHighlights.forVersion("2.0.0"))
  }

  @Test
  fun whatsNewOpensByItselfRightAfterUpdating() {
    assertTrue(ReleaseHighlights.shouldOpenOnLaunch("1.1.0", null, onboardingDone = true))
    assertTrue(ReleaseHighlights.shouldOpenOnLaunch("1.1.0", "1.0.0", onboardingDone = true))
    assertTrue(ReleaseHighlights.shouldOpenOnLaunch("1.1.2", "1.1.0", onboardingDone = true))
    assertFalse(ReleaseHighlights.shouldOpenOnLaunch("1.1.0", "1.1.0", onboardingDone = true))
    assertFalse(ReleaseHighlights.shouldOpenOnLaunch("1.1.0", null, onboardingDone = false))
    assertTrue(ReleaseHighlights.shouldOpenOnLaunch("1.2.0", "1.1.3", onboardingDone = true))
    assertTrue(ReleaseHighlights.shouldOpenOnLaunch("1.3.0", "1.2.0", onboardingDone = true))
    assertFalse(ReleaseHighlights.shouldOpenOnLaunch("9.9.0", "1.1.0", onboardingDone = true))
  }

  @Test
  fun downloadsTheReleaseAndChecksItsSha256() {
    val apkBytes = ByteArray(150_000) { index -> (index % 251).toByte() }
    val checksum = sha256(apkBytes)
    val server = ServerSocket(0)
    val port = server.localPort
    val json = """
      {
        "tag_name": "v1.1.0",
        "body": "A new version",
        "assets": [
          { "name": "PiCode-Mobile-v1.1.0.apk", "browser_download_url": "http://127.0.0.1:$port/app.apk", "size": ${apkBytes.size} },
          { "name": "PiCode-Mobile-v1.1.0.apk.sha256", "browser_download_url": "http://127.0.0.1:$port/app.apk.sha256", "size": 90 }
        ]
      }
    """.trimIndent()
    serve(
      server,
      mapOf(
        "/latest" to json.toByteArray(),
        "/app.apk" to apkBytes,
        "/app.apk.sha256" to "$checksum  PiCode-Mobile-v1.1.0.apk\n".toByteArray(),
      ),
    )
    val tempDir = File(System.getProperty("java.io.tmpdir"), "picode-update-test-${System.nanoTime()}").apply { mkdirs() }
    try {
      val repository = UpdateRepository(OkHttpClient(), apiUrl = "http://127.0.0.1:$port/latest", userAgent = "test")
      val release = repository.latestRelease()
      val info = updateInfoOf(release)!!
      assertEquals("1.1.0", info.version)
      val expected = parseChecksum(repository.downloadText(info.checksumUrl!!), info.apkName)
      assertEquals(checksum, expected)
      val destination = File(tempDir, info.apkName)
      val progress = CopyOnWriteArrayList<Float?>()
      val actual = repository.downloadApk(info.apkUrl, destination) { progress.add(it) }
      assertEquals(checksum, actual)
      assertTrue(destination.readBytes().contentEquals(apkBytes))
      assertTrue(progress.isNotEmpty())
      assertEquals(1f, progress.last())
    } finally {
      server.close()
      tempDir.deleteRecursively()
    }
  }
}
