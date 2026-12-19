package dev.picode.mobile.net

import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayChunksTest {
  private fun sha256(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
  private fun big(n: Int) = """{"d":"""" + "x".repeat(n) + """"}"""

  @Test
  fun aSmallMessageIsNotCut() {
    assertEquals(listOf("""{"type":"prompt"}"""), RelayChunks.split("""{"type":"prompt"}""", "AbCd_-12"))
    val atTheLimit = big(RelayChunks.WHOLE_LIMIT_BYTES - 8)
    assertEquals(RelayChunks.WHOLE_LIMIT_BYTES, atTheLimit.toByteArray().size)
    assertEquals(1, RelayChunks.split(atTheLimit, "AbCd_-12").size)
  }

  @Test
  fun aMessageOverTheLimitIsCutAndComesBackWhole() {
    val message = big(RelayChunks.WHOLE_LIMIT_BYTES - 7) // one byte over
    val pieces = RelayChunks.split(message, "AbCd_-12")
    assertEquals(2, pieces.size)
    val reassembler = RelayChunks.Reassembler()
    assertEquals(RelayChunks.Result.Pending, reassembler.accept(pieces[0]))
    assertEquals(RelayChunks.Result.Whole(message), reassembler.accept(pieces[1]))
  }

  @Test
  fun multiByteTextSurvivesACutInTheMiddleOfACharacter() {
    val message = """{"d":"""" + "\u00e9\u2713\ud83d\ude00".repeat(60_000) + """"}"""
    val pieces = RelayChunks.split(message, "Zz09_-ab")
    assertTrue(pieces.size > 1)
    val reassembler = RelayChunks.Reassembler()
    var last: RelayChunks.Result = RelayChunks.Result.Pending
    for (piece in pieces) last = reassembler.accept(piece)
    assertEquals(RelayChunks.Result.Whole(message), last)
  }

  @Test
  fun matchesTheChunkingVectorOfThePc() {
    val v = Json.parseToJsonElement(File("../../docs/relay-test-vectors-v2.json").readText()).jsonObject["chunking"]!!.jsonObject
    val message = big(400_000)
    assertEquals(v["messageBytes"]!!.jsonPrimitive.content.toInt(), message.toByteArray().size)
    val pieces = RelayChunks.split(message, v["id"]!!.jsonPrimitive.content)
    val expected = v["pieces"] as JsonArray
    assertEquals(v["total"]!!.jsonPrimitive.content.toInt(), pieces.size)
    pieces.forEachIndexed { i, piece ->
      val e = expected[i].jsonObject
      assertEquals(e["length"]!!.jsonPrimitive.content.toInt(), piece.length)
      assertEquals(e["head"]!!.jsonPrimitive.content, piece.take(40))
      assertEquals(e["sha256"]!!.jsonPrimitive.content, sha256(piece))
      assertTrue(piece.toByteArray().size <= 262_144)
    }
    val reassembler = RelayChunks.Reassembler()
    var last: RelayChunks.Result = RelayChunks.Result.Pending
    for (piece in pieces) last = reassembler.accept(piece)
    assertEquals(RelayChunks.Result.Whole(message), last)
  }

  @Test
  fun aMessageThatNeedsMoreThanFortyPiecesIsRefusedWhenSending() {
    val tooBig = big(RelayChunks.PIECE_BYTES * RelayChunks.MAX_PIECES + 10)
    org.junit.Assert.assertThrows(IllegalArgumentException::class.java) { RelayChunks.split(tooBig, "AbCd_-12") }
  }

  @Test
  fun ordinaryMessagesPassThroughTheReassembler() {
    assertEquals(RelayChunks.Result.Whole("""{"type":"hello"}"""), RelayChunks.Reassembler().accept("""{"type":"hello"}"""))
  }

  @Test
  fun piecesMustArriveInOrderStartingAtZero() {
    val pieces = RelayChunks.split(big(400_000), "AbCd_-12")
    assertTrue(RelayChunks.Reassembler().accept(pieces[1]) is RelayChunks.Result.Failed) // starts at 1
    val r = RelayChunks.Reassembler()
    r.accept(pieces[0])
    assertTrue(r.accept(pieces[2]) is RelayChunks.Result.Failed) // skips 1
    val again = RelayChunks.Reassembler()
    again.accept(pieces[0])
    assertTrue(again.accept(pieces[0]) is RelayChunks.Result.Failed) // repeats 0
  }

  @Test
  fun malformedPiecesFail() {
    val ok = RelayChunks.split(big(400_000), "AbCd_-12")[0]
    for (bad in listOf("~", "~AbCd_-12", "~AbCd_-12.0.3", "~short.0.3.AAAA", "~AbCd_-12.x.3.AAAA", "~AbCd_-12.0.41.AAAA", "~AbCd_-12.3.3.AAAA", "~AbCd_-12.0.3.!!!!", "~AbCd_-12.0.3." + "A".repeat(300_000))) {
      assertTrue(bad.take(30), RelayChunks.Reassembler().accept(bad) is RelayChunks.Result.Failed)
    }
    // the count must not change halfway
    val r = RelayChunks.Reassembler()
    r.accept(ok)
    assertTrue(r.accept("~AbCd_-12.1.4.AAAA") is RelayChunks.Result.Failed)
  }

  @Test
  fun atMostFourMessagesMayBeOpenAtOnce() {
    val r = RelayChunks.Reassembler()
    for (id in listOf("aaaaaaa1", "aaaaaaa2", "aaaaaaa3", "aaaaaaa4")) assertEquals(RelayChunks.Result.Pending, r.accept("~$id.0.2.AAAA"))
    assertTrue(r.accept("~aaaaaaa5.0.2.AAAA") is RelayChunks.Result.Failed)
  }

  @Test
  fun aFinishedMessageFreesItsSlot() {
    val r = RelayChunks.Reassembler()
    for (id in listOf("aaaaaaa1", "aaaaaaa2", "aaaaaaa3")) r.accept("~$id.0.2.AAAA")
    assertEquals(RelayChunks.Result.Pending, r.accept("~aaaaaaa4.0.2.AAAA"))
    r.accept("~aaaaaaa4.1.2.AAAA") // completes #4
    assertEquals(RelayChunks.Result.Pending, r.accept("~aaaaaaa5.0.2.AAAA"))
  }

  @Test
  fun interleavedMessagesReassembleIndependently() {
    val a = big(300_000)
    val b = """{"d":"""" + "y".repeat(300_000) + """"}"""
    val pa = RelayChunks.split(a, "aaaaaaaa")
    val pb = RelayChunks.split(b, "bbbbbbbb")
    val r = RelayChunks.Reassembler()
    assertEquals(RelayChunks.Result.Pending, r.accept(pa[0]))
    assertEquals(RelayChunks.Result.Pending, r.accept(pb[0]))
    assertEquals(RelayChunks.Result.Whole(a), r.accept(pa[1]))
    assertEquals(RelayChunks.Result.Whole(b), r.accept(pb[1]))
  }
}
