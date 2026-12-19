package dev.picode.mobile.protocol

import java.net.URI
import java.net.URLDecoder

/**
 * What the bridge's pairing QR carries:
 * - `picode://pair?host=&port=&code=&fp=` for the local network: WSS to [host]:[port], trusting ONLY a
 *   certificate whose SHA-256 fingerprint equals [fingerprint].
 * - `picode://pair?tunnel=&code=` for away from home through an OpenTunnel public hostname: WSS to
 *   [host]:443 with normal system TLS (no pinned fingerprint). Both then pair with [code].
 */
data class PairingPayload(
  val host: String,
  val port: Int,
  val code: String,
  /** SHA-256 certificate fingerprint, lowercase hex, no separators; empty for a tunnel. */
  val fingerprint: String,
  /** True for an OpenTunnel hostname: connect on 443 with system TLS, no pinning. */
  val tunnel: Boolean = false,
) {
  // The one-time code is a credential: keep it out of logs.
  override fun toString() = "PairingPayload(host=$host, port=$port, code=<redacted>, fingerprint=$fingerprint, tunnel=$tunnel)"
}

object PairingUri {
  private val FINGERPRINT = Regex("^[0-9a-f]{64}$")
  private val TUNNEL_HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$")

  /** Returns null for anything that is not a well-formed pairing URI. */
  fun parse(raw: String): PairingPayload? {
    val uri = try { URI(raw.trim()) } catch (_: Exception) { return null }
    if (uri.scheme != "picode" || uri.host != "pair") return null
    val query = uri.rawQuery ?: return null
    val params =
      query.split('&').mapNotNull { pair ->
        val index = pair.indexOf('=')
        if (index <= 0) null else pair.substring(0, index) to URLDecoder.decode(pair.substring(index + 1), "UTF-8")
      }.toMap()

    if (params["tunnel"] != null) return parseTunnel(params)

    val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
    val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
    val fingerprint = params["fp"]?.lowercase()?.takeIf { FINGERPRINT.matches(it) } ?: return null
    return PairingPayload(host, port, code, fingerprint)
  }

  private fun parseTunnel(params: Map<String, String>): PairingPayload? {
    val host = params["tunnel"]?.takeIf { TUNNEL_HOST.matches(it) } ?: return null
    val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
    return PairingPayload(host, 443, code, fingerprint = "", tunnel = true)
  }
}
