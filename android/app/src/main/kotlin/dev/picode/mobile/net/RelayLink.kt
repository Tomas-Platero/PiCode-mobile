package dev.picode.mobile.net

import java.security.SecureRandom
import java.util.Base64

/**
 * The phone's side of one relay connection: the forward-secret handshake, then sealing and opening frames,
 * with big messages cut into pieces and put back together (docs/RELAY-E2E.md). No sockets here, so every
 * "what if the other side misbehaves" case is a unit test.
 */
class RelayLink(
  private val key: ByteArray,
  private val room: String,
  random: () -> ByteArray = { ByteArray(RelayCrypto.HANDSHAKE_BYTES).also { SecureRandom().nextBytes(it) } },
  throwawayPrivateKey: () -> ByteArray = RelayCrypto.X25519::generatePrivate,
  private val pieceId: () -> String = ::randomPieceId,
) {
  sealed interface Incoming {
    /** The handshake finished; frames can flow. */
    data object Ready : Incoming
    data class Plain(val text: String) : Incoming
    /** One piece of a big message arrived; the rest is coming. */
    data object Pending : Incoming
    /** Nothing can be trusted on this connection any more: drop it. */
    data class Failed(val reason: String) : Incoming
  }

  private val phoneNonce = random()
  private var privateKey: ByteArray? = throwawayPrivateKey()
  private var sealer: RelayCrypto.Sealer? = null
  private var opener: RelayCrypto.Opener? = null
  private val reassembler = RelayChunks.Reassembler()

  val ready: Boolean get() = sealer != null

  /** The first frame of the connection: our nonce and a throwaway public key. */
  fun hello(): String = RelayCrypto.handshakeFrameV2(RelayCrypto.PHONE_HELLO, phoneNonce, RelayCrypto.X25519.publicFrom(privateKey ?: error("handshake already done")))

  fun receive(frame: String): Incoming {
    val open = opener
    if (open == null) return finishHandshake(frame)
    if (!frame.startsWith(RelayCrypto.SEALED)) return Incoming.Failed("unexpected frame")
    val plain = try {
      String(open.open(frame.substring(RelayCrypto.SEALED.length)), Charsets.UTF_8)
    } catch (e: RelayCrypto.BadFrame) {
      return Incoming.Failed(e.message ?: "bad frame")
    }
    return when (val piece = reassembler.accept(plain)) {
      is RelayChunks.Result.Whole -> Incoming.Plain(piece.text)
      RelayChunks.Result.Pending -> Incoming.Pending
      is RelayChunks.Result.Failed -> Incoming.Failed(piece.reason)
    }
  }

  private fun finishHandshake(frame: String): Incoming {
    val mine = privateKey ?: return Incoming.Failed("unexpected frame before the handshake")
    // A PC that answers without a throwaway key is refused, never silently downgraded: the point is that a
    // stolen relay key must not open recorded traffic.
    val host = RelayCrypto.parseHandshakeV2(RelayCrypto.HOST_HELLO, frame)
      ?: return Incoming.Failed("the PC did not answer with a forward-secret handshake; update PiCode on it")
    val shared = try {
      RelayCrypto.X25519.shared(mine, host.publicKey)
    } catch (_: IllegalArgumentException) {
      return Incoming.Failed("the PC sent an unusable key")
    }
    val keys = RelayCrypto.deriveKeysV2(key, phoneNonce, host.nonce, shared)
    sealer = RelayCrypto.Sealer(keys.phoneToHost, room)
    opener = RelayCrypto.Opener(keys.hostToPhone, room)
    privateKey = null // the throwaway key has done its job
    return Incoming.Ready
  }

  /**
   * The texts to put on the wire for [plain] (several for a big message), or null while the handshake is not done.
   * Throws [IllegalArgumentException] for a message that cannot fit in the allowed number of pieces.
   */
  fun seal(plain: String): List<String>? {
    val s = sealer ?: return null
    return RelayChunks.split(plain, pieceId()).map { RelayCrypto.SEALED + s.seal(it) }
  }

  companion object {
    fun randomPieceId(): String {
      val bytes = ByteArray(6).also { SecureRandom().nextBytes(it) }
      return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) // 6 bytes -> exactly 8 characters
    }
  }
}
