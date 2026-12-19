package dev.picode.mobile.net

import com.google.crypto.tink.subtle.X25519 as TinkX25519
import java.security.GeneralSecurityException
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * End-to-end encryption for frames that cross the relay. The relay only forwards text and never holds
 * a key. Same scheme as `bridge/src/relay-crypto.ts`; docs/RELAY-E2E.md is the specification and
 * docs/relay-test-vectors.json is checked by both implementations.
 */
object RelayCrypto {
  const val KEY_BYTES = 32
  const val HANDSHAKE_BYTES = 16
  private const val TAG_BITS = 128
  private const val TAG_BYTES = 16
  private val INFO_V1 = "picode-relay-v1".toByteArray(Charsets.UTF_8)
  private val INFO_V2 = "picode-relay-v2".toByteArray(Charsets.UTF_8)
  private val B64_URL_TEXT = Regex("^[A-Za-z0-9_-]*$")

  /** The tags of the two handshake frames and of a sealed frame. */
  const val PHONE_HELLO = "H1."
  const val HOST_HELLO = "H2."
  const val SEALED = "E."

  class BadFrame(message: String) : Exception(message)

  class Keys(val phoneToHost: ByteArray, val hostToPhone: ByteArray)

  /** Fresh keys for one relay connection: both sides add a random half, so no frame replays across connections. */
  fun deriveKeys(key: ByteArray, phoneNonce: ByteArray, hostNonce: ByteArray): Keys {
    require(key.size == KEY_BYTES) { "relay key must be 32 bytes" }
    return hkdf(key, phoneNonce, hostNonce, INFO_V1)
  }

  /**
   * v2 adds forward secrecy: the key also depends on an X25519 secret from throwaway keys of both sides, so
   * someone who later steals the relay key still cannot open what was recorded before.
   */
  fun deriveKeysV2(key: ByteArray, phoneNonce: ByteArray, hostNonce: ByteArray, sharedSecret: ByteArray): Keys {
    require(key.size == KEY_BYTES) { "relay key must be 32 bytes" }
    require(sharedSecret.size == KEY_BYTES) { "shared secret must be 32 bytes" }
    return hkdf(key + sharedSecret, phoneNonce, hostNonce, INFO_V2)
  }

  private fun hkdf(ikm: ByteArray, phoneNonce: ByteArray, hostNonce: ByteArray, info: ByteArray): Keys {
    require(phoneNonce.size == HANDSHAKE_BYTES && hostNonce.size == HANDSHAKE_BYTES) { "handshake nonces must be 16 bytes" }
    val prk = hmac(phoneNonce + hostNonce, ikm) // HKDF-Extract: the salt is the HMAC key, the key material the message
    val t1 = hmac(prk, info + byteArrayOf(1))
    val t2 = hmac(prk, t1 + info + byteArrayOf(2))
    return Keys(phoneToHost = t1, hostToPhone = t2)
  }

  /** X25519 on throwaway keys (Tink: the platform has no implementation below Android 13). */
  object X25519 {
    fun generatePrivate(): ByteArray = TinkX25519.generatePrivateKey()

    fun publicFrom(privateKey: ByteArray): ByteArray {
      require(privateKey.size == 32) { "x25519 private key must be 32 bytes" }
      return TinkX25519.publicFromPrivate(privateKey)
    }

    /** Throws [IllegalArgumentException] for a malformed key or a low-order public key (all-zero secret). */
    fun shared(privateKey: ByteArray, peerPublic: ByteArray): ByteArray {
      require(privateKey.size == 32 && peerPublic.size == 32) { "x25519 keys must be 32 bytes" }
      return try {
        TinkX25519.computeSharedSecret(privateKey, peerPublic)
      } catch (e: GeneralSecurityException) {
        throw IllegalArgumentException("unusable x25519 public key", e)
      }
    }
  }

  private fun hmac(key: ByteArray, data: ByteArray): ByteArray =
    Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(key, "HmacSHA256")) }.doFinal(data)

  /** 12-byte GCM nonce: four zero bytes, then the frame counter as a big-endian 64-bit integer. */
  private fun nonceFor(counter: Long): ByteArray {
    val nonce = ByteArray(12)
    for (i in 0 until 8) nonce[11 - i] = (counter ushr (8 * i)).toByte()
    return nonce
  }

  private fun cipher(mode: Int, key: ByteArray, counter: Long, room: ByteArray): Cipher =
    Cipher.getInstance("AES/GCM/NoPadding").apply {
      init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonceFor(counter)))
      updateAAD(room)
    }

  private val encoder get() = Base64.getUrlEncoder().withoutPadding()

  /** Seals the frames this side sends. The counter is the nonce, so a key never sees the same nonce twice. */
  class Sealer(key: ByteArray, roomId: String) {
    private val key = key.copyOf().also { require(it.size == 32) { "direction key must be 32 bytes" } }
    private val room = roomId.toByteArray(Charsets.UTF_8)
    private var counter = 0L

    fun seal(plain: String): String = seal(plain.toByteArray(Charsets.UTF_8))

    fun seal(plain: ByteArray): String {
      val sealed = cipher(Cipher.ENCRYPT_MODE, key, counter, room).doFinal(plain)
      counter += 1
      return encoder.encodeToString(sealed)
    }
  }

  /**
   * Opens the frames the other side sends, strictly in order: the expected counter is the nonce, so a
   * replayed, resent or reordered frame fails authentication. A failed open changes nothing.
   */
  class Opener(key: ByteArray, roomId: String) {
    private val key = key.copyOf().also { require(it.size == 32) { "direction key must be 32 bytes" } }
    private val room = roomId.toByteArray(Charsets.UTF_8)
    private var counter = 0L

    fun open(frame: String): ByteArray {
      if (!B64_URL_TEXT.matches(frame)) throw BadFrame("frame is not base64url")
      val bytes = try { Base64.getUrlDecoder().decode(frame) } catch (_: IllegalArgumentException) { throw BadFrame("frame is not base64url") }
      if (bytes.size < TAG_BYTES) throw BadFrame("frame too short")
      val plain = try {
        cipher(Cipher.DECRYPT_MODE, key, counter, room).doFinal(bytes)
      } catch (_: GeneralSecurityException) {
        throw BadFrame("frame failed authentication")
      }
      counter += 1 // only after the tag checked out
      return plain
    }
  }

  /** `H1.<nonce>` from the phone, `H2.<nonce>` from the PC. */
  fun handshakeFrame(tag: String, nonce: ByteArray): String = tag + encoder.encodeToString(nonce)

  /** A v2 handshake half: the nonce and the sender's throwaway X25519 public key. */
  class HandshakeV2(val nonce: ByteArray, val publicKey: ByteArray)

  /** `H1.<nonce>.<ephemeral public key>` from the phone, `H2.<nonce>.<ephemeral public key>` from the PC. */
  fun handshakeFrameV2(tag: String, nonce: ByteArray, publicKey: ByteArray): String =
    tag + encoder.encodeToString(nonce) + "." + encoder.encodeToString(publicKey)

  /** Both fields of a v2 handshake frame with the expected [tag], or null for anything else (a v1 frame included). */
  fun parseHandshakeV2(tag: String, frame: String): HandshakeV2? {
    if (!frame.startsWith(tag)) return null
    val parts = frame.substring(tag.length).split('.')
    if (parts.size != 2 || parts.any { !B64_URL_TEXT.matches(it) }) return null
    val nonce = try { Base64.getUrlDecoder().decode(parts[0]) } catch (_: IllegalArgumentException) { return null }
    val pub = try { Base64.getUrlDecoder().decode(parts[1]) } catch (_: IllegalArgumentException) { return null }
    return if (nonce.size == HANDSHAKE_BYTES && pub.size == 32) HandshakeV2(nonce, pub) else null
  }

  /** The nonce of a handshake frame with the expected [tag], or null for anything else. */
  fun parseHandshake(tag: String, frame: String): ByteArray? {
    if (!frame.startsWith(tag)) return null
    val body = frame.substring(tag.length)
    if (!B64_URL_TEXT.matches(body)) return null
    val nonce = try { Base64.getUrlDecoder().decode(body) } catch (_: IllegalArgumentException) { return null }
    return nonce.takeIf { it.size == HANDSHAKE_BYTES }
  }

  /** The master key as it travels in the pairing QR: 43 unpadded base64url characters. */
  fun encodeKey(key: ByteArray): String = encoder.encodeToString(key)

  fun decodeKey(text: String): ByteArray? {
    if (!Regex("^[A-Za-z0-9_-]{43}$").matches(text)) return null
    return Base64.getUrlDecoder().decode(text).takeIf { it.size == KEY_BYTES }
  }
}
