package dev.picode.mobile.chat

/** Wraps 16-bit little-endian PCM samples in a minimal RIFF/WAVE container the bridge can transcribe. */
fun pcmToWav(pcm: ByteArray, sampleRate: Int = 16_000, channels: Int = 1): ByteArray {
  val bitsPerSample = 16
  val blockAlign = channels * bitsPerSample / 8
  val byteRate = sampleRate * blockAlign
  val out = ByteArray(44 + pcm.size)

  fun ascii(offset: Int, text: String) {
    text.forEachIndexed { index, char -> out[offset + index] = char.code.toByte() }
  }
  fun intLe(offset: Int, value: Int) {
    out[offset] = value.toByte()
    out[offset + 1] = (value ushr 8).toByte()
    out[offset + 2] = (value ushr 16).toByte()
    out[offset + 3] = (value ushr 24).toByte()
  }
  fun shortLe(offset: Int, value: Int) {
    out[offset] = value.toByte()
    out[offset + 1] = (value ushr 8).toByte()
  }

  ascii(0, "RIFF")
  intLe(4, 36 + pcm.size)
  ascii(8, "WAVE")
  ascii(12, "fmt ")
  intLe(16, 16)
  shortLe(20, 1) // PCM
  shortLe(22, channels)
  intLe(24, sampleRate)
  intLe(28, byteRate)
  shortLe(32, blockAlign)
  shortLe(34, bitsPerSample)
  ascii(36, "data")
  intLe(40, pcm.size)
  pcm.copyInto(out, 44)
  return out
}
