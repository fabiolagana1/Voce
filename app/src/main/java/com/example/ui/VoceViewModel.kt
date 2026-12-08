package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.UserPreferences
import com.example.data.UserPreferencesRepository
import com.example.stt.SttUiState
import com.example.stt.WhatsAppAudioTranscriber
import com.example.tts.TtsPlaybackController
import com.example.tts.TtsPlaybackState
import com.example.updates.GitHubUpdateRepository
import com.example.voices.ModelDownloadStatus
import com.example.voices.OpenItalianVoiceModel
import com.example.voices.OpenVoiceDownloadManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class VoceViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val openVoiceManager = OpenVoiceDownloadManager(application)
    private val sttTranscriber = WhatsAppAudioTranscriber(application)

    val preferences: StateFlow<UserPreferences> = prefsRepo.preferencesFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UserPreferences()
    )

    val playbackState: StateFlow<TtsPlaybackState> = TtsPlaybackController.state
    val openModelStatuses: StateFlow<Map<String, ModelDownloadStatus>> = openVoiceManager.statuses
    val sttState: StateFlow<SttUiState> = sttTranscriber.state

    private val _inputText = MutableStateFlow("")
    val inputText: StateFlow<String> = _inputText.asStateFlow()

    private val _versionsUiState = MutableStateFlow(VersionsUiState())
    val versionsUiState: StateFlow<VersionsUiState> = _versionsUiState.asStateFlow()

    init {
        viewModelScope.launch {
            val saved = prefsRepo.preferencesFlow.first()
            if (_inputText.value.isBlank() && saved.lastTextDraft.isNotBlank()) {
                _inputText.value = saved.lastTextDraft
            }
            _versionsUiState.update { it.copy(githubRepoSlug = saved.githubRepoSlug) }
            TtsPlaybackController.initialize(
                context = getApplication(),
                initialVoiceId = saved.selectedVoiceName,
                initialEnginePackage = saved.selectedEnginePackage,
                initialRate = saved.speechRate
            )
        }
    }

    fun updateInputText(newText: String) {
        _inputText.value = newText
        viewModelScope.launch {
            prefsRepo.setLastTextDraft(newText)
        }
    }

    fun startReading(textOverride: String? = null) {
        val text = (textOverride ?: _inputText.value).trim()
        if (text.isBlank()) return
        if (textOverride != null) {
            updateInputText(text)
        }
        TtsPlaybackController.startReading(text)
    }

    fun togglePlayPause() = TtsPlaybackController.togglePlayPause()
    fun previousSegment() = TtsPlaybackController.previousSegment()
    fun nextSegment() = TtsPlaybackController.nextSegment()
    fun jumpToSegment(index: Int) = TtsPlaybackController.jumpToSegment(index)
    fun seekToSegment(index: Int, playImmediately: Boolean) =
        TtsPlaybackController.seekToSegment(index, playImmediately)

    fun previewSpeechRate(rate: Float) {
        TtsPlaybackController.updateSpeechRatePreview(rate)
    }

    fun setSpeechRate(rate: Float) {
        TtsPlaybackController.setSpeechRate(rate)
        viewModelScope.launch { prefsRepo.setSpeechRate(rate) }
    }

    fun setReaderFontSize(sp: Int) {
        viewModelScope.launch { prefsRepo.setReaderFontSize(sp) }
    }

    fun selectVoice(voiceId: String) {
        TtsPlaybackController.selectVoice(voiceId)
        viewModelScope.launch { prefsRepo.setSelectedVoice(voiceId) }
    }

    fun previewVoice(voiceId: String, sample: String) {
        TtsPlaybackController.previewVoice(voiceId, sample)
        viewModelScope.launch { prefsRepo.setSelectedVoice(voiceId) }
    }

    fun selectEngine(enginePackage: String) {
        TtsPlaybackController.switchEngine(enginePackage)
        viewModelScope.launch {
            prefsRepo.setSelectedEngine(enginePackage)
            prefsRepo.setSelectedVoice("")
        }
    }

    fun refreshVoices() {
        TtsPlaybackController.refreshVoices()
        openVoiceManager.refreshLocalFiles()
    }

    fun downloadOpenModel(model: OpenItalianVoiceModel) {
        viewModelScope.launch { openVoiceManager.downloadModel(model) }
    }

    fun cancelOpenModelDownload(modelId: String) {
        openVoiceManager.cancelDownload(modelId)
    }

    fun deleteOpenModel(model: OpenItalianVoiceModel) {
        openVoiceManager.deleteModel(model)
    }

    // Isolated STT Module actions
    fun importSharedAudio(uri: Uri) = sttTranscriber.importSharedAudio(uri)
    fun toggleSttAudioPlayback() = sttTranscriber.toggleAudioPlayback()
    fun cycleSttAudioSpeed() = sttTranscriber.cyclePlaybackSpeed()
    fun transcribeImportedAudio() = sttTranscriber.transcribeImportedAudio()
    fun toggleLiveMic() {
        if (sttTranscriber.state.value.isListeningMic) {
            sttTranscriber.stopTranscription()
        } else {
            sttTranscriber.startLiveMicDictation()
        }
    }

    fun updateSttTranscript(text: String) = sttTranscriber.updateTranscript(text)
    fun clearStt() = sttTranscriber.clearAll()

    // GitHub Versions & Update check
    fun checkGitHubUpdates(repoSlug: String) {
        val cleaned = repoSlug.trim()
        viewModelScope.launch {
            prefsRepo.setGithubRepoSlug(cleaned)
            _versionsUiState.update {
                it.copy(
                    githubRepoSlug = cleaned,
                    isChecking = true,
                    errorMessage = null
                )
            }
            val result = GitHubUpdateRepository.fetchReleases(cleaned)
            result.fold(
                onSuccess = { releases ->
                    _versionsUiState.update {
                        it.copy(
                            isChecking = false,
                            remoteReleases = releases,
                            hasChecked = true,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _versionsUiState.update {
                        it.copy(
                            isChecking = false,
                            hasChecked = true,
                            errorMessage = err.localizedMessage ?: "Impossibile contattare GitHub Releases."
                        )
                    }
                }
            )
        }
    }

    override fun onCleared() {
        sttTranscriber.release()
        super.onCleared()
    }
}
