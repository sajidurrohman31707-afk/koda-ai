package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OrbState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
}

class VoiceAssistantManager(
    private val context: Context,
    private val onResult: (String) -> Unit,
    private val onErrorMessage: (String) -> Unit,
) {
    private var speechRecognizer: SpeechRecognizer? = null

    private val _orbState = MutableStateFlow(OrbState.IDLE)
    val orbState: StateFlow<OrbState> = _orbState.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    fun isSpeechAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening(languageMode: String) {
        if (!isSpeechAvailable()) {
            _orbState.value = OrbState.IDLE
            onErrorMessage("On-device speech engine is unavailable here. Type any command below!")
            return
        }
        stopSpeaking()
        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(listener)
                }
            }
            val localeTag = when (languageMode) {
                "HI" -> "hi-IN"
                "EN" -> "en-US"
                else -> "en-IN"
            }
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _partialTranscript.value = ""
            _orbState.value = OrbState.LISTENING
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _orbState.value = OrbState.IDLE
            onErrorMessage("Could not start microphone: ${e.message ?: "error"}")
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _audioLevel.value = 0f
        if (_orbState.value == OrbState.LISTENING) {
            _orbState.value = OrbState.IDLE
        }
    }

    fun setProcessing(processing: Boolean) {
        if (processing) {
            _orbState.value = OrbState.PROCESSING
        } else if (_orbState.value == OrbState.PROCESSING) {
            _orbState.value = OrbState.IDLE
        }
    }

    fun setSpeaking(speaking: Boolean) {
        if (speaking) {
            _orbState.value = OrbState.SPEAKING
        } else if (_orbState.value == OrbState.SPEAKING) {
            _orbState.value = OrbState.IDLE
        }
    }

    fun stopSpeaking() {
        if (_orbState.value == OrbState.SPEAKING) {
            _orbState.value = OrbState.IDLE
        }
    }

    fun release() {
        try {
            speechRecognizer?.destroy()
            speechRecognizer = null
        } catch (_: Exception) {
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _orbState.value = OrbState.LISTENING
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _audioLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            _audioLevel.value = 0f
            _orbState.value = OrbState.PROCESSING
        }

        override fun onError(error: Int) {
            _audioLevel.value = 0f
            _orbState.value = OrbState.IDLE
            val msg = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try again or type a command."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission is needed for voice commands."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                    "Offline speech pack not installed. Type your command — works 100% offline!"
                else -> "Voice input paused (code $error). You can type any command below."
            }
            onErrorMessage(msg)
        }

        override fun onResults(results: Bundle?) {
            _audioLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull().orEmpty().trim()
            _partialTranscript.value = ""
            if (text.isNotEmpty()) {
                _orbState.value = OrbState.PROCESSING
                onResult(text)
            } else {
                _orbState.value = OrbState.IDLE
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            _partialTranscript.value = matches?.firstOrNull().orEmpty()
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
