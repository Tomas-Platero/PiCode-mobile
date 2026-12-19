package dev.picode.mobile.chat

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceWavTest {
  private fun intLe(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xff) or
      ((bytes[offset + 1].toInt() and 0xff) shl 8) or
      ((bytes[offset + 2].toInt() and 0xff) shl 16) or
      ((bytes[offset + 3].toInt() and 0xff) shl 24)

  @Test
  fun wrapsPcmInA16kMonoWavHeader() {
    val pcm = byteArrayOf(1, 2, 3, 4)
    val wav = pcmToWav(pcm)
    assertEquals(48, wav.size)
    assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
    assertEquals(40, intLe(wav, 4))
    assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
    assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
    assertEquals(16, intLe(wav, 16))
    assertEquals(1, intLe(wav, 20) and 0xffff)
    assertEquals(1, intLe(wav, 22) and 0xffff)
    assertEquals(16_000, intLe(wav, 24))
    assertEquals(32_000, intLe(wav, 28))
    assertEquals(2, intLe(wav, 32) and 0xffff)
    assertEquals(16, intLe(wav, 34) and 0xffff)
    assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
    assertEquals(4, intLe(wav, 40))
    assertArrayEquals(pcm, wav.copyOfRange(44, 48))
  }
}
