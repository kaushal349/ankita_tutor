package com.ankitatutor.android.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class VoiceState(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val partialTranscript: String = "",
    val error: String? = null,
    val speechAvailable: Boolean = true,
)

/**
 * On-device Android Speech-to-Text + Text-to-Speech manager.
 * Zero paid cloud APIs — runs natively via Android's built-in speech services.
 */
class VoiceCoachManager(private val context: Context) {

    private val _state = MutableStateFlow(
        VoiceState(speechAvailable = SpeechRecognizer.isRecognitionAvailable(context)),
    )
    val state: StateFlow<VoiceState> = _state.asStateFlow()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onPartialTranscript: ((String) -> Unit)? = null
    private var onTtsDone: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                selectBestNeuralVoice()
                tts?.setSpeechRate(0.95f)
                tts?.setPitch(1.02f)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit
                    override fun onDone(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = false)
                        onTtsDone?.invoke()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = false)
                        onTtsDone?.invoke()
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        _state.value = _state.value.copy(isSpeaking = false)
                        onTtsDone?.invoke()
                    }
                })
            }
        }
    }

    /**
     * Picks the highest-quality neural Indian voice available on the Android device
     * (preferring Google Speech Services hi-IN / en-IN neural voices for authentic Hinglish).
     */
    fun selectBestNeuralVoice(hinglishMode: Boolean = true) {
        val engine = tts ?: return
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val preferred = voices
            .filter { v ->
                val lang = v.locale.language.lowercase()
                lang == "hi" || lang == "en"
            }
            .sortedByDescending { v ->
                var score = 0
                val lang = v.locale.language.lowercase()
                val country = v.locale.country.uppercase()
                if (hinglishMode && lang == "hi" && country == "IN") score += 45
                else if (lang == "en" && country == "IN") score += 38
                else if (lang == "en" && (country == "US" || country == "GB")) score += 15
                if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) score += 25
                if (v.name.contains("network", ignoreCase = true) || v.name.contains("neural", ignoreCase = true)) score += 20
                if (v.name.contains("hia", ignoreCase = true) || v.name.contains("hid", ignoreCase = true) || v.name.contains("ene", ignoreCase = true)) score += 12
                score
            }
            .firstOrNull()
        if (preferred != null) {
            engine.voice = preferred
        } else {
            engine.language = if (hinglishMode) Locale("hi", "IN") else Locale("en", "IN")
        }
    }

    fun speak(
        text: String,
        hinglishMode: Boolean = true,
        rate: Float = 0.96f,
        onDone: (() -> Unit)? = null,
    ) {
        if (!ttsReady || text.isBlank()) {
            onDone?.invoke()
            return
        }
        onTtsDone = onDone
        selectBestNeuralVoice(hinglishMode)
        tts?.setSpeechRate(rate.coerceIn(0.75f, 1.5f))
        val clean = com.ankitatutor.android.data.ai.AiTutorClient.normalizeForSpeech(text)
        _state.value = _state.value.copy(isSpeaking = true)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "prepboard_tts_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        onTtsDone = null
        tts?.stop()
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun startListening(
        onPartial: ((String) -> Unit)? = null,
        onResult: (String) -> Unit,
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _state.value = _state.value.copy(
                speechAvailable = false,
                error = "On-device speech recognition is not available on this device.",
            )
            return
        }
        stopSpeaking()
        stopListening()
        onFinalTranscript = onResult
        onPartialTranscript = onPartial

        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = _state.value.copy(isListening = true, error = null, partialTranscript = "")
            }

            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isListening = false)
            }

            override fun onError(error: Int) {
                val msg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Microphone audio error."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required for voice practice."
                    SpeechRecognizer.ERROR_NO_MATCH -> "Couldn't hear speech clearly — tap mic and try again."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Listening timed out — tap mic to speak again."
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                        "Speech service network error — check connection or offline speech pack."
                    else -> "Voice input stopped (code $error)."
                }
                _state.value = _state.value.copy(isListening = false, error = msg)
            }

            override fun onResults(results: Bundle?) {
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _state.value = _state.value.copy(isListening = false, partialTranscript = "")
                if (best.isNotBlank()) {
                    onFinalTranscript?.invoke(best)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                _state.value = _state.value.copy(partialTranscript = partial)
                if (partial.isNotBlank()) {
                    onPartialTranscript?.invoke(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        recognizer.startListening(intent)
    }

    fun stopListening() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _state.value = _state.value.copy(isListening = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun release() {
        stopListening()
        stopSpeaking()
        runCatching { tts?.shutdown() }
        tts = null
    }
}
