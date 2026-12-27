package com.example.data

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

private const val TAG = "VoiceCallEngine"

data class VoiceOption(
    val id: String,
    val label: String,
    val localeTag: String
)

class VoiceCallEngine(
    private val context: Context,
    private val onUserSpeechFinal: (String) -> Unit,
    private val onAgentSpeechComplete: (AgentRole) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var recognizer: SpeechRecognizer? = null
    private var currentSettings: StudioSettings = StudioSettings()
    private var callActive = false
    private var micMutedByUser = false
    private var isAgentSpeaking = false
    private var activeSpeakerRole: AgentRole? = null

    private var savedNotifVolume: Int? = null
    private var savedSystemVolume: Int? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _speakingWordIndex = MutableStateFlow(0)
    val speakingWordIndex: StateFlow<Int> = _speakingWordIndex.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private var installedVoiceMap: Map<String, Voice> = emptyMap()
    private var currentSpokenText: String = ""
    private var fallbackHighlightRunnable: Runnable? = null

    init {
        initTts()
    }

    private fun initTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                setupTtsListener()
                refreshAvailableVoices()
            } else {
                Log.w(TAG, "TTS initialization failed with status=$status")
            }
        }
    }

    private fun refreshAvailableVoices() {
        val engine = tts ?: return
        val allVoices = try { engine.voices.orEmpty() } catch (_: Exception) { emptySet() }
        val preferred = allVoices.filter { v ->
            val lang = v.locale.language.lowercase()
            lang == "hi" || lang == "ur" || lang == "en"
        }.sortedWith(
            compareByDescending<Voice> { it.locale.language == "hi" }
                .thenByDescending { it.locale.country == "IN" }
                .thenByDescending { it.locale.language == "ur" }
                .thenByDescending { it.quality }
                .thenBy { it.name }
        )
        installedVoiceMap = preferred.associateBy { it.name }
        val options = buildList {
            add(VoiceOption("auto", "Auto Hindi / Creator Match", "hi-IN"))
            preferred.take(24).forEachIndexed { idx, voice ->
                val langLabel = when {
                    voice.locale.language == "hi" -> "Hindi"
                    voice.locale.language == "ur" -> "Urdu"
                    voice.locale.country == "IN" -> "Indian EN"
                    else -> voice.locale.displayLanguage
                }
                val netLabel = if (voice.isNetworkConnectionRequired) "HD" else "Fast"
                add(VoiceOption(voice.name, "$langLabel Voice ${idx + 1} ($netLabel)", voice.locale.toLanguageTag()))
            }
        }
        _availableVoices.value = options
    }

    private fun setupTtsListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                isAgentSpeaking = true
                _audioLevel.value = 0.8f
                _speakingWordIndex.value = 0
                startFallbackWordTicker(currentSpokenText)
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (currentSpokenText.isNotEmpty() && start in 0..currentSpokenText.length) {
                    val wordIdx = currentSpokenText.substring(0, start)
                        .trim()
                        .split(Regex("\\s+"))
                        .filter { it.isNotBlank() }
                        .size
                    _speakingWordIndex.value = wordIdx
                }
            }

            override fun onDone(utteranceId: String?) {
                stopFallbackWordTicker()
                val doneRole = activeSpeakerRole
                isAgentSpeaking = false
                _audioLevel.value = 0f
                mainHandler.post {
                    if (doneRole != null) onAgentSpeechComplete(doneRole)
                    if (callActive && !micMutedByUser && currentSettings.continuousCall) {
                        scheduleMicRestart(180L)
                    }
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                onDone(utteranceId)
            }
        })
    }

    private fun startFallbackWordTicker(text: String) {
        stopFallbackWordTicker()
        val words = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return
        var idx = 0
        val runnable = object : Runnable {
            override fun run() {
                if (!isAgentSpeaking || idx >= words.size) return
                _speakingWordIndex.value = idx
                _audioLevel.value = if (idx % 2 == 0) 0.9f else 0.45f
                idx++
                mainHandler.postDelayed(this, 260L)
            }
        }
        fallbackHighlightRunnable = runnable
        mainHandler.postDelayed(runnable, 260L)
    }

    private fun stopFallbackWordTicker() {
        fallbackHighlightRunnable?.let { mainHandler.removeCallbacks(it) }
        fallbackHighlightRunnable = null
    }

    fun updateSettings(settings: StudioSettings) {
        currentSettings = settings
    }

    fun startCallLoop() {
        callActive = true
        if (!micMutedByUser && !isAgentSpeaking) {
            scheduleMicRestart(120L)
        }
    }

    fun stopCallLoop() {
        callActive = false
        _isListening.value = false
        _audioLevel.value = 0f
        _partialTranscript.value = ""
        stopFallbackWordTicker()
        mainHandler.post {
            try {
                tts?.stop()
                recognizer?.cancel()
                recognizer?.destroy()
            } catch (_: Exception) {}
            recognizer = null
            isAgentSpeaking = false
            restoreBeepStreams()
        }
    }

    fun setMicMuted(muted: Boolean) {
        micMutedByUser = muted
        mainHandler.post {
            if (muted) {
                try { recognizer?.cancel() } catch (_: Exception) {}
                _isListening.value = false
                _partialTranscript.value = ""
                _audioLevel.value = 0f
            } else if (callActive && !isAgentSpeaking) {
                scheduleMicRestart(80L)
            }
        }
    }

    fun speakAsAgent(role: AgentRole, text: String, testOnly: Boolean = false) {
        mainHandler.post {
            if (!ttsReady) {
                if (!testOnly) onAgentSpeechComplete(role)
                return@post
            }
            // Pause mic while AI talks so it never hears itself
            if (!testOnly) {
                try { recognizer?.cancel() } catch (_: Exception) {}
                _isListening.value = false
            }

            activeSpeakerRole = role
            currentSpokenText = text
            isAgentSpeaking = true

            val engine = tts ?: return@post
            val voiceId = currentSettings.voiceFor(role)
            val chosenVoice = if (voiceId != "auto") installedVoiceMap[voiceId] else null
            if (chosenVoice != null) {
                engine.voice = chosenVoice
            } else {
                val langStyle = LanguageStyle.fromRaw(currentSettings.languageStyle)
                val locale = when (langStyle) {
                    LanguageStyle.ENGLISH_PRO -> Locale("en", "IN")
                    LanguageStyle.URDU_MIX -> Locale("hi", "IN")
                    else -> Locale("hi", "IN")
                }
                val res = engine.setLanguage(locale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    engine.setLanguage(Locale("en", "US"))
                }
            }
            engine.setPitch(currentSettings.pitchFor(role))
            engine.setSpeechRate(currentSettings.rateFor(role))

            val params = Bundle()
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "crew_${role.name}_${System.currentTimeMillis()}")
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            stopFallbackWordTicker()
            try { tts?.stop() } catch (_: Exception) {}
            isAgentSpeaking = false
            _audioLevel.value = 0f
        }
    }

    private fun scheduleMicRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartMicRunnable)
        mainHandler.postDelayed(restartMicRunnable, delayMs)
    }

    private val restartMicRunnable = Runnable {
        if (!callActive || micMutedByUser || isAgentSpeaking) return@Runnable
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Log.w(TAG, "SpeechRecognizer not available on this device.")
            return@Runnable
        }
        startListeningInternal()
    }

    private fun muteBeepStreamsBriefly() {
        if (!currentSettings.silentMicRestart) return
        try {
            if (savedNotifVolume == null) {
                savedNotifVolume = audioManager.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
                audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            }
            if (savedSystemVolume == null) {
                savedSystemVolume = audioManager.getStreamVolume(AudioManager.STREAM_SYSTEM)
                audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, 0, 0)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Cannot mute system beep stream (DND restricted): ${e.message}")
        } catch (_: Exception) {}
    }

    private fun restoreBeepStreams() {
        try {
            savedNotifVolume?.let { audioManager.setStreamVolume(AudioManager.STREAM_NOTIFICATION, it, 0) }
            savedSystemVolume?.let { audioManager.setStreamVolume(AudioManager.STREAM_SYSTEM, it, 0) }
        } catch (_: Exception) {}
        savedNotifVolume = null
        savedSystemVolume = null
    }

    private fun startListeningInternal() {
        try {
            recognizer?.destroy()
        } catch (_: Exception) {}

        muteBeepStreamsBriefly()

        val sr = SpeechRecognizer.createSpeechRecognizer(context.applicationContext)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _isListening.value = true
                mainHandler.postDelayed({ restoreBeepStreams() }, 400L)
            }

            override fun onBeginningOfSpeech() {
                _audioLevel.value = 0.65f
            }

            override fun onRmsChanged(rmsdB: Float) {
                val norm = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1f)
                if (!isAgentSpeaking) _audioLevel.value = norm
            }

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                _isListening.value = false
                _audioLevel.value = 0f
            }

            override fun onError(error: Int) {
                _isListening.value = false
                _audioLevel.value = 0f
                restoreBeepStreams()
                if (callActive && !micMutedByUser && !isAgentSpeaking && currentSettings.continuousCall) {
                    val backoff = if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 550L else 280L
                    scheduleMicRestart(backoff)
                }
            }

            override fun onResults(results: Bundle?) {
                _isListening.value = false
                _audioLevel.value = 0f
                restoreBeepStreams()
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                _partialTranscript.value = ""
                if (text.isNotBlank()) {
                    onUserSpeechFinal(text)
                } else if (callActive && !micMutedByUser && !isAgentSpeaking && currentSettings.continuousCall) {
                    scheduleMicRestart(250L)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotBlank()) {
                    _partialTranscript.value = text
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val langStyle = LanguageStyle.fromRaw(currentSettings.languageStyle)
        val langTag = when (langStyle) {
            LanguageStyle.ENGLISH_PRO -> "en-IN"
            LanguageStyle.URDU_MIX -> "ur-PK"
            else -> "hi-IN"
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
            }
        }
        try {
            sr.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed starting SpeechRecognizer", e)
            restoreBeepStreams()
        }
    }

    fun release() {
        stopCallLoop()
        mainHandler.post {
            try { tts?.shutdown() } catch (_: Exception) {}
            tts = null
            ttsReady = false
        }
    }
}
