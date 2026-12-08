package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voceDataStore: DataStore<Preferences> by preferencesDataStore(name = "voce_prefs")

data class UserPreferences(
    val selectedVoiceName: String = "",
    val selectedEnginePackage: String = "",
    val speechRate: Float = 1.0f,
    val readerFontSizeSp: Int = 26,
    val githubRepoSlug: String = "",
    val lastTextDraft: String = "",
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val SELECTED_VOICE = stringPreferencesKey("selected_voice_name")
        val SELECTED_ENGINE = stringPreferencesKey("selected_engine_package")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val READER_FONT_SIZE = intPreferencesKey("reader_font_size_sp")
        val GITHUB_REPO = stringPreferencesKey("github_repo_slug")
        val LAST_TEXT_DRAFT = stringPreferencesKey("last_text_draft")
    }

    val preferencesFlow: Flow<UserPreferences> = context.voceDataStore.data.map { prefs ->
        UserPreferences(
            selectedVoiceName = prefs[Keys.SELECTED_VOICE] ?: "",
            selectedEnginePackage = prefs[Keys.SELECTED_ENGINE] ?: "",
            speechRate = prefs[Keys.SPEECH_RATE] ?: 1.0f,
            readerFontSizeSp = prefs[Keys.READER_FONT_SIZE] ?: 26,
            githubRepoSlug = prefs[Keys.GITHUB_REPO] ?: "",
            lastTextDraft = prefs[Keys.LAST_TEXT_DRAFT] ?: "",
        )
    }

    suspend fun setSelectedVoice(voiceName: String) {
        context.voceDataStore.edit { it[Keys.SELECTED_VOICE] = voiceName }
    }

    suspend fun setSelectedEngine(enginePackage: String) {
        context.voceDataStore.edit { it[Keys.SELECTED_ENGINE] = enginePackage }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.voceDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.5f, 2.5f) }
    }

    suspend fun setReaderFontSize(sp: Int) {
        context.voceDataStore.edit { it[Keys.READER_FONT_SIZE] = sp.coerceIn(18, 42) }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        context.voceDataStore.edit { it[Keys.GITHUB_REPO] = slug.trim() }
    }

    suspend fun setLastTextDraft(text: String) {
        context.voceDataStore.edit { it[Keys.LAST_TEXT_DRAFT] = text.take(25_000) }
    }
}
