package dev.picode.mobile.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayLinkTest {
  private val room = "room-abcdefghijklmnopqrstuv"
  private val key = ByteArray(32) { 9 }
  private val phoneNonce = ByteArray(16) { 1 }
  private val hostNonce = ByteArray(16) { 2 }
  private val phonePrivate = ByteArray(32) { 3 }
  private val hostPrivate = ByteArray(32) { 4 }

  private fun link(pieceId: String = "AbCd_-12") = RelayLink(key, room, { phoneNonce }, { phonePrivate }, { pieceId })

  /** What the PC does after seeing the phone's hello. */
  private class Pc(key: ByteArray, room: String, hello: String, hostNonce: ByteArray, hostPrivate: ByteArray) {
    private val phone = RelayCrypto.parseHandshakeV2(RelayCrypto.PHONE_HELLO, hello)!!
    private val shared = RelayCrypto.X25519.shared(hostPrivate, phone.publicKey)
    private val keys = RelayCrypto.deriveKeysV2(key, phone.nonce, hostNonce, shared)
    val seal = RelayCrypto.Sealer(keys.hostToPhone, room)
    val open = RelayCrypto.Opener(keys.phoneToHost, room)
    val hello = RelayCrypto.handshakeFrameV2(RelayCrypto.HOST_HELLO, hostNonce, RelayCrypto.X25519.publicFrom(hostPrivate))
  }

  private fun pcFor(link: RelayLink) = Pc(key, room, link.hello(), hostNonce, hostPrivate)

  private fun sealed(text: String) = RelayCrypto.SEALED + text

  @Test
  fun theFirstThingThePhoneSaysIsItsNonceAndItsThrowawayPublicKey() {
    val expected = RelayCrypto.handshakeFrameV2(RelayCrypto.PHONE_HELLO, phoneNonce, RelayCrypto.X25519.publicFrom(phonePrivate))
    assertEquals(expected, link().hello())
  }

  @Test
  fun nothingCanBeSentBeforeTheHandshakeIsDone() {
    assertNull(link().seal("""{"type":"auth"}"""))
  }

  @Test
  fun theHostsHalfCompletesTheHandshakeAndThenFramesFlowBothWays() {
    val link = link()
    val pc = pcFor(link)
    assertEquals(RelayLink.Incoming.Ready, link.receive(pc.hello))
    assertTrue(link.ready)

    val out = link.seal("""{"type":"auth"}""")!!
    assertEquals(1, out.size)
    assertTrue(out[0].startsWith(RelayCrypto.SEALED))
    assertEquals("""{"type":"auth"}""", String(pc.open.open(out[0].removePrefix(RelayCrypto.SEALED))))

    assertEquals(RelayLink.Incoming.Plain("""{"type":"hello"}"""), link.receive(sealed(pc.seal.seal("""{"type":"hello"}"""))))
  }

  @Test
  fun aPcThatAnswersWithoutAThrowawayKeyIsRefusedNeverDowngraded() {
    val link = link()
    link.hello()
    val v1Reply = RelayCrypto.handshakeFrame(RelayCrypto.HOST_HELLO, hostNonce)
    val result = link.receive(v1Reply)
    assertTrue(result is RelayLink.Incoming.Failed)
    assertFalse(link.ready)
  }

  @Test
  fun aLowOrderHostKeyFailsTheHandshake() {
    val link = link()
    link.hello()
    val result = link.receive(RelayCrypto.handshakeFrameV2(RelayCrypto.HOST_HELLO, hostNonce, ByteArray(32)))
    assertTrue(result is RelayLink.Incoming.Failed)
  }

  @Test
  fun aSealedFrameBeforeTheHandshakeFails() {
    val link = link()
    assertTrue(link.receive(sealed(pcFor(link).seal.seal("early"))) is RelayLink.Incoming.Failed)
    assertFalse(link.ready)
  }

  @Test
  fun garbageAndASecondHandshakeFail() {
    val link = link()
    assertTrue(link.receive("hello") is RelayLink.Incoming.Failed)
    val pc = pcFor(link)
    link.receive(pc.hello)
    assertTrue(link.receive(pc.hello) is RelayLink.Incoming.Failed)
    assertTrue(link.receive("hello") is RelayLink.Incoming.Failed)
  }

  @Test
  fun aTamperedOrReplayedFrameFails() {
    val link = link()
    val pc = pcFor(link)
    link.receive(pc.hello)
    val frame = sealed(pc.seal.seal("pay"))
    assertTrue(link.receive(frame) is RelayLink.Incoming.Plain)
    assertTrue(link.receive(frame) is RelayLink.Incoming.Failed) // replay
    assertTrue(link.receive(sealed("AAAA")) is RelayLink.Incoming.Failed)
  }

  @Test
  fun aWrongKeyNeverCompletesAnythingUseful() {
    val link = RelayLink(ByteArray(32) { 5 }, room, { phoneNonce }, { phonePrivate }, { "AbCd_-12" })
    val pc = Pc(key, room, link.hello(), hostNonce, hostPrivate)
    assertEquals(RelayLink.Incoming.Ready, link.receive(pc.hello)) // the handshake itself carries no secret
    assertTrue(link.receive(sealed(pc.seal.seal("hello"))) is RelayLink.Incoming.Failed)
  }

  @Test
  fun everyConnectionDrawsFreshRandomness() {
    assertFalse(RelayLink(key, room).hello() == RelayLink(key, room).hello())
  }

  @Test
  fun aBigMessageIsSentAsSeveralSealedPiecesInOrderAndTheHostReassemblesIt() {
    val link = link()
    val pc = pcFor(link)
    link.receive(pc.hello)
    val message = """{"d":"""" + "x".repeat(400_000) + """"}"""
    val frames = link.seal(message)!!
    assertEquals(3, frames.size)
    val reassembler = RelayChunks.Reassembler()
    var last: RelayChunks.Result = RelayChunks.Result.Pending
    for (frame in frames) last = reassembler.accept(String(pc.open.open(frame.removePrefix(RelayCrypto.SEALED)), Charsets.UTF_8))
    assertEquals(RelayChunks.Result.Whole(message), last)
  }

  @Test
  fun aBigMessageFromThePcComesBackWholeAfterItsPendingPieces() {
    val link = link()
    val pc = pcFor(link)
    link.receive(pc.hello)
    val message = """{"d":"""" + "y".repeat(300_000) + """"}"""
    val pieces = RelayChunks.split(message, "Zz09_-ab")
    assertEquals(RelayLink.Incoming.Pending, link.receive(sealed(pc.seal.seal(pieces[0]))))
    assertEquals(RelayLink.Incoming.Plain(message), link.receive(sealed(pc.seal.seal(pieces[1]))))
  }

  @Test
  fun aPieceOutOfOrderFromThePcFailsTheConnection() {
    val link = link()
    val pc = pcFor(link)
    link.receive(pc.hello)
    val pieces = RelayChunks.split("""{"d":"""" + "y".repeat(300_000) + """"}""", "Zz09_-ab")
    assertTrue(link.receive(sealed(pc.seal.seal(pieces[1]))) is RelayLink.Incoming.Failed)
  }

  @Test
  fun aMessageThatCannotFitInFortyPiecesIsRefusedWhenSending() {
    val link = link()
    link.receive(pcFor(link).hello)
    assertThrows(IllegalArgumentException::class.java) { link.seal("""{"d":"""" + "z".repeat(RelayChunks.PIECE_BYTES * 41) + """"}""") }
  }
}
