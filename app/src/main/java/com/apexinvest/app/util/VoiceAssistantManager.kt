package com.apexinvest.app.util

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class SpeechState {
    IDLE, LISTENING, PROCESSING, RESULTS_READY
}

class VoiceAssistantManager(private val context: Context) : RecognitionListener {

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var isTtsReady = false
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _isListening = MutableStateFlow(false)
    val isListening = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking = _isSpeaking.asStateFlow()

    private val _speechState = MutableStateFlow(SpeechState.IDLE)
    val speechState = _speechState.asStateFlow()

    private val _spokenText = MutableStateFlow("")
    val spokenText = _spokenText.asStateFlow()

    init {
        initializeTts()
    }

    private fun initializeTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.US
                isTtsReady = true
                Log.d("VoiceManager", "TTS ready")
            }
        }
    }

    fun startListening() {
        mainHandler.post {
            try {
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    Log.e("VoiceManager", "Speech recognition unavailable")
                    return@post
                }

                if (speechRecognizer == null) {
                    speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                        setRecognitionListener(this@VoiceAssistantManager)
                    }
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
                    
                    // Extreme timeouts for high precision and slower speech
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 15000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 12000L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 6000L)
                }

                speechRecognizer?.startListening(intent)
                _isListening.value = true
                _speechState.value = SpeechState.LISTENING
                _spokenText.value = ""
                Log.d("VoiceManager", "Started listening")
            } catch (e: Exception) {
                Log.e("VoiceManager", "Error starting listening", e)
                _isListening.value = false
                _speechState.value = SpeechState.IDLE
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            try {
                speechRecognizer?.stopListening()
                _speechState.value = SpeechState.PROCESSING
                Log.d("VoiceManager", "Stopped listening, now processing...")
            } catch (e: Exception) {
                Log.e("VoiceManager", "Error stopping listening", e)
                _speechState.value = SpeechState.IDLE
            }
            _isListening.value = false
        }
    }

    fun speak(text: String) {
        if (isTtsReady) {
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, "ai_response")
            }
            tts?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { _isSpeaking.value = true }
                override fun onDone(utteranceId: String?) { _isSpeaking.value = false }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { _isSpeaking.value = false }
            })
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, params, "ai_response")
        }
    }

    fun setVoice(voiceName: String) {
        if (isTtsReady) {
            val voices = tts?.voices ?: return
            val matchedVoice = voices.find { it.name == voiceName }
            if (matchedVoice != null) {
                tts?.voice = matchedVoice
            }
        }
    }

    fun getAvailableVoices(): List<String> {
        return if (isTtsReady) {
            tts?.voices?.map { it.name }?.take(10) ?: emptyList()
        } else emptyList()
    }

    fun stopSpeaking() {
        tts?.stop()
        _isSpeaking.value = false
    }

    fun resetState() {
        _speechState.value = SpeechState.IDLE
        _spokenText.value = ""
    }

    fun destroy() {
        mainHandler.post {
            speechRecognizer?.destroy()
            tts?.shutdown()
        }
    }

    // RecognitionListener
    override fun onReadyForSpeech(params: Bundle?) { Log.d("VoiceManager", "Ready for speech") }
    override fun onBeginningOfSpeech() { 
        Log.d("VoiceManager", "User started speaking")
        _isListening.value = true 
        _speechState.value = SpeechState.LISTENING
    }
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() { 
        Log.d("VoiceManager", "Speech ended physically")
        _isListening.value = false 
        if (_speechState.value == SpeechState.LISTENING) {
            _speechState.value = SpeechState.PROCESSING
        }
    }
    override fun onError(error: Int) {
        val msg = when(error) {
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Busy"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permissions"
            SpeechRecognizer.ERROR_NETWORK -> "Network"
            SpeechRecognizer.ERROR_NO_MATCH -> "No match"
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Timeout"
            else -> "Error $error"
        }
        Log.e("VoiceManager", "onError: $msg")
        _isListening.value = false
        _speechState.value = SpeechState.IDLE
    }

    override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (!matches.isNullOrEmpty()) {
            Log.d("VoiceManager", "Final Results: ${matches[0]}")
            _spokenText.value = matches[0]
            _speechState.value = SpeechState.RESULTS_READY
        } else {
            _speechState.value = SpeechState.IDLE
        }
        _isListening.value = false
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        if (!matches.isNullOrEmpty()) {
            _spokenText.value = matches[0]
        }
    }

    override fun onEvent(eventType: Int, params: Bundle?) {}
}
