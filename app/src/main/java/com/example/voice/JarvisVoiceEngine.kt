package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.BuildConfig
import com.example.data.JarvisLanguage
import com.example.data.TtsProviderMode
import com.example.data.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.UUID

class JarvisVoiceEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val elevenLabsClient: ElevenLabsClient = ElevenLabsClient()
) {
    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isWakeArmed = MutableStateFlow(false)
    val isWakeArmed: StateFlow<Boolean> = _isWakeArmed.asStateFlow()

    private val _isSynthesizingVoice = MutableStateFlow(false)
    val isSynthesizingVoice: StateFlow<Boolean> = _isSynthesizingVoice.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _activeProviderLabel = MutableStateFlow(computeInitialProviderLabel())
    val activeProviderLabel: StateFlow<String> = _activeProviderLabel.asStateFlow()

    private val _voiceStatusMessage = MutableStateFlow<String?>(null)
    val voiceStatusMessage: StateFlow<String?> = _voiceStatusMessage.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var androidTts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var currentAudioFile: File? = null
    private var speakJob: Job? = null
    private var waveformPulseJob: Job? = null

    private var onRecognizedCommand: ((String) -> Unit)? = null
    private var onSpeechError: ((String) -> Unit)? = null
    private var onSpeechFinished: (() -> Unit)? = null

    init {
        cleanupStaleTempAudio()
        initAndroidTts()
    }

    fun isElevenLabsKeyConfigured(): Boolean =
        ElevenLabsConfig.isApiKeyConfigured(BuildConfig.ELEVENLABS_API_KEY)

    fun clearVoiceStatus() {
        _voiceStatusMessage.value = null
    }

    private fun computeInitialProviderLabel(): String {
        return if (isElevenLabsKeyConfigured()) {
            "ElevenLabs Multilingual v2"
        } else {
            "Android Multilingual TTS (Fallback)"
        }
    }

    private fun cleanupStaleTempAudio() {
        try {
            context.cacheDir.listFiles { file ->
                file.name.startsWith("jarvis_tts_") && file.name.endsWith(".mp3")
            }?.forEach { it.delete() }
        } catch (_: Exception) {
        }
    }

    private fun initAndroidTts() {
        androidTts = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSynthesizingVoice.value = false
                        _isSpeaking.value = true
                        startSpeakingWaveformPulse()
                    }

                    override fun onDone(utteranceId: String?) {
                        stopSpeakingState()
                        onSpeechFinished?.invoke()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        stopSpeakingState()
                    }
                })
            }
        }
    }

    fun startListening(
        language: JarvisLanguage,
        wakeWordMode: Boolean,
        onCommand: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition service is unavailable on this device.")
            return
        }

        stopSpeaking()
        onRecognizedCommand = onCommand
        onSpeechError = onError

        scope.launch(Dispatchers.Main) {
            try {
                destroyRecognizer()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = !wakeWordMode
                        _isWakeArmed.value = wakeWordMode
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
                        if (wakeWordMode && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                            if (_isWakeArmed.value) {
                                scope.launch {
                                    delay(350)
                                    if (_isWakeArmed.value) {
                                        startListening(language, true, onCommand, onError)
                                    }
                                }
                            }
                        } else if (error != SpeechRecognizer.ERROR_CLIENT) {
                            _isWakeArmed.value = false
                            onError(mapSpeechError(error))
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""

                        if (best.isBlank()) {
                            if (wakeWordMode && _isWakeArmed.value) {
                                startListening(language, true, onCommand, onError)
                            }
                            return
                        }

                        if (wakeWordMode) {
                            val stripped = stripWakeWord(best)
                            if (stripped != null) {
                                _isWakeArmed.value = false
                                if (stripped.isNotBlank()) {
                                    onCommand(stripped)
                                } else {
                                    // Wake word alone heard -> switch to active command listening
                                    startListening(language, false, onCommand, onError)
                                }
                            } else if (_isWakeArmed.value) {
                                startListening(language, true, onCommand, onError)
                            }
                        } else {
                            onCommand(best)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        _partialTranscript.value = partial
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val langTag = when (language) {
                    JarvisLanguage.ENGLISH -> "en-US"
                    JarvisLanguage.HINDI -> "hi-IN"
                    JarvisLanguage.MARATHI -> "mr-IN"
                    JarvisLanguage.AUTO -> "en-IN"
                }

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start speech recognizer", e)
                _isListening.value = false
                _isWakeArmed.value = false
                onError(e.localizedMessage ?: "Microphone error")
            }
        }
    }

    fun stopListening() {
        _isListening.value = false
        _isWakeArmed.value = false
        _audioLevel.value = 0f
        _partialTranscript.value = ""
        scope.launch(Dispatchers.Main) {
            destroyRecognizer()
        }
    }

    fun speak(
        text: String,
        languageCode: String,
        voiceId: String,
        providerMode: TtsProviderMode,
        speed: Float,
        volume: Float,
        onComplete: () -> Unit = {}
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            onComplete()
            return
        }
        stopSpeaking()
        onSpeechFinished = onComplete
        _voiceStatusMessage.value = null

        val hasElevenLabsKey = isElevenLabsKeyConfigured()
        val shouldUseElevenLabs = when (providerMode) {
            TtsProviderMode.ELEVENLABS -> hasElevenLabsKey
            TtsProviderMode.AUTO -> hasElevenLabsKey
            TtsProviderMode.ANDROID_TTS -> false
        }

        if (providerMode == TtsProviderMode.ELEVENLABS && !hasElevenLabsKey) {
            _voiceStatusMessage.value = "ELEVENLABS_API_KEY is not configured — using Android multilingual TTS fallback."
        }

        if (shouldUseElevenLabs) {
            speakJob = scope.launch {
                val success = speakWithElevenLabs(
                    text = cleanText,
                    voiceId = voiceId.ifBlank { UserProfile.DEFAULT_VOICE_ID },
                    speed = speed,
                    volume = volume
                )
                if (!success && isActive) {
                    speakWithAndroidTts(cleanText, languageCode, speed, volume)
                }
            }
        } else {
            speakWithAndroidTts(cleanText, languageCode, speed, volume)
        }
    }

    private suspend fun speakWithElevenLabs(
        text: String,
        voiceId: String,
        speed: Float,
        volume: Float
    ): Boolean {
        _isSynthesizingVoice.value = true
        return try {
            val result = withContext(Dispatchers.IO) {
                elevenLabsClient.synthesizeSpeech(
                    text = text,
                    voiceId = voiceId,
                    apiKey = BuildConfig.ELEVENLABS_API_KEY
                )
            }

            when (result) {
                is ElevenLabsSynthesisResult.Failure -> {
                    Log.w(TAG, "ElevenLabs TTS fallback: ${result.userMessage}")
                    _voiceStatusMessage.value = result.userMessage
                    false
                }
                is ElevenLabsSynthesisResult.Success -> {
                    val tempFile = withContext(Dispatchers.IO) {
                        File(context.cacheDir, "jarvis_tts_${System.currentTimeMillis()}.mp3").apply {
                            writeBytes(result.audioBytes)
                        }
                    }

                    withContext(Dispatchers.Main) {
                        currentAudioFile?.delete()
                        currentAudioFile = tempFile
                        _activeProviderLabel.value = "ElevenLabs (${result.voiceId})"
                        _isSynthesizingVoice.value = false
                        _isSpeaking.value = true
                        startSpeakingWaveformPulse()

                        val player = MediaPlayer().apply {
                            setDataSource(tempFile.absolutePath)
                            setVolume(volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f))
                            prepare()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                try {
                                    playbackParams = playbackParams.setSpeed(speed.coerceIn(0.6f, 1.6f))
                                } catch (_: Exception) {
                                }
                            }
                            setOnCompletionListener {
                                tempFile.delete()
                                if (currentAudioFile == tempFile) currentAudioFile = null
                                stopSpeakingState()
                                onSpeechFinished?.invoke()
                            }
                            setOnErrorListener { _, _, _ ->
                                tempFile.delete()
                                if (currentAudioFile == tempFile) currentAudioFile = null
                                stopSpeakingState()
                                _voiceStatusMessage.value = "Audio playback error — switching to Android TTS fallback."
                                true
                            }
                            start()
                        }
                        mediaPlayer = player
                    }
                    true
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs playback preparation error", e)
            _voiceStatusMessage.value = "Audio playback unavailable — using Android multilingual TTS fallback."
            false
        } finally {
            _isSynthesizingVoice.value = false
        }
    }

    private fun speakWithAndroidTts(
        text: String,
        languageCode: String,
        speed: Float,
        volume: Float
    ) {
        scope.launch(Dispatchers.Main) {
            val tts = androidTts
            if (!ttsReady || tts == null) {
                stopSpeakingState()
                _voiceStatusMessage.value = "Device Text-to-Speech engine is unavailable."
                onSpeechFinished?.invoke()
                return@launch
            }
            val locale = when (languageCode) {
                "hi" -> Locale.forLanguageTag("hi-IN")
                "mr" -> Locale.forLanguageTag("mr-IN")
                else -> Locale.US
            }
            val langResult = tts.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                tts.setLanguage(Locale.forLanguageTag("en-IN"))
            }
            tts.setSpeechRate(speed.coerceIn(0.6f, 1.6f))
            _activeProviderLabel.value = "Android TTS (${locale.language.uppercase()})"
            _isSpeaking.value = true
            startSpeakingWaveformPulse()

            val params = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0f, 1f))
            }
            tts.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
        }
    }

    fun stopSpeaking() {
        speakJob?.cancel()
        speakJob = null
        _isSynthesizingVoice.value = false
        try {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        currentAudioFile?.delete()
        currentAudioFile = null
        try {
            androidTts?.stop()
        } catch (_: Exception) {
        }
        stopSpeakingState()
    }

    private fun stopSpeakingState() {
        waveformPulseJob?.cancel()
        waveformPulseJob = null
        _isSynthesizingVoice.value = false
        _isSpeaking.value = false
        _audioLevel.value = 0f
    }

    private fun startSpeakingWaveformPulse() {
        waveformPulseJob?.cancel()
        waveformPulseJob = scope.launch {
            var tick = 0
            while (isActive && _isSpeaking.value) {
                tick++
                val wave = (0.35f + 0.55f * kotlin.math.abs(kotlin.math.sin(tick * 0.45f))).coerceIn(0.15f, 1f)
                _audioLevel.value = wave
                delay(70L)
            }
        }
    }

    private fun destroyRecognizer() {
        try {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    private fun stripWakeWord(transcript: String): String? {
        val lower = transcript.lowercase(Locale.ROOT)
        val wakeVariants = listOf("hey jarvis", "ok jarvis", "jarvis", "हे जार्विस", "जार्विस")
        for (variant in wakeVariants) {
            val idx = lower.indexOf(variant)
            if (idx >= 0) {
                return transcript.substring(idx + variant.length).trim(' ', ',', '.', ':', '!')
            }
        }
        return null
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech network unavailable"
        SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — tap the orb or type your command"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Voice engine busy — try again"
        else -> "Voice recognition interrupted (code $code)"
    }

    fun release() {
        stopSpeaking()
        stopListening()
        androidTts?.shutdown()
        androidTts = null
    }

    private companion object {
        const val TAG = "JarvisVoiceEngine"
    }
}
