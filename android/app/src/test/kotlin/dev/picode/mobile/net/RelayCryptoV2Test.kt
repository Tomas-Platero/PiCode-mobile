package dev.picode.mobile.net

import java.io.File
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** The forward-secret handshake (v2): X25519 ephemeral keys mixed into the key, checked against the PC's vectors. */
class RelayCryptoV2Test {
  private val vectors: JsonObject = Json.parseToJsonElement(File("../../docs/relay-test-vectors-v2.json").readText()).jsonObject
  private fun text(name: String) = vectors[name]!!.jsonPrimitive.content
  private fun bytes(name: String) = Base64.getUrlDecoder().decode(text(name))
  private fun b64(data: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(data)

  @Test
  fun theEphemeralPublicKeysAndTheSharedSecretMatchThePcVectors() {
    assertEquals(text("phonePublic"), b64(RelayCrypto.X25519.publicFrom(bytes("phonePrivateSeed"))))
    assertEquals(text("hostPublic"), b64(RelayCrypto.X25519.publicFrom(bytes("hostPrivateSeed"))))
    assertEquals(text("sharedSecret"), b64(RelayCrypto.X25519.shared(bytes("phonePrivateSeed"), bytes("hostPublic"))))
    assertEquals(text("sharedSecret"), b64(RelayCrypto.X25519.shared(bytes("hostPrivateSeed"), bytes("phonePublic"))))
  }

  @Test
  fun theHandshakeFramesMatchThePcVectors() {
    assertEquals(text("h1"), RelayCrypto.handshakeFrameV2(RelayCrypto.PHONE_HELLO, bytes("phoneNonce"), bytes("phonePublic")))
    val h2 = RelayCrypto.parseHandshakeV2(RelayCrypto.HOST_HELLO, text("h2"))!!
    assertArrayEquals(bytes("hostNonce"), h2.nonce)
    assertArrayEquals(bytes("hostPublic"), h2.publicKey)
  }

  @Test
  fun aV1HandshakeFrameIsNotAV2Frame() {
    assertNull(RelayCrypto.parseHandshakeV2(RelayCrypto.HOST_HELLO, RelayCrypto.handshakeFrame(RelayCrypto.HOST_HELLO, ByteArray(16))))
    assertNull(RelayCrypto.parseHandshakeV2(RelayCrypto.HOST_HELLO, text("h2") + ".extra"))
    assertNull(RelayCrypto.parseHandshakeV2(RelayCrypto.HOST_HELLO, "H2.AAAA.AAAA"))
    assertNull(RelayCrypto.parseHandshakeV2(RelayCrypto.PHONE_HELLO, text("h2")))
  }

  @Test
  fun theDerivedKeysAndSealedFramesMatchThePcVectors() {
    val keys = RelayCrypto.deriveKeysV2(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"), bytes("sharedSecret"))
    assertEquals(text("phoneToHostKey"), b64(keys.phoneToHost))
    assertEquals(text("hostToPhoneKey"), b64(keys.hostToPhone))

    fun frames(name: String) = (vectors[name] as JsonArray).map { it.jsonObject["plain"]!!.jsonPrimitive.content to it.jsonObject["frame"]!!.jsonPrimitive.content }
    val phone = RelayCrypto.Sealer(keys.phoneToHost, text("room"))
    assertEquals(frames("phoneToHost").map { it.second }, frames("phoneToHost").map { phone.seal(it.first) })
    val opener = RelayCrypto.Opener(keys.hostToPhone, text("room"))
    for ((plain, frame) in frames("hostToPhone")) assertEquals(plain, String(opener.open(frame), Charsets.UTF_8))
  }

  @Test
  fun v2KeysDifferFromV1KeysForTheSameHandshake() {
    val v1 = RelayCrypto.deriveKeys(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"))
    val v2 = RelayCrypto.deriveKeysV2(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"), bytes("sharedSecret"))
    assertNotEquals(v1.phoneToHost.toList(), v2.phoneToHost.toList())
  }

  @Test
  fun aDifferentSharedSecretGivesDifferentKeys() {
    val a = RelayCrypto.deriveKeysV2(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"), bytes("sharedSecret"))
    val b = RelayCrypto.deriveKeysV2(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"), ByteArray(32) { 1 })
    assertNotEquals(a.phoneToHost.toList(), b.phoneToHost.toList())
  }

  @Test
  fun freshEphemeralKeysAreRandomAndWellFormed() {
    val a = RelayCrypto.X25519.generatePrivate()
    val b = RelayCrypto.X25519.generatePrivate()
    assertEquals(32, a.size)
    assertNotEquals(a.toList(), b.toList())
    assertEquals(32, RelayCrypto.X25519.publicFrom(a).size)
  }

  @Test
  fun aLowOrderPublicKeyIsRefused() {
    // The all-zero point makes the shared secret all zeros whatever the private key is.
    assertThrows(IllegalArgumentException::class.java) { RelayCrypto.X25519.shared(RelayCrypto.X25519.generatePrivate(), ByteArray(32)) }
    assertThrows(IllegalArgumentException::class.java) { RelayCrypto.X25519.shared(ByteArray(5), ByteArray(32)) }
    assertTrue(true)
  }
}
