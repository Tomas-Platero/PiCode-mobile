package dev.picode.mobile.ui.chat

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import dev.picode.mobile.chat.mergeVoiceDraft
import java.util.Locale

/** Wraps the system speech recognizer: partial and final results update the draft, never send it. */
class VoiceInput(
  context: Context,
  private val onText: (String) -> Unit,
  private val onListening: (Boolean) -> Unit,
  private val onNotice: (String?) -> Unit,
) : RecognitionListener {
  private val recognizer: SpeechRecognizer? =
    if (SpeechRecognizer.isRecognitionAvailable(context)) SpeechRecognizer.createSpeechRecognizer(context) else null
  private var active = false
  private var base = ""

  init {
    recognizer?.setRecognitionListener(this)
  }

  fun toggle(currentDraft: String) {
    if (active) {
      stop()
      return
    }
    val speech = recognizer ?: run {
      onNotice(NOT_AVAILABLE)
      return
    }
    base = currentDraft.trimEnd()
    onNotice(null)
    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    }
    try {
      speech.startListening(intent)
      active = true
      onListening(true)
    } catch (_: Exception) {
      active = false
      onListening(false)
      onNotice(FAILED)
    }
  }

  fun stop() {
    if (!active) return
    active = false
    recognizer?.stopListening()
    onListening(false)
  }

  fun destroy() {
    active = false
    recognizer?.destroy()
  }

  override fun onReadyForSpeech(params: Bundle?) = Unit
  override fun onBeginningOfSpeech() = Unit
  override fun onRmsChanged(rmsdB: Float) = Unit
  override fun onBufferReceived(buffer: ByteArray?) = Unit
  override fun onEndOfSpeech() = Unit
  override fun onEvent(eventType: Int, params: Bundle?) = Unit

  override fun onPartialResults(partialResults: Bundle?) {
    val spoken = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() } ?: return
    onText(mergeVoiceDraft(base, spoken))
  }

  override fun onResults(results: Bundle?) {
    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.takeIf { it.isNotBlank() }
    if (spoken != null) onText(mergeVoiceDraft(base, spoken))
    active = false
    onListening(false)
  }

  override fun onError(error: Int) {
    active = false
    onListening(false)
    when (error) {
      SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit
      SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> onNotice(PERMISSION_DENIED)
      else -> onNotice(FAILED)
    }
  }

  companion object {
    const val NOT_AVAILABLE = "Voice input is not available on this device."
    const val PERMISSION_DENIED = "Allow microphone access to use voice input."
    const val FAILED = "Voice input could not listen. Try again."
  }
}
