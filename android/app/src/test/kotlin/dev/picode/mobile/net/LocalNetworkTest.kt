package dev.picode.mobile.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNetworkTest {
  private fun direct(host: String) = Target.Direct(host, 8787, "a".repeat(64))

  @Test
  fun onlyAndroid17AndLaterAsk() {
    for (sdk in 26..36) assertFalse("sdk $sdk", LocalNetwork.needsPermission(sdk, direct("192.168.1.20")))
    assertTrue(LocalNetwork.needsPermission(37, direct("192.168.1.20")))
    assertTrue(LocalNetwork.needsPermission(38, direct("192.168.1.20")))
  }

  @Test
  fun aTunnelNeverNeedsIt() = assertFalse(LocalNetwork.needsPermission(37, Target.Tunnel("pc.example.com")))

  @Test
  fun anAddressAtHomeNeedsItAndOneThatIsNotDoesNot() {
    val home = listOf("10.0.2.2", "172.16.0.1", "172.31.9.9", "192.168.1.20", "169.254.3.4", "100.101.102.103", "fe80::1", "[fd00::5]", "my-pc", "my-pc.local", "my-pc.lan")
    val elsewhere = listOf("127.0.0.1", "localhost", "::1", "[::1]", "8.8.8.8", "172.32.0.1", "172.15.0.1", "100.128.0.1", "2001:4860:4860::8888")
    assertEquals(home, (home + elsewhere).filter { LocalNetwork.needsPermission(37, direct(it)) })
  }
}
