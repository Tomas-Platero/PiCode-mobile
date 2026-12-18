package dev.picode.mobile.net

import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Two unrelated self-signed EC certificates (test fixtures, no private keys kept). */
class PinnedTlsTest {
  private fun cert(name: String): X509Certificate =
    javaClass.getResourceAsStream("/pin-cert-$name.pem")!!.use {
      CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
    }

  @Test
  fun fingerprintIsLowercaseSha256Hex() {
    val fp = certificateFingerprint(cert("a"))
    assertEquals(64, fp.length)
    assertTrue(fp.all { it in '0'..'9' || it in 'a'..'f' })
    assertTrue(fp != certificateFingerprint(cert("b")))
  }

  @Test
  fun acceptsExactlyThePinnedCertificate() {
    val a = cert("a")
    PinnedTrustManager(certificateFingerprint(a)).checkServerTrusted(arrayOf(a), "ECDHE_ECDSA")
    // Upper-case pins (e.g. pasted by hand) still match.
    PinnedTrustManager(certificateFingerprint(a).uppercase()).checkServerTrusted(arrayOf(a), "ECDHE_ECDSA")
  }

  @Test
  fun rejectsAnyOtherCertificate() {
    val pinnedToA = PinnedTrustManager(certificateFingerprint(cert("a")))
    try {
      pinnedToA.checkServerTrusted(arrayOf(cert("b")), "ECDHE_ECDSA")
      fail("a different certificate must be rejected")
    } catch (_: CertificateException) {}
  }

  @Test
  fun rejectsAnEmptyChainAndAnyClientCertificate() {
    val trust = PinnedTrustManager(certificateFingerprint(cert("a")))
    try { trust.checkServerTrusted(emptyArray(), "x"); fail() } catch (_: CertificateException) {}
    try { trust.checkClientTrusted(arrayOf(cert("a")), "x"); fail() } catch (_: CertificateException) {}
    assertEquals(0, trust.acceptedIssuers.size)
  }
}
