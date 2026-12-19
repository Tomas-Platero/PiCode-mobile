package dev.picode.mobile.chat

import kotlin.math.sqrt

/** Root-mean-square level of 16-bit little-endian mono PCM (0..32768 scale). */
fun pcm16Rms(buffer: ByteArray, length: Int): Float {
  val samples = length / 2
  if (samples <= 0) return 0f
  var sum = 0.0
  for (index in 0 until samples) {
    val sample = buffer[index * 2 + 1].toInt() * 256 + (buffer[index * 2].toInt() and 0xff)
    sum += sample.toDouble() * sample
  }
  return sqrt(sum / samples).toFloat()
}

/**
 * Decides when a spoken prompt has finished: the microphone stops by itself after a short pause
 * once speech was heard, or gives up when nobody spoke. Pure, so the timing rules are unit-tested.
 */
class VoiceActivityGate(
  private val calibrateMs: Long = 300,
  private val silenceMs: Long = 1_400,
  private val waitMs: Long = 8_000,
  private val maxMs: Long = 60_000,
  private val floorThreshold: Float = 550f,
  private val noiseFactor: Float = 2.5f,
) {
  private var noiseFloor = 150f
  private var startedAt = -1L
  private var lastSpeechAt = 0L
  var heardSpeech = false
    private set
  /** True while the last chunk evaluated was speech, so callers can trim the trailing silence. */
  var isSpeech = false
    private set

  /** Feeds one chunk's level; returns true when the recording should stop. */
  fun evaluate(rms: Float, nowMs: Long): Boolean {
    if (startedAt < 0) startedAt = nowMs
    val elapsed = nowMs - startedAt
    isSpeech = false
    if (elapsed >= maxMs) return true
    if (elapsed < calibrateMs) {
      // Capped so speaking right away cannot raise the floor above real speech.
      noiseFloor = (noiseFloor * 0.6f + rms * 0.4f).coerceIn(20f, 300f)
      return false
    }
    val threshold = maxOf(floorThreshold, noiseFloor * noiseFactor)
    if (rms >= threshold) {
      isSpeech = true
      heardSpeech = true
      lastSpeechAt = nowMs
    } else if (!heardSpeech) {
      noiseFloor = (noiseFloor * 0.92f + rms * 0.08f).coerceIn(20f, 300f)
    }
    if (!heardSpeech) return elapsed >= waitMs
    return nowMs - lastSpeechAt >= silenceMs
  }
}
