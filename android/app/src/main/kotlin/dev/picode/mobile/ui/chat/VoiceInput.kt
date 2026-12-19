package dev.picode.mobile.ui.chat

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dev.picode.mobile.chat.VoiceActivityGate
import dev.picode.mobile.chat.pcm16Rms
import dev.picode.mobile.chat.pcmToWav
import java.io.ByteArrayOutputStream
import kotlin.concurrent.thread

/**
 * Records the prompt with AudioRecord and stops by itself after a short pause once speech was heard
 * (or after a few seconds of silence). The WAV goes to the PC bridge, where the transcription model
 * runs (whisper/OpenAI/Deepgram), so any language gets model punctuation.
 */
class VoiceInput(
  private val context: Context,
  private val onListening: (Boolean) -> Unit,
  /** `final` false = interim sketch while speaking; true = the finished clip to keep. */
  private val onAudio: (ByteArray, Boolean) -> Unit,
  private val onNotice: (String?) -> Unit,
) {
  private val main = Handler(Looper.getMainLooper())
  @Volatile private var active = false
  @Volatile private var stopping = false
  private var record: AudioRecord? = null
  private var worker: Thread? = null

  fun toggle() {
    if (active) stop() else start()
  }

  @SuppressLint("MissingPermission") // the screen checks RECORD_AUDIO before calling in
  private fun start() {
    if (active) return
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)) {
      onNotice(NOT_AVAILABLE)
      return
    }
    val minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    if (minBuffer <= 0) {
      onNotice(NOT_AVAILABLE)
      return
    }
    val recorder =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          maxOf(minBuffer, CHUNK_BYTES * 4),
        )
      } catch (_: Exception) {
        onNotice(FAILED)
        return
      }
    if (recorder.state != AudioRecord.STATE_INITIALIZED) {
      recorder.release()
      onNotice(FAILED)
      return
    }
    try {
      recorder.startRecording()
    } catch (_: Exception) {
      recorder.release()
      onNotice(FAILED)
      return
    }
    record = recorder
    active = true
    stopping = false
    onNotice(null)
    onListening(true)
    worker =
      thread(name = "picode-voice") {
        val pcm = ByteArrayOutputStream()
        val buffer = ByteArray(CHUNK_BYTES)
        val gate = VoiceActivityGate()
        val startedAt = SystemClock.elapsedRealtime()
        var firstVoiceStart = -1
        var lastVoiceBytes = 0
        var lastInterimAt = -INTERIM_INTERVAL_MS
        try {
          while (!stopping) {
            val read = recorder.read(buffer, 0, buffer.size)
            if (read > 0) {
              val chunkStart = pcm.size()
              pcm.write(buffer, 0, read)
              val elapsed = SystemClock.elapsedRealtime() - startedAt
              if (gate.evaluate(pcm16Rms(buffer, read), elapsed)) stopping = true
              if (gate.isSpeech) {
                if (firstVoiceStart < 0) firstVoiceStart = maxOf(0, chunkStart - PREROLL_BYTES)
                lastVoiceBytes = pcm.size()
              }
              if (pcm.size() >= MAX_PCM_BYTES) stopping = true
              // While speaking, a small WAV snapshot goes out now and then so the draft fills live.
              if (!stopping && gate.heardSpeech && firstVoiceStart >= 0 && pcm.size() >= MIN_INTERIM_BYTES && elapsed - lastInterimAt >= INTERIM_INTERVAL_MS) {
                lastInterimAt = elapsed
                val snapshot = pcmToWav(pcm.toByteArray().copyOfRange(firstVoiceStart, pcm.size()))
                main.post {
                  if (record === recorder) onAudio(snapshot, false)
                }
              }
            } else if (read < 0) {
              break
            }
          }
        } catch (_: Exception) {
          // Device took the microphone away; what was recorded so far is still sent.
        } finally {
          try {
            recorder.stop()
          } catch (_: Exception) {
          }
          recorder.release()
        }
        val raw = pcm.toByteArray()
        // Keep the spoken part (with a little lead-in and tail) so silence never reaches the model.
        val bytes =
          if (gate.heardSpeech && firstVoiceStart >= 0 && lastVoiceBytes > 0) {
            val end = minOf(raw.size, lastVoiceBytes + TAIL_BYTES)
            if (end > firstVoiceStart) raw.copyOfRange(firstVoiceStart, end) else raw
          } else {
            raw
          }
        main.post {
          if (record !== recorder) return@post // destroyed while recording
          record = null
          worker = null
          active = false
          onListening(false)
          if (!gate.heardSpeech || bytes.isEmpty()) onNotice(FAILED) else onAudio(pcmToWav(bytes), true)
        }
      }
  }

  fun stop() {
    if (!active) return
    stopping = true
  }

  fun destroy() {
    stopping = true
    try {
      record?.stop()
    } catch (_: Exception) {
    }
    record?.release()
    record = null
    active = false
  }

  companion object {
    const val NOT_AVAILABLE = "Voice input is not available on this device."
    const val PERMISSION_DENIED = "Allow microphone access to use voice input."
    const val FAILED = "Voice input could not listen. Try again."
    private const val SAMPLE_RATE = 16_000
    /** One 100 ms chunk of 16 kHz mono PCM16, short enough to end the recording promptly. */
    private const val CHUNK_BYTES = SAMPLE_RATE / 10 * 2
    /** 300 ms after the last voiced chunk: enough context without sending the whole pause. */
    private const val TAIL_BYTES = SAMPLE_RATE * 2 * 3 / 10
    /** 150 ms before the first voiced chunk so the first syllable is not clipped. */
    private const val PREROLL_BYTES = SAMPLE_RATE * 2 * 15 / 100
    /** Live draft sketches: at most one every 600 ms, once half a second of speech exists. */
    private const val INTERIM_INTERVAL_MS = 600L
    private const val MIN_INTERIM_BYTES = SAMPLE_RATE * 2 / 2
    /** 60 s of 16 kHz mono PCM16 (~1.9 MB): inside the bridge's voice frame budget. */
    private const val MAX_PCM_BYTES = SAMPLE_RATE * 2 * 60
  }
}
