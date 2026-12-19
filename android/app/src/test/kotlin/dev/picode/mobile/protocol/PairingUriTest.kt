package dev.picode.mobile.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PairingUriTest {
  private val fp = "ab".repeat(32)

  @Test
  fun parsesAValidUri() {
    val payload = PairingUri.parse("picode://pair?host=100.64.0.7&port=8787&code=ABCDEFGHJK&fp=$fp")
    assertEquals(PairingPayload("100.64.0.7", 8787, "ABCDEFGHJK", fp), payload)
    assertFalse(payload!!.tunnel)
  }

  @Test
  fun normalisesTheFingerprintToLowercase() {
    val payload = PairingUri.parse("picode://pair?host=h&port=1&code=c&fp=${fp.uppercase()}")
    assertEquals(fp, payload?.fingerprint)
  }

  @Test
  fun toleratesSurroundingWhitespaceFromACopyPaste() {
    assertNotNull(PairingUri.parse("  picode://pair?host=h&port=1&code=c&fp=$fp\n"))
  }

  @Test
  fun rejectsMalformedInput() {
    assertNull(PairingUri.parse("https://pair?host=h&port=1&code=c&fp=$fp"))
    assertNull(PairingUri.parse("picode://other?host=h&port=1&code=c&fp=$fp"))
    assertNull(PairingUri.parse("picode://pair?host=h&port=0&code=c&fp=$fp"))
    assertNull(PairingUri.parse("picode://pair?host=h&port=70000&code=c&fp=$fp"))
    assertNull(PairingUri.parse("picode://pair?host=h&port=1&code=c&fp=zz"))
    assertNull(PairingUri.parse("picode://pair?port=1&code=c&fp=$fp"))
    assertNull(PairingUri.parse("picode://pair?host=h&port=1&fp=$fp"))
    assertNull(PairingUri.parse("not a uri"))
    assertNull(PairingUri.parse(""))
  }

  @Test
  fun theOneTimeCodeNeverAppearsInToString() {
    val text = PairingUri.parse("picode://pair?host=h&port=1&code=SECRETCODE&fp=$fp").toString()
    assertFalse(text.contains("SECRETCODE"))
  }

  @Test
  fun parsesAnOpenTunnelUri() {
    val payload = PairingUri.parse("picode://pair?tunnel=qbfk5ro4l7zy.opentunnel.xyz&code=123456")
    assertEquals(
      PairingPayload("qbfk5ro4l7zy.opentunnel.xyz", 443, "123456", fingerprint = "", tunnel = true),
      payload,
    )
  }

  @Test
  fun aDirectUriIsNotATunnel() {
    assertFalse(PairingUri.parse("picode://pair?host=h&port=1&code=c&fp=$fp")!!.tunnel)
  }

  @Test
  fun rejectsMalformedTunnelUris() {
    assertNull(PairingUri.parse("picode://pair?tunnel=https://evil.example/x&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=h.dev/path&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=h.dev:443&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=h%2Fdev&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=-h.dev&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=h.dev-&code=c"))
    assertNull(PairingUri.parse("picode://pair?tunnel=h.dev")) // no code
    assertNull(PairingUri.parse("picode://pair?tunnel=h.dev&code=")) // blank code
  }

  @Test
  fun rejectsTheRetiredCloudflareRelayForm() {
    val room = "room-abcdefghijklmnopqrstuv"
    val key = "A".repeat(43)
    assertNull(PairingUri.parse("picode://pair?relay=h.dev&room=$room&key=$key&code=c"))
    assertNull(PairingUri.parse("picode://pair?relay=h.dev&code=c"))
  }

  @Test
  fun theTunnelCodeNeverAppearsInToString() {
    val payload = PairingUri.parse("picode://pair?tunnel=h.dev&code=SECRETCODE")
    assertFalse(payload.toString().contains("SECRETCODE"))
  }
}
