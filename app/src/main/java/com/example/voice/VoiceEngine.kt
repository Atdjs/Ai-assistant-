package com.example.voice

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
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

class VoiceEngine(private val context: Context) {
    companion object {
        private const val TAG = "VoiceEngine"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }
                    })
                } else {
                    Log.e(TAG, "TTS initialization failed with status: $status")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "TTS init exception", e)
        }
    }

    fun startListening(
        preferredLanguage: String = "Auto",
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onError("Speech recognition service is not available on this device.")
                return@post
            }
            stopSpeaking()
            destroyRecognizer()

            val recognizer = try {
                SpeechRecognizer.createSpeechRecognizer(context)
            } catch (e: Exception) {
                Log.e(TAG, "createSpeechRecognizer failed", e)
                onError("Speech recognition could not be initialized on this device.")
                return@post
            }
            speechRecognizer = recognizer

            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _isListening.value = true
                    _partialTranscript.value = ""
                }

                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _isListening.value = false
                }

                override fun onError(error: Int) {
                    _isListening.value = false
                    _partialTranscript.value = ""
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is required."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Speech recognition network error."
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Please try speaking again."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Microphone is busy. Try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                        else -> "Voice capture failed (code $error)."
                    }
                    onError(msg)
                }

                override fun onResults(results: Bundle?) {
                    _isListening.value = false
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull()?.trim().orEmpty()
                    _partialTranscript.value = ""
                    if (best.isNotEmpty()) {
                        onResult(best)
                    } else {
                        onError("No speech recognized.")
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _partialTranscript.value = partial
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val localeTag = when (preferredLanguage) {
                "Hindi" -> "hi-IN"
                "English" -> "en-IN"
                "Hinglish" -> "en-IN"
                else -> "en-IN"
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            try {
                recognizer.startListening(intent)
            } catch (e: Exception) {
                _isListening.value = false
                Log.e(TAG, "Failed to start listening", e)
                onError(e.localizedMessage ?: "Failed to start speech recognizer.")
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _partialTranscript.value = ""
        }
    }

    fun speak(text: String, preferredLanguage: String = "Auto") {
        val cleanText = text.trim()
        if (!ttsReady || cleanText.isEmpty()) return

        mainHandler.post {
            try {
                val engine = tts ?: return@post
                val locale = detectSpeechLocale(cleanText, preferredLanguage)
                val availability = engine.isLanguageAvailable(locale)
                if (availability >= TextToSpeech.LANG_AVAILABLE) {
                    engine.language = locale
                } else {
                    engine.language = Locale.US
                }
                engine.setSpeechRate(1.02f)
                val utteranceId = "jarvis_${System.currentTimeMillis()}"
                engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
            } catch (e: Exception) {
                Log.e(TAG, "TTS speak failed", e)
                _isSpeaking.value = false
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            try {
                tts?.stop()
            } catch (_: Exception) {
            }
            _isSpeaking.value = false
        }
    }

    fun stopAll() {
        stopListening()
        stopSpeaking()
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun detectSpeechLocale(text: String, preferredLanguage: String): Locale {
        // Check for Devanagari characters (Hindi script)
        val hasDevanagari = text.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari || preferredLanguage == "Hindi") {
            return Locale.forLanguageTag("hi-IN")
        }
        // Check for common Hinglish tokens when Auto or Hinglish
        val lower = text.lowercase()
        val hinglishHints = listOf("hai", "haan", "nahi", "kar", "karo", "batao", "mera", "kya", "theek", "acha")
        if (preferredLanguage == "Hinglish" || hinglishHints.any { Regex("\\b$it\\b").containsMatchIn(lower) }) {
            return Locale.forLanguageTag("en-IN")
        }
        return Locale.forLanguageTag("en-IN")
    }

    fun release() {
        mainHandler.post {
            destroyRecognizer()
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
}
