package dev.picode.mobile.data

import dev.picode.mobile.net.Target
import dev.picode.mobile.protocol.PairingUri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PairedBridgeTest {
  @Test
  fun aTunnelPairingBecomesATunnelTargetWithPort443AndNoFingerprint() {
    val payload = PairingUri.parse("picode://pair?tunnel=qbfk5ro4l7zy.opentunnel.xyz&code=123456")!!
    assertEquals(443, payload.port)
    assertEquals("", payload.fingerprint)
    assertTrue(payload.tunnel)
    val bridge = PairedBridge(payload.host, payload.port, payload.fingerprint, "device", "token", payload.tunnel)
    assertEquals(Target.Tunnel("qbfk5ro4l7zy.opentunnel.xyz"), bridge.target())
  }

  @Test
  fun aDirectPairingBecomesAPinnedDirectTarget() {
    val fp = "ab".repeat(32)
    val payload = PairingUri.parse("picode://pair?host=100.64.0.7&port=8787&code=ABCDEFGHJK&fp=$fp")!!
    assertFalse(payload.tunnel)
    val bridge = PairedBridge(payload.host, payload.port, payload.fingerprint, "device", "token", payload.tunnel)
    assertEquals(Target.Direct("100.64.0.7", 8787, fp), bridge.target())
  }

  @Test
  fun theTokenNeverAppearsInToString() {
    val bridge = PairedBridge("qbfk5ro4l7zy.opentunnel.xyz", 443, "", "device", "SECRETTOKEN", tunnel = true)
    assertFalse(bridge.toString().contains("SECRETTOKEN"))
  }
}
