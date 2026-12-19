package dev.picode.mobile.protocol

import dev.picode.mobile.net.RelayCrypto
import java.net.URI
import java.net.URLDecoder

/**
 * Where a relay connection goes: the room on the relay (named in the QR as `room`) and the end-to-end key
 * (`key`, 43 base64url characters) the relay never sees. The relay host is the payload's [PairingPayload.host].
 */
data class RelayRoute(val room: String, val key: String) {
  override fun toString() = "RelayRoute(room=$room, key=<redacted>)"
}

/**
 * What the bridge's pairing QR carries: `picode://pair?host=&port=&code=&fp=` for the local network, or
 * `picode://pair?relay=&room=&key=&code=` through the relay (docs/RELAY-E2E.md).
 * The direct form connects over WSS to [host]:[port] and trusts ONLY a certificate whose SHA-256
 * fingerprint equals [fingerprint]; the relay form connects to the relay host on 443 ([relay] is set,
 * [fingerprint] empty) and encrypts every frame end to end. Either way it then pairs with [code].
 */
data class PairingPayload(
  val host: String,
  val port: Int,
  val code: String,
  /** SHA-256 certificate fingerprint, lowercase hex, no separators. */
  val fingerprint: String,
  val relay: RelayRoute? = null,
) {
  // The one-time code is a credential: keep it out of logs.
  override fun toString() = "PairingPayload(host=$host, port=$port, code=<redacted>, fingerprint=$fingerprint, relay=$relay)"
}

object PairingUri {
  private val FINGERPRINT = Regex("^[0-9a-f]{64}$")
  private val RELAY_HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$")
  private val ROOM = Regex("^[A-Za-z0-9_-]{22,64}$")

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

    if (params["relay"] != null) return parseRelay(params)

    val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
    val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
    val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
    val fingerprint = params["fp"]?.lowercase()?.takeIf { FINGERPRINT.matches(it) } ?: return null
    return PairingPayload(host, port, code, fingerprint)
  }

  private fun parseRelay(params: Map<String, String>): PairingPayload? {
    val host = params["relay"]?.takeIf { RELAY_HOST.matches(it) } ?: return null
    val room = params["room"]?.takeIf { ROOM.matches(it) } ?: return null
    val key = params["key"]?.takeIf { RelayCrypto.decodeKey(it) != null } ?: return null
    val code = params["code"]?.takeIf { it.isNotBlank() } ?: return null
    return PairingPayload(host, 443, code, fingerprint = "", relay = RelayRoute(room, key))
  }
}
