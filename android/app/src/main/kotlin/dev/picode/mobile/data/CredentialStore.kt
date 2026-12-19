package dev.picode.mobile.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dev.picode.mobile.net.Target
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Everything needed to reconnect to a paired bridge without scanning again. */
data class PairedBridge(
  val host: String,
  val port: Int,
  /** Empty when [tunnel] is true; direct connections pin this SHA-256 certificate fingerprint. */
  val fingerprint: String,
  val deviceId: String,
  val token: String,
  /** True when [host] is an OpenTunnel public hostname (WSS on 443, system TLS, no pinning). */
  val tunnel: Boolean = false,
) {
  override fun toString() = "PairedBridge(host=$host, port=$port, deviceId=$deviceId, token=<redacted>, tunnel=$tunnel)"

  /** Where to connect to reach this PC again. */
  fun target(): Target? =
    if (tunnel) Target.Tunnel(host)
    else Target.Direct(host, port, fingerprint)
}

/**
 * The device token is a bearer credential. It is encrypted with an AES-GCM key that lives in
 * the Android Keystore (never exportable), so the preferences file alone is useless.
 */
class CredentialStore(context: Context) {
  private val prefs = context.getSharedPreferences("picode_bridge", Context.MODE_PRIVATE)

  fun load(): PairedBridge? {
    val encrypted = prefs.getString("token", null) ?: return null
    val token = try { decrypt(encrypted) } catch (_: Exception) { clear(); return null } // key lost (e.g. restore on a new phone)
    val tunnel = prefs.getBoolean("tunnel", false)
    val host = prefs.getString("host", null) ?: return null
    val port = prefs.getInt("port", 0).takeIf { it > 0 } ?: (if (tunnel) 443 else return null)
    val fingerprint = prefs.getString("fp", null) ?: ""
    // A direct link always pins a certificate; a stale pairing with neither the tunnel flag nor a fingerprint is dropped.
    if (!tunnel && fingerprint.isEmpty()) {
      clear()
      return null
    }
    val deviceId = prefs.getString("deviceId", null) ?: return null
    return PairedBridge(host, port, fingerprint, deviceId, token, tunnel)
  }

  fun save(bridge: PairedBridge) {
    prefs.edit().clear()
      .putString("host", bridge.host).putInt("port", bridge.port).putString("fp", bridge.fingerprint)
      .putString("deviceId", bridge.deviceId).putString("token", encrypt(bridge.token))
      .putBoolean("tunnel", bridge.tunnel)
      .apply()
  }

  fun clear() = prefs.edit().clear().apply()

  // ---- Keystore AES-GCM ----

  private fun key(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
    generator.init(
      KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build(),
    )
    return generator.generateKey()
  }

  private fun encrypt(plain: String): String {
    val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
    val sealed = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(cipher.iv + sealed, Base64.NO_WRAP)
  }

  private fun decrypt(encoded: String): String {
    val bytes = Base64.decode(encoded, Base64.NO_WRAP)
    val cipher = Cipher.getInstance(TRANSFORMATION).apply {
      init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
    }
    return String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES), Charsets.UTF_8)
  }

  private companion object {
    const val ALIAS = "picode_device_token"
    const val TRANSFORMATION = "AES/GCM/NoPadding"
    const val IV_BYTES = 12
  }
}
