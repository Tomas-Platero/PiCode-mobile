package dev.picode.mobile.net

import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/** SHA-256 of the certificate's DER encoding, lowercase hex: the format the bridge puts in the QR. */
fun certificateFingerprint(cert: X509Certificate): String =
  MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) }

/**
 * Trusts exactly one certificate: the one whose fingerprint came out of the pairing QR.
 * No CA is consulted, so a rogue certificate, even a valid one for the same host, is rejected.
 */
class PinnedTrustManager(expectedFingerprint: String) : X509TrustManager {
  private val expected = expectedFingerprint.lowercase().toByteArray(Charsets.US_ASCII)

  override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
    val leaf = chain?.firstOrNull() ?: throw CertificateException("empty certificate chain")
    val actual = certificateFingerprint(leaf).toByteArray(Charsets.US_ASCII)
    // Constant-time compare; the fingerprint is public but there is no reason to leak timing.
    if (!MessageDigest.isEqual(expected, actual)) {
      throw CertificateException("certificate does not match the pinned fingerprint")
    }
  }

  override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
    throw CertificateException("client certificates are not accepted")
  }

  override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/**
 * An HTTP client that only talks to a server presenting the pinned certificate.
 * The hostname check is skipped on purpose: the bridge's certificate is self-signed for no
 * particular name, and the pin (an exact certificate match) is the stronger guarantee.
 */
fun pinnedClient(fingerprint: String): OkHttpClient {
  val trust = PinnedTrustManager(fingerprint)
  val context = SSLContext.getInstance("TLS").apply { init(null, arrayOf(trust), SecureRandom()) }
  return OkHttpClient.Builder()
    .sslSocketFactory(context.socketFactory, trust)
    .hostnameVerifier { _, _ -> true }
    .pingInterval(20, java.util.concurrent.TimeUnit.SECONDS) // detect dead links; the bridge answers pings
    .build()
}
