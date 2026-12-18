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
}
