package dev.picode.mobile.net

import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * Messages too big for one frame (opening a large file) travel as several sealed frames
 * (docs/RELAY-E2E.md). A message over [WHOLE_LIMIT_BYTES] UTF-8 bytes is cut every [PIECE_BYTES] raw bytes;
 * each piece is `~<id>.<i>.<n>.<base64url data>`. Plain messages start with `{`, so they never look like a piece.
 */
object RelayChunks {
  const val WHOLE_LIMIT_BYTES = 262_144
  const val PIECE_BYTES = 192_000
  const val MAX_PIECES = 40
  const val MAX_OPEN = 4
  const val MAX_BUFFERED_BYTES = 10 * 1024 * 1024
  private val ID = Regex("^[A-Za-z0-9_-]{8}$")
  private val DATA = Regex("^[A-Za-z0-9_-]*$")

  sealed interface Result {
    data class Whole(val text: String) : Result
    /** A piece was kept; more are coming. */
    data object Pending : Result
    /** The peer broke the rules: drop the connection. */
    data class Failed(val reason: String) : Result
  }

  /** The texts to seal for [message]: itself when small, else its pieces. */
  fun split(message: String, id: String): List<String> {
    require(ID.matches(id)) { "piece id must be 8 url-safe characters" }
    val bytes = message.toByteArray(Charsets.UTF_8)
    if (bytes.size <= WHOLE_LIMIT_BYTES) return listOf(message)
    val count = (bytes.size + PIECE_BYTES - 1) / PIECE_BYTES
    require(count <= MAX_PIECES) { "message too large" }
    val encoder = Base64.getUrlEncoder().withoutPadding()
    return (0 until count).map { i ->
      val slice = bytes.copyOfRange(i * PIECE_BYTES, minOf(bytes.size, (i + 1) * PIECE_BYTES))
      "~$id.$i.$count.${encoder.encodeToString(slice)}"
    }
  }

  /** Puts the pieces of each message back together, strictly in order. One per connection. */
  class Reassembler {
    private class Open(val total: Int, var next: Int, val bytes: ByteArrayOutputStream)

    private val open = LinkedHashMap<String, Open>()
    private var buffered = 0

    fun accept(plain: String): Result {
      if (!plain.startsWith("~")) return Result.Whole(plain)
      val firstDot = plain.indexOf('.')
      val secondDot = if (firstDot < 0) -1 else plain.indexOf('.', firstDot + 1)
      val thirdDot = if (secondDot < 0) -1 else plain.indexOf('.', secondDot + 1)
      if (thirdDot < 0) return Result.Failed("malformed piece")
      val id = plain.substring(1, firstDot)
      val index = plain.substring(firstDot + 1, secondDot).takeIf { it.length in 1..3 }?.toIntOrNull()
      val total = plain.substring(secondDot + 1, thirdDot).takeIf { it.length in 1..3 }?.toIntOrNull()
      val data = plain.substring(thirdDot + 1)
      if (!ID.matches(id) || index == null || total == null || total !in 1..MAX_PIECES || index !in 0 until total || !DATA.matches(data)) {
        return Result.Failed("malformed piece")
      }
      val raw = try { Base64.getUrlDecoder().decode(data) } catch (_: IllegalArgumentException) { return Result.Failed("malformed piece") }
      if (raw.size > PIECE_BYTES) return Result.Failed("piece too large")

      val state = open[id]
      if (state == null) {
        if (index != 0) return Result.Failed("piece out of order")
        if (open.size >= MAX_OPEN) return Result.Failed("too many open messages")
      } else if (state.total != total || state.next != index) {
        return Result.Failed("piece out of order")
      }
      if (buffered + raw.size > MAX_BUFFERED_BYTES) return Result.Failed("too much data in flight")

      val current = state ?: Open(total, 0, ByteArrayOutputStream()).also { open[id] = it }
      current.bytes.write(raw)
      current.next += 1
      buffered += raw.size
      if (current.next < current.total) return Result.Pending
      open.remove(id)
      buffered -= current.bytes.size()
      return Result.Whole(String(current.bytes.toByteArray(), Charsets.UTF_8))
    }
  }
}
