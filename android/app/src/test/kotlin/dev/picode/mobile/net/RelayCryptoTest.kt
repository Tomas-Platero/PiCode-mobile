package dev.picode.mobile.net

import java.io.File
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayCryptoTest {
  private val room = "room-abcdefghijklmnopqrstuv"
  private val key = ByteArray(RelayCrypto.KEY_BYTES) { 7 }
  private val cn = ByteArray(RelayCrypto.HANDSHAKE_BYTES) { 1 }
  private val hn = ByteArray(RelayCrypto.HANDSHAKE_BYTES) { 2 }

  /** The PC's view of the same connection: it seals what the phone opens. */
  private class Both(room: String, keys: RelayCrypto.Keys) {
    val phoneSeal = RelayCrypto.Sealer(keys.phoneToHost, room)
    val phoneOpen = RelayCrypto.Opener(keys.hostToPhone, room)
    val hostSeal = RelayCrypto.Sealer(keys.hostToPhone, room)
    val hostOpen = RelayCrypto.Opener(keys.phoneToHost, room)
  }

  private fun pair() = Both(room, RelayCrypto.deriveKeys(key, cn, hn))

  @Test
  fun aFrameSealedByOneSideOpensOnTheOtherInOrder() {
    val p = pair()
    for (text in listOf("""{"type":"hello"}""", "h\u00e9llo \u2028 \u2713", "")) {
      assertEquals(text, String(p.hostOpen.open(p.phoneSeal.seal(text)), Charsets.UTF_8))
      assertEquals(text, String(p.phoneOpen.open(p.hostSeal.seal(text)), Charsets.UTF_8))
    }
  }

  @Test
  fun aFrameIsPlainTextTheRelayCanCarry() {
    val frame = pair().phoneSeal.seal("""{"code":"pairing-code-123456"}""")
    assertTrue(Regex("^[A-Za-z0-9_-]+$").matches(frame))
    assertFalse(String(Base64.getUrlDecoder().decode(frame), Charsets.ISO_8859_1).contains("pairing-code"))
  }

  @Test
  fun aChangedFrameIsRefused() {
    val p = pair()
    val bytes = Base64.getUrlDecoder().decode(p.phoneSeal.seal("hello"))
    bytes[0] = (bytes[0].toInt() xor 1).toByte()
    assertThrows(RelayCrypto.BadFrame::class.java) { p.hostOpen.open(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)) }
  }

  @Test
  fun aReplayedFrameIsRefused() {
    val p = pair()
    val frame = p.phoneSeal.seal("pay")
    p.hostOpen.open(frame)
    assertThrows(RelayCrypto.BadFrame::class.java) { p.hostOpen.open(frame) }
  }

  @Test
  fun framesOutOfOrderAreRefusedAndAFailedOpenDoesNotMoveTheCounter() {
    val p = pair()
    val first = p.phoneSeal.seal("one")
    val second = p.phoneSeal.seal("two")
    assertThrows(RelayCrypto.BadFrame::class.java) { p.hostOpen.open(second) }
    assertEquals("one", String(p.hostOpen.open(first)))
    assertEquals("two", String(p.hostOpen.open(second)))
  }

  @Test
  fun aFrameMeantForThePcDoesNotOpenOnThePhone() {
    val p = pair()
    assertThrows(RelayCrypto.BadFrame::class.java) { p.phoneOpen.open(p.phoneSeal.seal("loop")) }
  }

  @Test
  fun anotherKeyRoomOrHandshakeCannotOpenTheFrame() {
    val frame = pair().phoneSeal.seal("hello")
    val keys = RelayCrypto.deriveKeys(key, cn, hn)
    val otherKey = RelayCrypto.deriveKeys(ByteArray(32) { 8 }, cn, hn)
    assertThrows(RelayCrypto.BadFrame::class.java) { RelayCrypto.Opener(otherKey.phoneToHost, room).open(frame) }
    assertThrows(RelayCrypto.BadFrame::class.java) { RelayCrypto.Opener(keys.phoneToHost, "another-room-abcdefghijklmno").open(frame) }
    val otherHandshake = RelayCrypto.deriveKeys(key, cn, ByteArray(16) { 3 })
    assertThrows(RelayCrypto.BadFrame::class.java) { RelayCrypto.Opener(otherHandshake.phoneToHost, room).open(frame) }
  }

  @Test
  fun theTwoDirectionsUseDifferentKeys() {
    val keys = RelayCrypto.deriveKeys(key, cn, hn)
    assertNotEquals(keys.phoneToHost.toList(), keys.hostToPhone.toList())
  }

  @Test
  fun badInputsAreRefusedUpFront() {
    assertThrows(IllegalArgumentException::class.java) { RelayCrypto.deriveKeys(ByteArray(16), cn, hn) }
    assertThrows(IllegalArgumentException::class.java) { RelayCrypto.deriveKeys(key, ByteArray(3), hn) }
    assertThrows(IllegalArgumentException::class.java) { RelayCrypto.Sealer(ByteArray(5), room) }
    val p = pair()
    assertThrows(RelayCrypto.BadFrame::class.java) { p.hostOpen.open("!!not base64!!") }
    assertThrows(RelayCrypto.BadFrame::class.java) { p.hostOpen.open("AAAA") }
  }

  @Test
  fun theKeyInTheQrIsFortyThreeUnpaddedCharacters() {
    val text = RelayCrypto.encodeKey(key)
    assertEquals(43, text.length)
    assertArrayEquals(key, RelayCrypto.decodeKey(text))
    assertNull(RelayCrypto.decodeKey("short"))
    assertNull(RelayCrypto.decodeKey("$text="))
  }

  @Test
  fun handshakeFramesRoundTripAndRejectGarbage() {
    val h1 = RelayCrypto.handshakeFrame(RelayCrypto.PHONE_HELLO, cn)
    assertTrue(h1.startsWith("H1."))
    assertArrayEquals(cn, RelayCrypto.parseHandshake(RelayCrypto.PHONE_HELLO, h1))
    assertNull(RelayCrypto.parseHandshake(RelayCrypto.HOST_HELLO, h1)) // H2 expected, H1 given
    assertNull(RelayCrypto.parseHandshake(RelayCrypto.HOST_HELLO, "H2.AAAA")) // wrong length
    assertNull(RelayCrypto.parseHandshake(RelayCrypto.HOST_HELLO, "E.AAAA"))
  }

  @Test
  fun matchesTheSharedTestVectorsTheBridgeIsCheckedAgainst() {
    val vectors = Json.parseToJsonElement(File("../../docs/relay-test-vectors.json").readText()).jsonObject
    fun text(name: String) = vectors[name]!!.jsonPrimitive.content
    fun bytes(name: String) = Base64.getUrlDecoder().decode(text(name))
    val keys = RelayCrypto.deriveKeys(bytes("key"), bytes("phoneNonce"), bytes("hostNonce"))
    assertEquals(text("phoneToHostKey"), Base64.getUrlEncoder().withoutPadding().encodeToString(keys.phoneToHost))
    assertEquals(text("hostToPhoneKey"), Base64.getUrlEncoder().withoutPadding().encodeToString(keys.hostToPhone))

    fun frames(name: String): List<Pair<String, String>> =
      (vectors[name] as JsonArray).map { it.jsonObject["plain"]!!.jsonPrimitive.content to it.jsonObject["frame"]!!.jsonPrimitive.content }

    val phone = RelayCrypto.Sealer(keys.phoneToHost, text("room"))
    assertEquals(frames("phoneToHost").map { it.second }, frames("phoneToHost").map { phone.seal(it.first) })
    val host = RelayCrypto.Sealer(keys.hostToPhone, text("room"))
    assertEquals(frames("hostToPhone").map { it.second }, frames("hostToPhone").map { host.seal(it.first) })

    // and what the PC sealed opens here, in order
    val opener = RelayCrypto.Opener(keys.hostToPhone, text("room"))
    for ((plain, frame) in frames("hostToPhone")) assertEquals(plain, String(opener.open(frame), Charsets.UTF_8))
  }
}
