package com.example.system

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

class ZyroVoiceEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeWordListening = MutableStateFlow(false)
    val isWakeWordListening: StateFlow<Boolean> = _isWakeWordListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private var onCommandCallback: ((String) -> Unit)? = null
    private var onErrorCallback: ((String) -> Unit)? = null
    private var continuousWakeMode = false

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        if (continuousWakeMode && !_isListening.value) {
                            mainHandler.postDelayed({ startWakeLoopInternal() }, 400L)
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                    }
                })
                ttsReady = true
            }
        }
    }

    fun speak(text: String) {
        if (!ttsReady || text.isBlank()) return
        _isSpeaking.value = true
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "zyro_${System.currentTimeMillis()}")
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun startSingleCommandListening(
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onError("Speech recognition service is not available on this device.")
                return@post
            }
            onCommandCallback = onResult
            onErrorCallback = onError
            continuousWakeMode = false
            _isWakeWordListening.value = false
            startRecognizerInternal(isWakePass = false)
        }
    }

    fun setWakeWordListening(
        enabled: Boolean,
        onCommand: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainHandler.post {
            continuousWakeMode = enabled
            _isWakeWordListening.value = enabled
            onCommandCallback = onCommand
            onErrorCallback = onError
            if (enabled) {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    _isWakeWordListening.value = false
                    continuousWakeMode = false
                    onError("Speech recognition unavailable on this device.")
                    return@post
                }
                startWakeLoopInternal()
            } else {
                stopRecognizerInternal()
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            continuousWakeMode = false
            _isWakeWordListening.value = false
            stopRecognizerInternal()
        }
    }

    private fun startWakeLoopInternal() {
        if (!continuousWakeMode || _isSpeaking.value) return
        startRecognizerInternal(isWakePass = true)
    }

    private fun startRecognizerInternal(isWakePass: Boolean) {
        stopRecognizerInternal()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        speechRecognizer = recognizer

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                _partialTranscript.value = if (isWakePass) "Listening for \"Hey Zyro\"..." else "Listening..."
            }

            override fun onBeginningOfSpeech() {}

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _audioLevel.value = normalized
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _audioLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _audioLevel.value = 0f
                _partialTranscript.value = ""
                if (isWakePass && continuousWakeMode) {
                    mainHandler.postDelayed({ startWakeLoopInternal() }, 900L)
                } else if (!isWakePass) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Tap the orb and speak again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                        else -> "Voice recognition unavailable (code $error)."
                    }
                    onErrorCallback?.invoke(msg)
                }
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _audioLevel.value = 0f
                _partialTranscript.value = ""
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val spoken = matches.firstOrNull().orEmpty().trim()
                if (spoken.isNotBlank()) {
                    if (isWakePass) {
                        val lower = spoken.lowercase(Locale.getDefault())
                        val wakePrefixes = listOf("hey zyro", "hi zyro", "ok zyro", "zyro")
                        val matchedPrefix = wakePrefixes.firstOrNull { lower.contains(it) }
                        if (matchedPrefix != null) {
                            val idx = lower.indexOf(matchedPrefix) + matchedPrefix.length
                            val command = spoken.substring(idx).trim().trimStart(',', ':', '.', ' ')
                            if (command.isNotBlank()) {
                                onCommandCallback?.invoke(command)
                            } else {
                                speak("Yes, I am listening.")
                            }
                        }
                        if (continuousWakeMode && !_isSpeaking.value) {
                            mainHandler.postDelayed({ startWakeLoopInternal() }, 700L)
                        }
                    } else {
                        onCommandCallback?.invoke(spoken)
                    }
                } else if (isWakePass && continuousWakeMode) {
                    mainHandler.postDelayed({ startWakeLoopInternal() }, 700L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _partialTranscript.value = partial
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
        }
        runCatching { recognizer.startListening(intent) }.onFailure {
            _isListening.value = false
            onErrorCallback?.invoke("Could not start microphone listener.")
        }
    }

    private fun stopRecognizerInternal() {
        runCatching {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        _isListening.value = false
        _audioLevel.value = 0f
    }

    fun release() {
        mainHandler.post {
            continuousWakeMode = false
            stopRecognizerInternal()
            tts?.stop()
            tts?.shutdown()
            tts = null
        }
    }
}
