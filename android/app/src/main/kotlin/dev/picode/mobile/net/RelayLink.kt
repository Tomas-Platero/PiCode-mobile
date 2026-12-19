package dev.picode.mobile.net

import java.security.SecureRandom

/**
 * The phone's side of one relay connection: the handshake, then sealing and opening frames
 * (docs/RELAY-E2E.md). No sockets here, so every "what if the other side misbehaves" case is a unit test.
 */
class RelayLink(
  private val key: ByteArray,
  private val room: String,
  random: () -> ByteArray = { ByteArray(RelayCrypto.HANDSHAKE_BYTES).also { SecureRandom().nextBytes(it) } },
) {
  sealed interface Incoming {
    /** The handshake finished; frames can flow. */
    data object Ready : Incoming
    data class Plain(val text: String) : Incoming
    /** Nothing can be trusted on this connection any more: drop it. */
    data class Failed(val reason: String) : Incoming
  }

  private val phoneNonce = random()
  private var sealer: RelayCrypto.Sealer? = null
  private var opener: RelayCrypto.Opener? = null

  val ready: Boolean get() = sealer != null

  /** The first frame of the connection. */
  fun hello(): String = RelayCrypto.handshakeFrame(RelayCrypto.PHONE_HELLO, phoneNonce)

  fun receive(frame: String): Incoming {
    val open = opener
    if (open == null) {
      val hostNonce = RelayCrypto.parseHandshake(RelayCrypto.HOST_HELLO, frame) ?: return Incoming.Failed("unexpected frame before the handshake")
      val keys = RelayCrypto.deriveKeys(key, phoneNonce, hostNonce)
      sealer = RelayCrypto.Sealer(keys.phoneToHost, room)
      opener = RelayCrypto.Opener(keys.hostToPhone, room)
      return Incoming.Ready
    }
    if (!frame.startsWith(RelayCrypto.SEALED)) return Incoming.Failed("unexpected frame")
    return try {
      Incoming.Plain(String(open.open(frame.substring(RelayCrypto.SEALED.length)), Charsets.UTF_8))
    } catch (e: RelayCrypto.BadFrame) {
      Incoming.Failed(e.message ?: "bad frame")
    }
  }

  /** The text to put on the wire for [plain], or null while the handshake is not done. */
  fun seal(plain: String): String? = sealer?.let { RelayCrypto.SEALED + it.seal(plain) }
}
