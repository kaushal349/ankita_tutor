package com.ankitatutor.android.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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

private data class PendingSpeech(
    val text: String,
    val hinglishMode: Boolean,
    val rate: Float,
    val onDone: (() -> Unit)?,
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

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeUtteranceId: String? = null
    private var activeBaseId: String? = null
    private var pendingSpeech: PendingSpeech? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var onFinalTranscript: ((String) -> Unit)? = null
    private var onPartialTranscript: ((String) -> Unit)? = null
    private var onMicError: ((String) -> Unit)? = null
    private var onMicEnded: (() -> Unit)? = null
    private var onTtsDone: (() -> Unit)? = null
    private var utteranceCounter = 0L

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    selectBestNeuralVoice(hinglishMode = true)
                    tts?.setSpeechRate(0.95f)
                    tts?.setPitch(1.02f)
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (utteranceId == null || utteranceId != activeUtteranceId) return@post
                                _state.value = _state.value.copy(isSpeaking = false)
                                activeUtteranceId = null
                                activeBaseId = null
                                val cb = onTtsDone
                                onTtsDone = null
                                cb?.invoke()
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            mainHandler.post {
                                val base = activeBaseId
                                val matches = utteranceId == null || utteranceId == activeUtteranceId ||
                                    (base != null && utteranceId.startsWith("${base}_"))
                                if (!matches) return@post
                                _state.value = _state.value.copy(isSpeaking = false)
                                activeUtteranceId = null
                                activeBaseId = null
                                val cb = onTtsDone
                                onTtsDone = null
                                cb?.invoke()
                            }
                        }
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            mainHandler.post {
                                val base = activeBaseId
                                val matches = utteranceId == null || utteranceId == activeUtteranceId ||
                                    (base != null && utteranceId.startsWith("${base}_"))
                                if (!matches) return@post
                                _state.value = _state.value.copy(isSpeaking = false)
                                activeUtteranceId = null
                                activeBaseId = null
                                val cb = onTtsDone
                                onTtsDone = null
                                cb?.invoke()
                            }
                        }
                    })
                    pendingSpeech?.let { pending ->
                        pendingSpeech = null
                        speak(pending.text, pending.hinglishMode, pending.rate, pending.onDone)
                    }
                } else {
                    val cb = pendingSpeech?.onDone
                    pendingSpeech = null
                    cb?.invoke()
                }
            }
        }
    }

    /**
     * Picks the highest-quality local/neural voice available on the Android device.
     * - When text contains Devanagari (authentic Hindi/Hinglish), selects hi-IN neural local voice.
     * - When text is pure Latin/English (or hinglishMode == false), selects en-IN neural local voice
     *   so hi-IN NEVER butchers Romanized/English text!
     */
    fun selectBestNeuralVoice(hinglishMode: Boolean = true, textSample: String = "") {
        val engine = tts ?: return
        val hasDevanagari = textSample.any { it in '\u0900'..'\u097F' }
        val preferHindi = hinglishMode && hasDevanagari
        val voices = runCatching { engine.voices }.getOrNull().orEmpty()
        val preferred = voices
            .filter { v ->
                val lang = v.locale.language.lowercase()
                if (preferHindi) (lang == "hi" || lang == "en") else (lang == "en")
            }
            .sortedByDescending { v ->
                var score = 0
                val lang = v.locale.language.lowercase()
                val country = v.locale.country.uppercase()
                if (preferHindi && lang == "hi" && country == "IN") score += 60
                else if (lang == "en" && country == "IN") score += 45
                else if (lang == "en" && (country == "US" || country == "GB")) score += 22
                if (v.quality >= android.speech.tts.Voice.QUALITY_HIGH) score += 25
                if (!v.isNetworkConnectionRequired) score += 18
                if (v.name.contains("neural", ignoreCase = true) || v.name.contains("local", ignoreCase = true)) score += 12
                if (preferHindi && (v.name.contains("hia", ignoreCase = true) || v.name.contains("hid", ignoreCase = true))) score += 10
                if (!preferHindi && (v.name.contains("ene", ignoreCase = true) || v.name.contains("enc", ignoreCase = true) || v.name.contains("en-in", ignoreCase = true))) score += 12
                score
            }
            .firstOrNull()
        if (preferred != null) {
            runCatching { engine.voice = preferred }
        } else {
            runCatching {
                engine.language = if (preferHindi) Locale("hi", "IN") else Locale("en", "IN")
            }
        }
    }

    private fun chunkText(clean: String, maxLen: Int): List<String> {
        if (clean.length <= maxLen) return listOf(clean)
        val chunks = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > maxLen) {
            var cut = remaining.lastIndexOf(". ", maxLen)
            if (cut < maxLen / 2) cut = remaining.lastIndexOf(' ', maxLen)
            if (cut <= 0) cut = maxLen
            chunks.add(remaining.substring(0, cut).trim())
            remaining = remaining.substring(cut).trim()
        }
        if (remaining.isNotEmpty()) chunks.add(remaining)
        return chunks
    }

    fun speak(
        text: String,
        hinglishMode: Boolean = true,
        rate: Float = 0.96f,
        onDone: (() -> Unit)? = null,
    ) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        if (!ttsReady) {
            // Queue once while TTS engine warms up so cold-start Whiteboard slides never fast-forward!
            pendingSpeech = PendingSpeech(text, hinglishMode, rate, onDone)
            return
        }
        pendingSpeech = null
        val engine = tts ?: run {
            onDone?.invoke()
            return
        }
        onTtsDone = onDone
        val clean = com.ankitatutor.android.data.ai.AiTutorClient.normalizeForSpeech(text)
        selectBestNeuralVoice(hinglishMode, clean)
        engine.setSpeechRate(rate.coerceIn(0.75f, 1.5f))
        if (clean.isBlank()) {
            val cb = onTtsDone
            onTtsDone = null
            mainHandler.post { cb?.invoke() }
            return
        }
        val maxLen = runCatching { TextToSpeech.getMaxSpeechInputLength() }.getOrDefault(3500).coerceAtMost(3500)
        val chunks = chunkText(clean, maxLen)
        val baseId = "prepboard_tts_${++utteranceCounter}_${System.currentTimeMillis()}"
        activeBaseId = baseId
        activeUtteranceId = "${baseId}_${chunks.lastIndex}"
        _state.value = _state.value.copy(isSpeaking = true)
        var speakFailed = false
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val rc = engine.speak(chunk, mode, null, "${baseId}_$idx")
            if (rc == TextToSpeech.ERROR) speakFailed = true
        }
        if (speakFailed) {
            _state.value = _state.value.copy(isSpeaking = false)
            activeUtteranceId = null
            activeBaseId = null
            val cb = onTtsDone
            onTtsDone = null
            mainHandler.post { cb?.invoke() }
        }
    }

    fun stopSpeaking() {
        pendingSpeech = null
        activeUtteranceId = null
        activeBaseId = null
        onTtsDone = null
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(isSpeaking = false)
    }

    fun startListening(
        onPartial: ((String) -> Unit)? = null,
        onError: ((String) -> Unit)? = null,
        onEnded: (() -> Unit)? = null,
        onResult: (String) -> Unit,
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            val msg = "On-device speech recognition is not available on this device."
            _state.value = _state.value.copy(speechAvailable = false, error = msg)
            onError?.invoke(msg)
            onEnded?.invoke()
            return
        }
        stopSpeaking()
        stopListening()
        onFinalTranscript = onResult
        onPartialTranscript = onPartial
        onMicError = onError
        onMicEnded = onEnded

        val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (recognizer == null) {
            val msg = "Could not start speech recognizer on this device."
            _state.value = _state.value.copy(isListening = false, error = msg)
            onError?.invoke(msg)
            onEnded?.invoke()
            return
        }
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
                val errCb = onMicError
                val endCb = onMicEnded
                cleanupRecognizer()
                errCb?.invoke(msg)
                endCb?.invoke()
            }

            override fun onResults(results: Bundle?) {
                val best = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _state.value = _state.value.copy(isListening = false, partialTranscript = "")
                val resCb = onFinalTranscript
                val endCb = onMicEnded
                cleanupRecognizer()
                if (best.isNotBlank()) {
                    resCb?.invoke(best)
                } else {
                    endCb?.invoke()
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
        val started = runCatching { recognizer.startListening(intent) }
        if (started.isFailure) {
            val msg = "Microphone unavailable on this device."
            _state.value = _state.value.copy(isListening = false, error = msg)
            cleanupRecognizer()
            onError?.invoke(msg)
            onEnded?.invoke()
        }
    }

    private fun cleanupRecognizer() {
        runCatching { speechRecognizer?.destroy() }
        speechRecognizer = null
        onFinalTranscript = null
        onPartialTranscript = null
        onMicError = null
        onMicEnded = null
    }

    /**
     * Gracefully finishes current speech recognition so onResults() delivers the final words.
     */
    fun finishListening() {
        runCatching { speechRecognizer?.stopListening() }
        _state.value = _state.value.copy(isListening = false)
    }

    /**
     * Immediately aborts & releases the recognizer (used on pause / screen switch / teardown).
     */
    fun stopListening() {
        runCatching { speechRecognizer?.cancel() }
        cleanupRecognizer()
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
