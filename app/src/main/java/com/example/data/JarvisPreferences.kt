package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.jarvisDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

class JarvisPreferences(private val context: Context) {
    private object Keys {
        val SELECTED_LANGUAGE = stringPreferencesKey("selected_language")
        val VOICE_ID = stringPreferencesKey("voice_id")
        val TTS_PROVIDER_MODE = stringPreferencesKey("tts_provider_mode")
        val SPEECH_SPEED = floatPreferencesKey("speech_speed")
        val SPEECH_VOLUME = floatPreferencesKey("speech_volume")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val CONTINUOUS_MODE = booleanPreferencesKey("continuous_mode")
        val MIC_MUTED = booleanPreferencesKey("mic_muted")
        val AI_MODEL_NAME = stringPreferencesKey("ai_model_name")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
    }

    val settingsFlow: Flow<JarvisSettings> = context.jarvisDataStore.data.map { prefs ->
        JarvisSettings(
            selectedLanguage = JarvisLanguage.fromCode(prefs[Keys.SELECTED_LANGUAGE] ?: "auto"),
            voiceId = prefs[Keys.VOICE_ID]?.takeIf { it.isNotBlank() } ?: UserProfile.DEFAULT_VOICE_ID,
            ttsProviderMode = TtsProviderMode.fromId(prefs[Keys.TTS_PROVIDER_MODE] ?: "auto"),
            speechSpeed = (prefs[Keys.SPEECH_SPEED] ?: 1.0f).coerceIn(0.6f, 1.6f),
            speechVolume = (prefs[Keys.SPEECH_VOLUME] ?: 1.0f).coerceIn(0.0f, 1.0f),
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            continuousMode = prefs[Keys.CONTINUOUS_MODE] ?: false,
            micMuted = prefs[Keys.MIC_MUTED] ?: false,
            aiModelName = prefs[Keys.AI_MODEL_NAME] ?: "gemini-3.8-flash",
            memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true
        )
    }

    suspend fun updateSettings(transform: (JarvisSettings) -> JarvisSettings) {
        context.jarvisDataStore.edit { prefs ->
            val current = JarvisSettings(
                selectedLanguage = JarvisLanguage.fromCode(prefs[Keys.SELECTED_LANGUAGE] ?: "auto"),
                voiceId = prefs[Keys.VOICE_ID]?.takeIf { it.isNotBlank() } ?: UserProfile.DEFAULT_VOICE_ID,
                ttsProviderMode = TtsProviderMode.fromId(prefs[Keys.TTS_PROVIDER_MODE] ?: "auto"),
                speechSpeed = (prefs[Keys.SPEECH_SPEED] ?: 1.0f).coerceIn(0.6f, 1.6f),
                speechVolume = (prefs[Keys.SPEECH_VOLUME] ?: 1.0f).coerceIn(0.0f, 1.0f),
                wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
                continuousMode = prefs[Keys.CONTINUOUS_MODE] ?: false,
                micMuted = prefs[Keys.MIC_MUTED] ?: false,
                aiModelName = prefs[Keys.AI_MODEL_NAME] ?: "gemini-3.8-flash",
                memoryEnabled = prefs[Keys.MEMORY_ENABLED] ?: true
            )
            val next = transform(current)
            prefs[Keys.SELECTED_LANGUAGE] = next.selectedLanguage.code
            prefs[Keys.VOICE_ID] = next.voiceId.ifBlank { UserProfile.DEFAULT_VOICE_ID }
            prefs[Keys.TTS_PROVIDER_MODE] = next.ttsProviderMode.id
            prefs[Keys.SPEECH_SPEED] = next.speechSpeed.coerceIn(0.6f, 1.6f)
            prefs[Keys.SPEECH_VOLUME] = next.speechVolume.coerceIn(0.0f, 1.0f)
            prefs[Keys.WAKE_WORD_ENABLED] = next.wakeWordEnabled
            prefs[Keys.CONTINUOUS_MODE] = next.continuousMode
            prefs[Keys.MIC_MUTED] = next.micMuted
            prefs[Keys.AI_MODEL_NAME] = next.aiModelName
            prefs[Keys.MEMORY_ENABLED] = next.memoryEnabled
        }
    }
}
