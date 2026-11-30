package com.example.ai

import android.util.Log
import com.example.data.ConversationMessage
import com.example.data.JarvisLanguage
import com.example.data.MemoryItem
import com.example.data.PendingActionRequest
import com.example.data.PendingMemorySuggestion
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

sealed interface JarvisAiStreamEvent {
    data class Delta(val accumulatedText: String) : JarvisAiStreamEvent
    data class Completed(
        val finalText: String,
        val detectedLanguageCode: String,
        val firestoreLanguageTag: String,
        val sourceTag: String,
        val toolSummary: String?,
        val proposedAction: PendingActionRequest?,
        val proposedMemory: PendingMemorySuggestion?
    ) : JarvisAiStreamEvent
}

class JarvisAiEngine(
    private val realtimeTools: RealtimeTools,
    private val automationManager: DeviceAutomationManager
) {
    private val flashModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.8-flash")
    }

    private val flashLiteModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-3.5-flash-lite")
    }

    private val argonModel by lazy {
        Firebase.ai.generativeModel(modelName = "gemini-4-argon")
    }

    private fun selectModel(modelName: String) = when (modelName) {
        "gemini-3.5-flash-lite" -> flashLiteModel
        "gemini-4-argon" -> argonModel
        else -> flashModel
    }

    fun detectLanguageInfo(text: String, preferred: JarvisLanguage): DetectedLanguageInfo =
        LanguageDetector.detectLanguageInfo(text, preferred)

    fun detectLanguageCode(text: String, preferred: JarvisLanguage): String =
        LanguageDetector.detectLanguageCode(text, preferred)

    fun streamJarvisResponse(
        userPrompt: String,
        preferredLanguage: JarvisLanguage,
        modelName: String,
        memoryEnabled: Boolean,
        memories: List<MemoryItem>,
        recentHistory: List<ConversationMessage>
    ): Flow<JarvisAiStreamEvent> = flow {
        val detectedInfo = detectLanguageInfo(userPrompt, preferredLanguage)
        val detectedLang = detectedInfo.primaryCode

        // 1. Fetch real-time web/system info when relevant
        val toolResult = realtimeTools.fetchRelevantRealtimeContext(userPrompt, detectedLang)

        // 2. Build prompt with strict multilingual & OpenJarvis-inspired agent directives
        val systemBlock = buildSystemPrompt(
            preferredLanguage = preferredLanguage,
            detectedInfo = detectedInfo,
            memoryEnabled = memoryEnabled,
            memories = memories,
            realtimeToolResult = toolResult
        )

        val historyContents = recentHistory.takeLast(8).map { msg ->
            val role = if (msg.role == "user") "user" else "model"
            content(role) { text(msg.text) }
        }

        val fullPrompt = buildString {
            appendLine(systemBlock)
            appendLine()
            appendLine("USER INPUT: $userPrompt")
        }

        val model = selectModel(modelName)
        val accumulated = StringBuilder()

        try {
            withTimeout(60_000L) {
                val chat = model.startChat(history = historyContents)
                chat.sendMessageStream(fullPrompt).collect { chunk ->
                    val piece = chunk.text.orEmpty()
                    if (piece.isNotEmpty()) {
                        accumulated.append(piece)
                        val visible = stripControlTags(accumulated.toString())
                        emit(JarvisAiStreamEvent.Delta(visible))
                    }
                }
            }

            val raw = accumulated.toString().trim()
            if (raw.isEmpty()) {
                throw IllegalStateException("Jarvis AI returned an empty response.")
            }

            val parsedAction = extractActionTag(raw)
            val parsedMemory = if (memoryEnabled) extractMemoryTag(raw) else null
            val cleanText = stripControlTags(raw).ifBlank { raw }
            val responseLangInfo = detectLanguageInfo(cleanText, preferredLanguage)

            val sourceTag = when {
                parsedAction != null -> "device_action"
                toolResult != null -> "realtime_tool"
                else -> "conversation"
            }

            emit(
                JarvisAiStreamEvent.Completed(
                    finalText = cleanText,
                    detectedLanguageCode = responseLangInfo.primaryCode,
                    firestoreLanguageTag = if (detectedInfo.isMixed || responseLangInfo.isMixed) "mixed" else responseLangInfo.firestoreTag,
                    sourceTag = sourceTag,
                    toolSummary = toolResult?.summary ?: parsedAction?.title,
                    proposedAction = parsedAction,
                    proposedMemory = parsedMemory
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Jarvis AI stream timed out", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Jarvis AI stream failed", e)
            throw e
        }
    }

    private fun buildSystemPrompt(
        preferredLanguage: JarvisLanguage,
        detectedInfo: DetectedLanguageInfo,
        memoryEnabled: Boolean,
        memories: List<MemoryItem>,
        realtimeToolResult: RealtimeToolResult?
    ): String = buildString {
        appendLine("You are JARVIS, an intelligent, polite, precise personal AI voice assistant inspired by Iron Man's JARVIS.")
        appendLine("You are fluent in English, Hindi (हिन्दी), and Marathi (मराठी), including mixed-language conversations (Hindi+English / Hinglish and Marathi+English / Marathlish).")
        appendLine()
        appendLine("LANGUAGE & VOICE CONSISTENCY RULES:")
        when (preferredLanguage) {
            JarvisLanguage.AUTO -> {
                appendLine("- Auto-detect mode is active. Detected user language: '${detectedInfo.primaryCode}' (mixed=${detectedInfo.isMixed}).")
                appendLine("- Respond naturally in the SAME language and script the user used (English for 'en', natural Devanagari हिन्दी for 'hi', natural Devanagari मराठी for 'mr').")
                if (detectedInfo.isMixed) {
                    appendLine("- The user used mixed-language phrasing. Preserve their natural conversational mix and English technical/common words where natural instead of translating unnecessarily.")
                }
            }
            JarvisLanguage.ENGLISH -> appendLine("- Manual language override: Respond in clear, natural English.")
            JarvisLanguage.HINDI -> appendLine("- Manual language override: Respond in natural Hindi (हिन्दी in Devanagari script).")
            JarvisLanguage.MARATHI -> appendLine("- Manual language override: Respond in natural Marathi (मराठी in Devanagari script).")
        }
        appendLine("- Avoid unnecessary translation of proper nouns, app names, or technical terms that belong naturally in the conversation.")
        appendLine("- Write with natural punctuation and rhythm so ElevenLabs Multilingual TTS pronounces English, Hindi, Marathi, and mixed sentences smoothly without awkward pauses.")
        appendLine("- Keep spoken responses concise, conversational, and clear unless the user asks for detailed code or long explanations.")
        appendLine()

        if (memoryEnabled && memories.isNotEmpty()) {
            appendLine("PERSONAL MEMORY VAULT (User-approved context):")
            memories.sortedByDescending { it.pinned }.take(10).forEach { mem ->
                appendLine("- [${mem.category}] ${mem.title}: ${mem.content}")
            }
            appendLine()
        }

        if (realtimeToolResult != null) {
            appendLine("REAL-TIME RETRIEVED INFORMATION (${realtimeToolResult.toolName}):")
            appendLine(realtimeToolResult.rawContext)
            appendLine("IMPORTANT: Clearly distinguish this live retrieved information from your static model knowledge when answering.")
            appendLine()
        }

        appendLine("ANDROID DEVICE AUTOMATION CAPABILITY:")
        appendLine("If the user explicitly asks to open an app, search Google, open YouTube/Spotify/WhatsApp/Chrome/Settings, or control media playback, include EXACTLY ONE control tag at the very end of your response (on its own line):")
        appendLine("  [ACTION:GOOGLE_SEARCH:<query>]")
        appendLine("  [ACTION:OPEN_YOUTUBE:<query or blank>]")
        appendLine("  [ACTION:OPEN_CHROME:]")
        appendLine("  [ACTION:OPEN_WHATSAPP:]")
        appendLine("  [ACTION:OPEN_SPOTIFY:<query or blank>]")
        appendLine("  [ACTION:OPEN_APP:<app name>]")
        appendLine("  [ACTION:OPEN_SETTINGS:]")
        appendLine("  [ACTION:MEDIA_CONTROL:<play_pause|next|prev|pause|play>]")
        appendLine("Mention in your text that you are preparing the action for the user's confirmation.")

        if (memoryEnabled) {
            appendLine()
            appendLine("MEMORY SAVING CAPABILITY:")
            appendLine("If the user explicitly asks you to remember/save a note, preference, or project fact, append ONE tag at the end:")
            appendLine("  [MEMORY:<category:preference|project|note|fact>|<short title>|<content>]")
        }
    }

    private fun extractActionTag(raw: String): PendingActionRequest? {
        val regex = Regex("\\[ACTION:([A-Z_]+):([^\\]]*)\\]")
        val match = regex.find(raw) ?: return null
        val type = match.groupValues[1]
        val arg = match.groupValues[2].trim()
        return automationManager.buildConfirmationRequest(type, arg)
    }

    private fun extractMemoryTag(raw: String): PendingMemorySuggestion? {
        val regex = Regex("\\[MEMORY:([^|\\]]+)\\|([^|\\]]+)\\|([^\\]]+)\\]")
        val match = regex.find(raw) ?: return null
        val category = match.groupValues[1].trim().lowercase()
        val title = match.groupValues[2].trim()
        val content = match.groupValues[3].trim()
        if (title.isBlank() || content.isBlank()) return null
        val lang = detectLanguageCode(content, JarvisLanguage.AUTO)
        return PendingMemorySuggestion(
            title = title.take(120),
            content = content.take(4000),
            category = if (category in setOf("preference", "project", "note", "fact")) category else "note",
            language = lang
        )
    }

    private fun stripControlTags(text: String): String {
        return text
            .replace(Regex("\\[ACTION:[A-Z_]+:[^\\]]*\\]"), "")
            .replace(Regex("\\[MEMORY:[^\\]]*\\]"), "")
            .trim()
    }

    private companion object {
        const val TAG = "JarvisAiEngine"
    }
}
