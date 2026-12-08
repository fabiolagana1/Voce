package com.example.voices

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class OpenItalianVoiceModel(
    val id: String,
    val name: String,
    val speakerLabel: String,
    val qualityBadge: String,
    val sizeLabel: String,
    val license: String,
    val description: String,
    val isRecommended: Boolean,
    val onnxUrl: String,
    val configJsonUrl: String,
    val fileName: String,
)

sealed interface ModelDownloadStatus {
    data object NotDownloaded : ModelDownloadStatus
    data class Downloading(val progress: Float) : ModelDownloadStatus
    data class Downloaded(val filePath: String, val sizeBytes: Long) : ModelDownloadStatus
    data class Error(val message: String) : ModelDownloadStatus
}

object ItalianOpenVoiceCatalog {

    const val SHERPA_TTS_RELEASES_URL = "https://github.com/k2-fsa/sherpa-onnx/releases"

    /**
     * Modelli vocali neurali gratuiti e open-source pre-filtrati per la lingua italiana (it_IT).
     * Basati sul catalogo ufficiale Piper Voices (VITS ONNX) compatibili con motori open Android (SherpaTTS / Piper).
     */
    val models: List<OpenItalianVoiceModel> = listOf(
        OpenItalianVoiceModel(
            id = "piper_it_paola_medium",
            name = "Paola",
            speakerLabel = "Femminile · it_IT · Piper VITS",
            qualityBadge = "Alta qualità",
            sizeLabel = "~63 MB",
            license = "Open (MIT / CC0)",
            description = "La voce open italiana più naturale e bilanciata per lettura lunga e articoli.",
            isRecommended = true,
            onnxUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/it/it_IT/paola/medium/it_IT-paola-medium.onnx",
            configJsonUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/it/it_IT/paola/medium/it_IT-paola-medium.onnx.json",
            fileName = "it_IT-paola-medium.onnx"
        ),
        OpenItalianVoiceModel(
            id = "piper_it_riccardo_x_low",
            name = "Riccardo",
            speakerLabel = "Maschile · it_IT · Piper VITS",
            qualityBadge = "Leggera · Veloce",
            sizeLabel = "~17 MB",
            license = "Open (MIT / CC0)",
            description = "Modello compatto a bassissima latenza, ideale per dispositivi meno potenti e lettura rapida.",
            isRecommended = false,
            onnxUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/it/it_IT/riccardo/x_low/it_IT-riccardo-x_low.onnx",
            configJsonUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/it/it_IT/riccardo/x_low/it_IT-riccardo-x_low.onnx.json",
            fileName = "it_IT-riccardo-x_low.onnx"
        ),
        OpenItalianVoiceModel(
            id = "piper_en_amy_medium",
            name = "Amy (EN)",
            speakerLabel = "Female · en_US · Piper VITS",
            qualityBadge = "High Quality",
            sizeLabel = "~63 MB",
            license = "Open (MIT / CC0)",
            description = "Natural, clear US English neural voice for articles and long-form reading.",
            isRecommended = true,
            onnxUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/amy/medium/en_US-amy-medium.onnx",
            configJsonUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/amy/medium/en_US-amy-medium.onnx.json",
            fileName = "en_US-amy-medium.onnx"
        ),
        OpenItalianVoiceModel(
            id = "piper_en_lessac_medium",
            name = "Lessac (EN)",
            speakerLabel = "Female · en_US · Piper VITS",
            qualityBadge = "Balanced",
            sizeLabel = "~63 MB",
            license = "Open (MIT / CC0)",
            description = "Expressive US English open neural voice well suited for everyday listening.",
            isRecommended = false,
            onnxUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/en_US-lessac-medium.onnx",
            configJsonUrl = "https://huggingface.co/rhasspy/piper-voices/resolve/main/en/en_US/lessac/medium/en_US-lessac-medium.onnx.json",
            fileName = "en_US-lessac-medium.onnx"
        ),
    )
}

class OpenVoiceDownloadManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val modelsDir: File
        get() = File(context.filesDir, "voice_models").apply { if (!exists()) mkdirs() }

    private val _statuses = MutableStateFlow<Map<String, ModelDownloadStatus>>(emptyMap())
    val statuses: StateFlow<Map<String, ModelDownloadStatus>> = _statuses.asStateFlow()

    private val activeJobs = mutableMapOf<String, Job>()

    init {
        refreshLocalFiles()
    }

    fun refreshLocalFiles() {
        val currentMap = _statuses.value.toMutableMap()
        for (model in ItalianOpenVoiceCatalog.models) {
            if (currentMap[model.id] is ModelDownloadStatus.Downloading) continue
            val target = File(modelsDir, model.fileName)
            currentMap[model.id] = if (target.exists() && target.length() > 1024) {
                ModelDownloadStatus.Downloaded(target.absolutePath, target.length())
            } else {
                ModelDownloadStatus.NotDownloaded
            }
        }
        _statuses.value = currentMap
    }

    suspend fun downloadModel(model: OpenItalianVoiceModel) = coroutineScope {
        activeJobs[model.id]?.cancel()
        val job = launch(Dispatchers.IO) {
            val targetOnnx = File(modelsDir, model.fileName)
            val tempOnnx = File(modelsDir, "${model.fileName}.part")
            val targetJson = File(modelsDir, "${model.fileName}.json")

            updateStatus(model.id, ModelDownloadStatus.Downloading(0.01f))
            try {
                // Download companion config json first (tiny file)
                downloadFile(model.configJsonUrl, targetJson) { /* ignore tiny progress */ }

                // Download main ONNX neural voice weights
                downloadFile(model.onnxUrl, tempOnnx) { fraction ->
                    updateStatus(model.id, ModelDownloadStatus.Downloading(fraction.coerceIn(0.01f, 0.99f)))
                }

                if (targetOnnx.exists()) targetOnnx.delete()
                if (!tempOnnx.renameTo(targetOnnx)) {
                    tempOnnx.copyTo(targetOnnx, overwrite = true)
                    tempOnnx.delete()
                }

                updateStatus(
                    model.id,
                    ModelDownloadStatus.Downloaded(targetOnnx.absolutePath, targetOnnx.length())
                )
            } catch (ce: CancellationException) {
                tempOnnx.delete()
                updateStatus(model.id, ModelDownloadStatus.NotDownloaded)
                throw ce
            } catch (e: Exception) {
                tempOnnx.delete()
                updateStatus(
                    model.id,
                    ModelDownloadStatus.Error(
                        e.localizedMessage ?: "Errore di rete durante il download del modello."
                    )
                )
            }
        }
        activeJobs[model.id] = job
    }

    fun cancelDownload(modelId: String) {
        activeJobs.remove(modelId)?.cancel()
        updateStatus(modelId, ModelDownloadStatus.NotDownloaded)
    }

    fun deleteModel(model: OpenItalianVoiceModel) {
        activeJobs.remove(model.id)?.cancel()
        File(modelsDir, model.fileName).delete()
        File(modelsDir, "${model.fileName}.json").delete()
        File(modelsDir, "${model.fileName}.part").delete()
        updateStatus(model.id, ModelDownloadStatus.NotDownloaded)
    }

    fun getDownloadedFile(model: OpenItalianVoiceModel): File? {
        val file = File(modelsDir, model.fileName)
        return if (file.exists() && file.length() > 1024) file else null
    }

    private suspend fun downloadFile(
        url: String,
        dest: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IllegalStateException("Risposta vuota")
            val total = body.contentLength()
            body.byteStream().use { input ->
                FileOutputStream(dest).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress(downloaded.toFloat() / total.toFloat())
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private fun updateStatus(modelId: String, status: ModelDownloadStatus) {
        _statuses.update { map -> map.toMutableMap().apply { put(modelId, status) } }
    }
}
