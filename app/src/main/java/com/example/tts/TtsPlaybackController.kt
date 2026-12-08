package com.example.tts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

data class ItalianVoiceItem(
    val id: String,
    val displayName: String,
    val localeLabel: String,
    val qualityLabel: String,
    val isOffline: Boolean,
    val isOpenEngine: Boolean,
    val qualityScore: Int,
)

data class TtsEngineItem(
    val packageName: String,
    val label: String,
    val isOpenSource: Boolean,
)

data class TtsPlaybackState(
    val isEngineReady: Boolean = false,
    val fullText: String = "",
    val segments: List<TextSegment> = emptyList(),
    val currentIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val speechRate: Float = 1.0f,
    val activeWordStart: Int = -1,
    val activeWordEnd: Int = -1,
    val activeEnginePackage: String = "",
    val availableEngines: List<TtsEngineItem> = emptyList(),
    val italianVoices: List<ItalianVoiceItem> = emptyList(),
    val selectedVoiceId: String = "",
    val selectedVoiceDisplayName: String = "Italiano predefinito",
    val errorMessage: String? = null,
) {
    val hasActiveSession: Boolean get() = segments.isNotEmpty()
    val currentSegment: TextSegment? get() = segments.getOrNull(currentIndex)
}

object TtsPlaybackController {

    private val _state = MutableStateFlow(TtsPlaybackState())
    val state: StateFlow<TtsPlaybackState> = _state.asStateFlow()

    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var preferredVoiceId: String = ""
    private var preferredEnginePkg: String = ""
    private var playbackGeneration: Long = 0L

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_state.value.isPlaying) {
                    pause()
                }
            }
        }
    }

    fun initialize(
        context: Context,
        initialVoiceId: String = "",
        initialEnginePackage: String = "",
        initialRate: Float = 1.0f
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        if (audioManager == null) {
            audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        }
        preferredVoiceId = initialVoiceId
        preferredEnginePkg = initialEnginePackage
        _state.update { it.copy(speechRate = initialRate) }

        if (tts == null) {
            createTtsInstance(ctx, initialEnginePackage.ifBlank { null })
        }
    }

    fun switchEngine(enginePackage: String) {
        val ctx = appContext ?: return
        val wasPlaying = _state.value.isPlaying
        pause()
        preferredEnginePkg = enginePackage
        preferredVoiceId = ""
        tts?.stop()
        tts?.shutdown()
        tts = null
        _state.update { it.copy(isEngineReady = false, errorMessage = null) }
        createTtsInstance(ctx, enginePackage.ifBlank { null }, autoResume = wasPlaying)
    }

    fun refreshVoices() {
        val engine = tts ?: return
        populateEnginesAndItalianVoices(engine)
    }

    private fun createTtsInstance(
        context: Context,
        enginePackage: String?,
        autoResume: Boolean = false
    ) {
        val listener = TextToSpeech.OnInitListener { status ->
            val engine = tts ?: return@OnInitListener
            if (status == TextToSpeech.SUCCESS) {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.language = Locale.ITALIAN
                engine.setSpeechRate(_state.value.speechRate)
                attachProgressListener(engine)
                populateEnginesAndItalianVoices(engine)
                _state.update { it.copy(isEngineReady = true, errorMessage = null) }
                if (autoResume && _state.value.segments.isNotEmpty()) {
                    speakCurrentSegment()
                }
            } else {
                _state.update {
                    it.copy(
                        isEngineReady = false,
                        errorMessage = "Impossibile avviare il motore vocale sul dispositivo."
                    )
                }
            }
        }

        tts = if (enginePackage.isNullOrBlank()) {
            TextToSpeech(context, listener)
        } else {
            TextToSpeech(context, listener, enginePackage)
        }
    }

    private fun populateEnginesAndItalianVoices(engine: TextToSpeech) {
        val currentEnginePkg = preferredEnginePkg.ifBlank { engine.defaultEngine ?: "" }
        val engines = runCatching {
            engine.engines.map { info ->
                TtsEngineItem(
                    packageName = info.name,
                    label = info.label ?: info.name,
                    isOpenSource = isOpenSourceEnginePackage(info.name)
                )
            }.sortedByDescending { it.isOpenSource }
        }.getOrDefault(emptyList())

        val rawVoices: Set<Voice> = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        val isOpenEngine = isOpenSourceEnginePackage(currentEnginePkg)

        val italianRaw = rawVoices.filter { voice ->
            val lang = voice.locale?.language?.lowercase(Locale.ROOT) ?: ""
            lang == "it" || voice.name.lowercase(Locale.ROOT).startsWith("it-") ||
                voice.name.lowercase(Locale.ROOT).contains("ita")
        }

        val mappedVoices = italianRaw.map { voice ->
            val score = computeVoiceScore(voice, isOpenEngine)
            ItalianVoiceItem(
                id = voice.name,
                displayName = formatItalianVoiceName(voice),
                localeLabel = formatLocaleLabel(voice.locale),
                qualityLabel = formatQualityLabel(voice, isOpenEngine),
                isOffline = !voice.isNetworkConnectionRequired,
                isOpenEngine = isOpenEngine,
                qualityScore = score
            )
        }.sortedWith(
            compareByDescending<ItalianVoiceItem> { it.qualityScore }
                .thenBy { it.displayName }
        )

        val chosenVoiceObj = italianRaw.firstOrNull { it.name == preferredVoiceId }
            ?: mappedVoices.firstOrNull()?.let { top -> italianRaw.firstOrNull { it.name == top.id } }

        if (chosenVoiceObj != null) {
            runCatching { engine.voice = chosenVoiceObj }
        }

        val chosenItem = mappedVoices.firstOrNull { it.id == chosenVoiceObj?.name }

        _state.update {
            it.copy(
                activeEnginePackage = currentEnginePkg,
                availableEngines = engines,
                italianVoices = mappedVoices,
                selectedVoiceId = chosenItem?.id ?: "",
                selectedVoiceDisplayName = chosenItem?.displayName ?: "Italiano (Sistema)"
            )
        }
    }

    private fun attachProgressListener(engine: TextToSpeech) {
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                if (utteranceId == null || !utteranceId.startsWith("seg_${playbackGeneration}_")) return
                _state.update {
                    it.copy(isPlaying = true, isPaused = false, activeWordStart = -1, activeWordEnd = -1)
                }
                syncForegroundService()
            }

            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId == null || !utteranceId.startsWith("seg_${playbackGeneration}_")) return
                _state.update {
                    it.copy(activeWordStart = start, activeWordEnd = end)
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == null || !utteranceId.startsWith("seg_${playbackGeneration}_")) return
                val current = _state.value
                val nextIndex = current.currentIndex + 1
                if (nextIndex < current.segments.size) {
                    _state.update {
                        it.copy(
                            currentIndex = nextIndex,
                            activeWordStart = -1,
                            activeWordEnd = -1
                        )
                    }
                    speakCurrentSegment()
                } else {
                    abandonAudioFocus()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isPaused = false,
                            activeWordStart = -1,
                            activeWordEnd = -1
                        )
                    }
                    stopForegroundService()
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (utteranceId == null || !utteranceId.startsWith("seg_${playbackGeneration}_")) return
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isPaused = true,
                        errorMessage = "Errore durante la sintesi vocale."
                    )
                }
                syncForegroundService()
            }
        })
    }

    fun startReading(rawText: String) {
        val segments = TextSegmenter.segment(rawText)
        if (segments.isEmpty()) return

        playbackGeneration++
        tts?.stop()
        _state.update {
            it.copy(
                fullText = rawText,
                segments = segments,
                currentIndex = 0,
                isPlaying = true,
                isPaused = false,
                activeWordStart = -1,
                activeWordEnd = -1,
                errorMessage = null
            )
        }
        if (_state.value.isEngineReady) {
            speakCurrentSegment()
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.segments.isEmpty()) return
        if (current.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        playbackGeneration++
        tts?.stop()
        abandonAudioFocus()
        _state.update {
            it.copy(
                isPlaying = false,
                isPaused = it.segments.isNotEmpty(),
                activeWordStart = -1,
                activeWordEnd = -1
            )
        }
        syncForegroundService()
    }

    fun resume() {
        if (_state.value.segments.isEmpty()) return
        _state.update { it.copy(isPlaying = true, isPaused = false, errorMessage = null) }
        speakCurrentSegment()
    }

    fun stopAndClearNotification() {
        playbackGeneration++
        tts?.stop()
        abandonAudioFocus()
        _state.update {
            it.copy(
                isPlaying = false,
                isPaused = false,
                activeWordStart = -1,
                activeWordEnd = -1
            )
        }
        stopForegroundService()
    }

    fun jumpToSegment(index: Int, autoPlayIfPaused: Boolean = false) {
        val segments = _state.value.segments
        if (segments.isEmpty()) return
        val clamped = index.coerceIn(0, segments.lastIndex)
        val shouldSpeak = _state.value.isPlaying || autoPlayIfPaused
        seekToSegment(clamped, playImmediately = shouldSpeak)
    }

    fun seekToSegment(index: Int, playImmediately: Boolean) {
        val segments = _state.value.segments
        if (segments.isEmpty()) return
        val clamped = index.coerceIn(0, segments.lastIndex)
        if (!playImmediately && !_state.value.isPlaying && _state.value.currentIndex == clamped) {
            return
        }

        playbackGeneration++
        tts?.stop()
        if (!playImmediately) {
            abandonAudioFocus()
        }
        _state.update {
            it.copy(
                currentIndex = clamped,
                activeWordStart = -1,
                activeWordEnd = -1,
                isPlaying = playImmediately,
                isPaused = !playImmediately
            )
        }
        if (playImmediately) {
            speakCurrentSegment()
        } else {
            syncForegroundService()
        }
    }

    fun nextSegment() {
        val current = _state.value
        if (current.segments.isEmpty()) return
        val next = (current.currentIndex + 1).coerceAtMost(current.segments.lastIndex)
        seekToSegment(next, playImmediately = current.isPlaying)
    }

    fun previousSegment() {
        val current = _state.value
        if (current.segments.isEmpty()) return
        val prev = (current.currentIndex - 1).coerceAtLeast(0)
        seekToSegment(prev, playImmediately = current.isPlaying)
    }

    fun updateSpeechRatePreview(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 2.2f)
        tts?.setSpeechRate(clamped)
        _state.update { it.copy(speechRate = clamped) }
    }

    fun setSpeechRate(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 2.2f)
        tts?.setSpeechRate(clamped)
        _state.update { it.copy(speechRate = clamped) }
        if (_state.value.isPlaying) {
            speakCurrentSegment()
        }
    }

    fun selectVoice(voiceId: String) {
        preferredVoiceId = voiceId
        val engine = tts ?: return
        val matched = runCatching { engine.voices?.firstOrNull { it.name == voiceId } }.getOrNull()
        if (matched != null) {
            runCatching { engine.voice = matched }
        }
        val item = _state.value.italianVoices.firstOrNull { it.id == voiceId }
        _state.update {
            it.copy(
                selectedVoiceId = voiceId,
                selectedVoiceDisplayName = item?.displayName ?: it.selectedVoiceDisplayName
            )
        }
        if (_state.value.isPlaying) {
            speakCurrentSegment()
        }
    }

    fun previewVoice(voiceId: String, sampleText: String) {
        val engine = tts ?: return
        val wasPlaying = _state.value.isPlaying
        if (wasPlaying) pause()
        selectVoice(voiceId)
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        engine.speak(sampleText, TextToSpeech.QUEUE_FLUSH, params, "preview_${System.currentTimeMillis()}")
    }

    private fun speakCurrentSegment() {
        val engine = tts ?: return
        val current = _state.value
        val segment = current.currentSegment ?: return

        requestAudioFocus()
        playbackGeneration++
        val utteranceId = "seg_${playbackGeneration}_${segment.index}"
        engine.setSpeechRate(current.speechRate)
        val params = Bundle().apply {
            putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC)
        }
        engine.speak(segment.text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        syncForegroundService()
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            audioFocusRequest = req
            manager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            )
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusChangeListener)
        }
    }

    private fun syncForegroundService() {
        val ctx = appContext ?: return
        val state = _state.value
        if (!state.hasActiveSession) return
        val intent = Intent(ctx, TtsPlaybackService::class.java).apply {
            action = TtsPlaybackService.ACTION_SYNC
        }
        runCatching {
            ContextCompat.startForegroundService(ctx, intent)
        }
    }

    private fun stopForegroundService() {
        val ctx = appContext ?: return
        val intent = Intent(ctx, TtsPlaybackService::class.java).apply {
            action = TtsPlaybackService.ACTION_STOP
        }
        runCatching {
            ctx.startService(intent)
        }
    }

    private fun isOpenSourceEnginePackage(pkg: String): Boolean {
        val lower = pkg.lowercase(Locale.ROOT)
        return lower.contains("sherpa") ||
            lower.contains("piper") ||
            lower.contains("rhvoice") ||
            lower.contains("espeak") ||
            lower.contains("kokoro") ||
            lower.contains("coqui")
    }

    private fun computeVoiceScore(voice: Voice, isOpenEngine: Boolean): Int {
        var score = voice.quality
        val lowerName = voice.name.lowercase(Locale.ROOT)
        if (isOpenEngine) score += 120
        if (!voice.isNetworkConnectionRequired) score += 60
        if (lowerName.contains("neural") || lowerName.contains("wavenet") || lowerName.contains("hd")) score += 80
        if (lowerName.contains("paola") || lowerName.contains("riccardo") || lowerName.contains("itd") || lowerName.contains("itb")) score += 50
        if (voice.locale?.country.equals("IT", ignoreCase = true)) score += 30
        return score
    }

    private fun formatItalianVoiceName(voice: Voice): String {
        val raw = voice.name
        val lower = raw.lowercase(Locale.ROOT)
        return when {
            lower.contains("paola") -> "Paola (Open VITS)"
            lower.contains("riccardo") -> "Riccardo (Open VITS)"
            lower.contains("it-it-x-ita") -> "Italiano — Voce A (Chiara)"
            lower.contains("it-it-x-itb") -> "Italiano — Voce B (Naturale)"
            lower.contains("it-it-x-itc") -> "Italiano — Voce C (Maschile)"
            lower.contains("it-it-x-itd") -> "Italiano — Voce D (Professionale)"
            lower.contains("it-it-language") -> "Italiano Standard"
            else -> {
                val cleaned = raw
                    .replace("it-IT-", "", ignoreCase = true)
                    .replace("it_IT-", "", ignoreCase = true)
                    .replace("it-it-x-", "IT ", ignoreCase = true)
                    .replace("-local", "", ignoreCase = true)
                    .replace("-network", "", ignoreCase = true)
                    .replace('_', ' ')
                    .replace('-', ' ')
                    .trim()
                cleaned.replaceFirstChar { it.titlecase(Locale.ITALIAN) }.ifBlank { "Voce Italiana" }
            }
        }
    }

    private fun formatLocaleLabel(locale: Locale?): String {
        if (locale == null) return "Italiano"
        return when (locale.country.uppercase(Locale.ROOT)) {
            "IT" -> "Italiano (Italia)"
            "CH" -> "Italiano (Svizzera)"
            else -> "Italiano"
        }
    }

    private fun formatQualityLabel(voice: Voice, isOpenEngine: Boolean): String {
        val parts = mutableListOf<String>()
        if (isOpenEngine) parts.add("Open")
        when {
            voice.quality >= Voice.QUALITY_VERY_HIGH -> parts.add("HD")
            voice.quality >= Voice.QUALITY_HIGH -> parts.add("Alta qualità")
            else -> parts.add("Standard")
        }
        parts.add(if (voice.isNetworkConnectionRequired) "Online" else "Offline")
        return parts.joinToString(" · ")
    }
}
