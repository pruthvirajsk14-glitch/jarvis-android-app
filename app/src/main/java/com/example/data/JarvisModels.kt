package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class JarvisLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val bcp47Tag: String
) {
    AUTO("auto", "Auto Detect", "Auto (EN/HI/MR)", "en-IN"),
    ENGLISH("en", "English", "English", "en-US"),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN"),
    MARATHI("mr", "Marathi", "मराठी", "mr-IN");

    companion object {
        fun fromCode(code: String): JarvisLanguage =
            entries.firstOrNull { it.code == code } ?: AUTO
    }
}

enum class TtsProviderMode(val id: String, val label: String) {
    AUTO("auto", "Auto (ElevenLabs + Android TTS)"),
    ELEVENLABS("elevenlabs", "ElevenLabs Multilingual v2"),
    ANDROID_TTS("android_tts", "Android Native Multilingual TTS");

    companion object {
        fun fromId(id: String): TtsProviderMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class JarvisOrbState {
    STANDBY,
    WAKE_ARMED,
    LISTENING,
    THINKING,
    SYNTHESIZING,
    SPEAKING
}

@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredLanguage: String = "auto",
    val voiceId: String = DEFAULT_VOICE_ID,
    val memoryEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DEFAULT_VOICE_ID = "wDsJlOXPqcvIUKdLXjDs"
    }
}

@IgnoreExtraProperties
data class ConversationMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user", // "user" | "jarvis"
    val text: String = "",
    val language: String = "en", // "en" | "hi" | "mr" | "mixed"
    val sourceTag: String = "conversation", // "conversation" | "realtime_tool" | "device_action"
    val toolSummary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@IgnoreExtraProperties
data class MemoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "note", // "preference" | "project" | "note" | "fact"
    val language: String = "en", // "en" | "hi" | "mr"
    val pinned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class JarvisSettings(
    val selectedLanguage: JarvisLanguage = JarvisLanguage.AUTO,
    val voiceId: String = UserProfile.DEFAULT_VOICE_ID,
    val ttsProviderMode: TtsProviderMode = TtsProviderMode.AUTO,
    val speechSpeed: Float = 1.0f,
    val speechVolume: Float = 1.0f,
    val wakeWordEnabled: Boolean = false,
    val continuousMode: Boolean = false,
    val micMuted: Boolean = false,
    val aiModelName: String = "gemini-3.8-flash",
    val memoryEnabled: Boolean = true
)

data class PendingActionRequest(
    val id: String,
    val title: String,
    val description: String,
    val actionType: String,
    val argument: String
)

data class PendingMemorySuggestion(
    val title: String,
    val content: String,
    val category: String,
    val language: String
)
