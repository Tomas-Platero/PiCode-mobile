package dev.picode.mobile.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayLinkTest {
  private val room = "room-abcdefghijklmnopqrstuv"
  private val key = ByteArray(32) { 9 }
  private val phoneNonce = ByteArray(16) { 1 }
  private val hostNonce = ByteArray(16) { 2 }

  private fun link() = RelayLink(key, room) { phoneNonce }

  /** What the PC does after seeing the phone's hello. */
  private class Pc(key: ByteArray, room: String, phoneNonce: ByteArray, hostNonce: ByteArray) {
    private val keys = RelayCrypto.deriveKeys(key, phoneNonce, hostNonce)
    val seal = RelayCrypto.Sealer(keys.hostToPhone, room)
    val open = RelayCrypto.Opener(keys.phoneToHost, room)
    val hello = RelayCrypto.handshakeFrame(RelayCrypto.HOST_HELLO, hostNonce)
  }

  private fun pc() = Pc(key, room, phoneNonce, hostNonce)

  @Test
  fun theFirstThingThePhoneSaysIsItsHalfOfTheHandshake() {
    assertEquals(RelayCrypto.handshakeFrame(RelayCrypto.PHONE_HELLO, phoneNonce), link().hello())
  }

  @Test
  fun nothingCanBeSentBeforeTheHandshakeIsDone() {
    assertNull(link().seal("""{"type":"auth"}"""))
  }

  @Test
  fun theHostsHalfCompletesTheHandshakeAndThenFramesFlowBothWays() {
    val link = link()
    val pc = pc()
    assertEquals(RelayLink.Incoming.Ready, link.receive(pc.hello))
    assertTrue(link.ready)

    val out = link.seal("""{"type":"auth"}""")!!
    assertTrue(out.startsWith(RelayCrypto.SEALED))
    assertEquals("""{"type":"auth"}""", String(pc.open.open(out.removePrefix(RelayCrypto.SEALED))))

    val inbound = RelayCrypto.SEALED + pc.seal.seal("""{"type":"hello"}""")
    assertEquals(RelayLink.Incoming.Plain("""{"type":"hello"}"""), link.receive(inbound))
  }

  @Test
  fun aSealedFrameBeforeTheHandshakeFails() {
    val link = link()
    assertTrue(link.receive(RelayCrypto.SEALED + pc().seal.seal("early")) is RelayLink.Incoming.Failed)
    assertFalse(link.ready)
  }

  @Test
  fun garbageAndASecondHandshakeFail() {
    val link = link()
    assertTrue(link.receive("hello") is RelayLink.Incoming.Failed)
    link.receive(pc().hello)
    assertTrue(link.receive(pc().hello) is RelayLink.Incoming.Failed)
    assertTrue(link.receive("hello") is RelayLink.Incoming.Failed)
  }

  @Test
  fun aTamperedOrReplayedFrameFails() {
    val link = link()
    val pc = pc()
    link.receive(pc.hello)
    val frame = RelayCrypto.SEALED + pc.seal.seal("pay")
    assertTrue(link.receive(frame) is RelayLink.Incoming.Plain)
    assertTrue(link.receive(frame) is RelayLink.Incoming.Failed) // replay
    assertTrue(link.receive(RelayCrypto.SEALED + "AAAA") is RelayLink.Incoming.Failed)
  }

  @Test
  fun aWrongKeyNeverCompletesAnythingUseful() {
    val link = RelayLink(ByteArray(32) { 5 }, room) { phoneNonce }
    val pc = pc()
    assertEquals(RelayLink.Incoming.Ready, link.receive(pc.hello)) // the handshake itself carries no secret
    assertTrue(link.receive(RelayCrypto.SEALED + pc.seal.seal("hello")) is RelayLink.Incoming.Failed)
  }

  @Test
  fun everyConnectionDrawsFreshRandomness() {
    val a = RelayLink(key, room).hello()
    val b = RelayLink(key, room).hello()
    assertFalse(a == b)
  }
}
