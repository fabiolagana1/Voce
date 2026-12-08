package com.example.stt

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

data class SttUiState(
    val audioFilePath: String? = null,
    val audioTitle: String = "",
    val durationMs: Int = 0,
    val isAudioPlaying: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val isTranscribingFile: Boolean = false,
    val isListeningMic: Boolean = false,
    val transcript: String = "",
    val partialTranscript: String = "",
    val statusHint: String? = null,
    val errorMessage: String? = null,
)

/**
 * Motore isolato di gestione e trascrizione vocali (WhatsApp .opus/.ogg/.m4a e dettatura microfono).
 * Usa MediaExtractor + MediaCodec + SpeechRecognizer (EXTRA_AUDIO_SOURCE su Android 13+) senza dipendenze cloud.
 */
class WhatsAppAudioTranscriber(private val context: Context) {

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(SttUiState())
    val state: StateFlow<SttUiState> = _state.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var speechRecognizer: SpeechRecognizer? = null
    private var decodeJob: Job? = null

    fun importSharedAudio(uri: Uri) {
        stopAudioPlayback()
        stopTranscription()

        scope.launch {
            try {
                val displayName = resolveDisplayName(uri) ?: "Vocale_WhatsApp.opus"
                val cacheDir = File(appContext.cacheDir, "shared_audio").apply { mkdirs() }
                // Keep cache clean
                cacheDir.listFiles()?.forEach { old ->
                    if (System.currentTimeMillis() - old.lastModified() > 3600_000L) old.delete()
                }
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val destFile = File(cacheDir, "${System.currentTimeMillis()}_$safeName")

                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Impossibile aprire il file vocale condiviso.")

                val duration = probeDurationMs(destFile.absolutePath)
                _state.update {
                    it.copy(
                        audioFilePath = destFile.absolutePath,
                        audioTitle = displayName,
                        durationMs = duration,
                        isAudioPlaying = false,
                        errorMessage = null,
                        statusHint = "Vocale pronto. Premi \"Trascrivi audio\" oppure ascoltalo."
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        errorMessage = "Impossibile importare il vocale: ${e.localizedMessage ?: "formato non leggibile"}"
                    )
                }
            }
        }
    }

    fun toggleAudioPlayback() {
        val path = _state.value.audioFilePath ?: return
        val existing = mediaPlayer
        if (existing != null && existing.isPlaying) {
            existing.pause()
            _state.update { it.copy(isAudioPlaying = false) }
            return
        }
        if (existing != null) {
            applyPlayerSpeed(existing, _state.value.playbackSpeed)
            existing.start()
            _state.update { it.copy(isAudioPlaying = true, errorMessage = null) }
            return
        }

        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(path)
                prepare()
                applyPlayerSpeed(this, _state.value.playbackSpeed)
                setOnCompletionListener {
                    _state.update { st -> st.copy(isAudioPlaying = false) }
                }
                start()
            }
            mediaPlayer = mp
            _state.update {
                it.copy(
                    isAudioPlaying = true,
                    durationMs = mp.duration.coerceAtLeast(it.durationMs),
                    errorMessage = null
                )
            }
        }.onFailure { err ->
            _state.update {
                it.copy(
                    isAudioPlaying = false,
                    errorMessage = "Riproduzione audio non riuscita: ${err.localizedMessage ?: "codec non supportato"}"
                )
            }
        }
    }

    fun cyclePlaybackSpeed() {
        val next = when (_state.value.playbackSpeed) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _state.update { it.copy(playbackSpeed = next) }
        mediaPlayer?.let { mp ->
            if (mp.isPlaying) {
                applyPlayerSpeed(mp, next)
            }
        }
    }

    fun transcribeImportedAudio() {
        val path = _state.value.audioFilePath ?: return
        stopAudioPlayback()
        stopTranscription()

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            _state.update {
                it.copy(
                    errorMessage = "La trascrizione diretta dei file audio richiede Android 13+. Puoi ascoltare il vocale o usare la dettatura microfono."
                )
            }
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.update {
                it.copy(errorMessage = "Servizio di riconoscimento vocale Android non disponibile su questo dispositivo.")
            }
            return
        }

        _state.update {
            it.copy(
                isTranscribingFile = true,
                partialTranscript = "",
                errorMessage = null,
                statusHint = "Decodifica e trascrizione del vocale in corso…"
            )
        }

        decodeJob = scope.launch {
            try {
                val pcmInfo = probeAudioFormat(path)
                val pipe = ParcelFileDescriptor.createPipe()
                val readFd = pipe[0]
                val writeFd = pipe[1]

                mainHandler.post {
                    startAudioSourceRecognizer(
                        readFd = readFd,
                        sampleRate = pcmInfo.sampleRate,
                        channelCount = pcmInfo.channelCount
                    )
                }

                decodeAudioToPcmPipe(path, writeFd)
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isTranscribingFile = false,
                        errorMessage = "Trascrizione file non riuscita (${e.localizedMessage ?: "errore codec"}). Verifica i pacchetti vocali offline di Android o usa la dettatura."
                    )
                }
            }
        }
    }

    fun startLiveMicDictation() {
        stopAudioPlayback()
        stopTranscription()

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _state.update {
                it.copy(errorMessage = "Riconoscimento vocale non disponibile su questo dispositivo.")
            }
            return
        }

        mainHandler.post {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(createRecognitionListener(isFileMode = false))

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            _state.update {
                it.copy(
                    isListeningMic = true,
                    partialTranscript = "",
                    errorMessage = null,
                    statusHint = "In ascolto dal microfono (Italiano)…"
                )
            }
            recognizer.startListening(intent)
        }
    }

    fun stopTranscription() {
        decodeJob?.cancel()
        decodeJob = null
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
        _state.update {
            it.copy(
                isTranscribingFile = false,
                isListeningMic = false,
                partialTranscript = ""
            )
        }
    }

    fun updateTranscript(newText: String) {
        _state.update { it.copy(transcript = newText) }
    }

    fun clearAll() {
        stopAudioPlayback()
        stopTranscription()
        _state.value = SttUiState()
    }

    fun release() {
        stopAudioPlayback()
        stopTranscription()
    }

    private fun stopAudioPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        _state.update { it.copy(isAudioPlaying = false) }
    }

    private fun applyPlayerSpeed(mp: MediaPlayer, speed: Float) {
        runCatching {
            mp.playbackParams = mp.playbackParams.setSpeed(speed)
        }
    }

    private fun startAudioSourceRecognizer(
        readFd: ParcelFileDescriptor,
        sampleRate: Int,
        channelCount: Int
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            runCatching { readFd.close() }
            return
        }
        val recognizer = SpeechRecognizer.createSpeechRecognizer(appContext)
        speechRecognizer = recognizer
        recognizer.setRecognitionListener(createRecognitionListener(isFileMode = true, fdToClose = readFd))

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "it-IT")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, channelCount.coerceIn(1, 2))
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, sampleRate.coerceIn(8000, 48000))
        }
        recognizer.startListening(intent)
    }

    private fun createRecognitionListener(
        isFileMode: Boolean,
        fdToClose: ParcelFileDescriptor? = null
    ) = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            runCatching { fdToClose?.close() }
            val readable = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH -> "Nessuna parola riconosciuta nell'audio."
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Nessun parlato rilevato."
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Errore di rete nel riconoscimento vocale."
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Permesso microfono mancante."
                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED -> "Pacchetto lingua italiana non installato nel riconoscitore vocale."
                else -> "Riconoscimento vocale interrotto (codice $error)."
            }
            _state.update {
                it.copy(
                    isTranscribingFile = false,
                    isListeningMic = false,
                    partialTranscript = "",
                    statusHint = null,
                    errorMessage = if (isFileMode) {
                        "$readable Su alcuni dispositivi i file .opus richiedono il pacchetto vocale offline Google aggiornato; puoi comunque ascoltare il vocale qui sopra."
                    } else {
                        readable
                    }
                )
            }
        }

        override fun onResults(results: Bundle?) {
            runCatching { fdToClose?.close() }
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val recognized = matches?.firstOrNull().orEmpty().trim()
            _state.update { current ->
                val merged = when {
                    recognized.isBlank() -> current.transcript
                    current.transcript.isBlank() -> recognized
                    else -> "${current.transcript}\n$recognized"
                }
                current.copy(
                    transcript = merged,
                    partialTranscript = "",
                    isTranscribingFile = false,
                    isListeningMic = false,
                    statusHint = if (recognized.isNotBlank()) "Trascrizione completata." else null,
                    errorMessage = if (recognized.isBlank()) "Nessun testo rilevato." else null
                )
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (partial.isNotBlank()) {
                _state.update { it.copy(partialTranscript = partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private data class PcmProbe(val sampleRate: Int, val channelCount: Int)

    private fun probeAudioFormat(filePath: String): PcmProbe {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(filePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    val sampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else 16000
                    val channels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    } else 1
                    return PcmProbe(sampleRate, channels)
                }
            }
            throw IllegalStateException("Nessuna traccia audio trovata nel file.")
        } finally {
            extractor.release()
        }
    }

    private fun decodeAudioToPcmPipe(filePath: String, writeFd: ParcelFileDescriptor) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) {
                throw IllegalStateException("Traccia audio non valida.")
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            ParcelFileDescriptor.AutoCloseOutputStream(writeFd).use { outStream ->
                val bufferInfo = MediaCodec.BufferInfo()
                var sawInputEOS = false
                var sawOutputEOS = false

                while (!sawOutputEOS && scope.isActive) {
                    if (!sawInputEOS) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)
                            if (inBuf != null) {
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    sawInputEOS = true
                                } else {
                                    codec.queueInputBuffer(
                                        inIdx, 0, sampleSize, extractor.sampleTime, 0
                                    )
                                    extractor.advance()
                                }
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            val chunk = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.get(chunk)
                            outStream.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEOS = true
                        }
                    }
                }
                outStream.flush()
            }
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
            runCatching { writeFd.close() }
        }
    }

    private fun probeDurationMs(filePath: String): Int {
        return runCatching {
            val mp = MediaPlayer()
            mp.setDataSource(filePath)
            mp.prepare()
            val d = mp.duration
            mp.release()
            d
        }.getOrDefault(0)
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
