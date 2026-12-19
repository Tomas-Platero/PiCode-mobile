package dev.picode.mobile.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceActivityTest {
  @Test
  fun rmsMeasuresSixteenBitPcm() {
    assertEquals(0f, pcm16Rms(ByteArray(8), 8), 0.01f)
    val pcm = ByteArray(4) // two samples of 1000
    for (i in pcm.indices step 2) {
      pcm[i] = (1000 and 0xff).toByte()
      pcm[i + 1] = (1000 shr 8).toByte()
    }
    assertEquals(1000f, pcm16Rms(pcm, 4), 0.5f)
  }

  @Test
  fun silenceWithoutSpeechGivesUpAfterTheWait() {
    val gate = VoiceActivityGate()
    assertFalse(gate.evaluate(50f, 0))
    assertFalse(gate.evaluate(50f, 400))
    assertFalse(gate.evaluate(50f, 7_900))
    assertTrue(gate.evaluate(50f, 8_000))
    assertFalse(gate.heardSpeech)
  }

  @Test
  fun speechThenAPauseStopsTheRecording() {
    val gate = VoiceActivityGate()
    gate.evaluate(50f, 0)
    assertFalse(gate.evaluate(2_500f, 400))
    assertTrue(gate.heardSpeech)
    assertFalse(gate.evaluate(60f, 1_500)) // short mid-sentence pause
    assertFalse(gate.evaluate(2_000f, 1_600))
    assertFalse(gate.evaluate(60f, 2_500))
    assertTrue(gate.evaluate(60f, 3_000)) // 1.4 s since the last speech
  }

  @Test
  fun speakingWithoutPausingStopsAtTheMaximum() {
    val gate = VoiceActivityGate()
    var stopAt = -1L
    for (time in 0L..61_000L step 100L) {
      if (gate.evaluate(2_500f, time)) {
        stopAt = time
        break
      }
    }
    assertEquals(60_000L, stopAt)
  }

  @Test
  fun speechRightFromTheStartStillRegistersAfterCalibration() {
    val gate = VoiceActivityGate()
    assertFalse(gate.evaluate(2_500f, 0))
    assertFalse(gate.evaluate(2_500f, 100))
    assertFalse(gate.evaluate(2_500f, 200))
    assertFalse(gate.evaluate(2_500f, 300))
    assertTrue(gate.heardSpeech)
    assertTrue(gate.evaluate(50f, 1_700))
  }
}
