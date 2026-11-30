package com.example.voice

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface ElevenLabsSynthesisResult {
    data class Success(
        val audioBytes: ByteArray,
        val voiceId: String,
        val modelId: String
    ) : ElevenLabsSynthesisResult

    data class Failure(
        val userMessage: String,
        val httpCode: Int? = null
    ) : ElevenLabsSynthesisResult
}

object ElevenLabsConfig {
    const val DEFAULT_BASE_URL = "https://api.elevenlabs.io"
    const val DEFAULT_VOICE_ID = "wDsJlOXPqcvIUKdLXjDs"
    const val MODEL_MULTILINGUAL_V2 = "eleven_multilingual_v2"
    const val OUTPUT_FORMAT = "mp3_44100_128"
    const val MAX_TEXT_CHARS = 2500
    const val PLACEHOLDER_KEY = "MY_ELEVENLABS_API_KEY"

    fun isApiKeyConfigured(apiKey: String): Boolean {
        val trimmed = apiKey.trim()
        return trimmed.isNotEmpty() && trimmed != PLACEHOLDER_KEY
    }

    fun resolveVoiceId(voiceId: String): String {
        val candidate = voiceId.trim()
        return if (candidate.matches(Regex("^[A-Za-z0-9_-]{6,64}$"))) {
            candidate
        } else {
            DEFAULT_VOICE_ID
        }
    }

    fun buildTtsUrl(
        voiceId: String = DEFAULT_VOICE_ID,
        baseUrl: String = DEFAULT_BASE_URL
    ): String {
        val cleanBase = baseUrl.trimEnd('/')
        val resolvedVoiceId = resolveVoiceId(voiceId)
        return "$cleanBase/v1/text-to-speech/$resolvedVoiceId?output_format=$OUTPUT_FORMAT"
    }

    fun buildTtsPayloadJson(text: String): String {
        val normalizedText = text.trim().take(MAX_TEXT_CHARS)
        val escapedText = escapeJsonString(normalizedText)
        return buildString {
            append('{')
            append("\"text\":\"").append(escapedText).append("\",")
            append("\"model_id\":\"").append(MODEL_MULTILINGUAL_V2).append("\",")
            append("\"voice_settings\":{")
            append("\"stability\":0.52,")
            append("\"similarity_boost\":0.80,")
            append("\"style\":0.18,")
            append("\"use_speaker_boost\":true")
            append('}')
            append('}')
        }
    }

    fun mapHttpError(code: Int): String = when (code) {
        400, 422 -> "ElevenLabs rejected the synthesis parameters — using Android multilingual TTS fallback."
        401, 403 -> "ElevenLabs API authentication failed — check ELEVENLABS_API_KEY in Secrets. Using Android TTS fallback."
        404 -> "Configured ElevenLabs voice ID was not found — using Android multilingual TTS fallback."
        429 -> "ElevenLabs rate limit or quota reached — using Android multilingual TTS fallback."
        in 500..599 -> "ElevenLabs service temporarily unavailable (HTTP $code) — using Android multilingual TTS fallback."
        else -> "ElevenLabs synthesis failed (HTTP $code) — using Android multilingual TTS fallback."
    }

    private fun escapeJsonString(input: String): String = buildString(input.length + 16) {
        for (ch in input) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        append(String.format("\\u%04x", ch.code))
                    } else {
                        append(ch)
                    }
                }
            }
        }
    }
}

class ElevenLabsClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = ElevenLabsConfig.DEFAULT_BASE_URL
) {
    fun synthesizeSpeech(
        text: String,
        voiceId: String,
        apiKey: String
    ): ElevenLabsSynthesisResult {
        if (!ElevenLabsConfig.isApiKeyConfigured(apiKey)) {
            return ElevenLabsSynthesisResult.Failure(
                userMessage = "ELEVENLABS_API_KEY is not configured — using Android multilingual TTS fallback."
            )
        }
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            return ElevenLabsSynthesisResult.Failure(userMessage = "No text provided for speech synthesis.")
        }

        val resolvedVoiceId = ElevenLabsConfig.resolveVoiceId(voiceId)
        val url = ElevenLabsConfig.buildTtsUrl(resolvedVoiceId, baseUrl)
        val payloadJson = ElevenLabsConfig.buildTtsPayloadJson(cleanText)

        val request = Request.Builder()
            .url(url)
            .addHeader("xi-api-key", apiKey.trim())
            .addHeader("Accept", "audio/mpeg")
            .post(payloadJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return ElevenLabsSynthesisResult.Failure(
                        userMessage = ElevenLabsConfig.mapHttpError(response.code),
                        httpCode = response.code
                    )
                }
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    return ElevenLabsSynthesisResult.Failure(
                        userMessage = "ElevenLabs returned an empty audio stream — using Android multilingual TTS fallback.",
                        httpCode = response.code
                    )
                }
                ElevenLabsSynthesisResult.Success(
                    audioBytes = bytes,
                    voiceId = resolvedVoiceId,
                    modelId = ElevenLabsConfig.MODEL_MULTILINGUAL_V2
                )
            }
        } catch (_: IOException) {
            ElevenLabsSynthesisResult.Failure(
                userMessage = "Network error reaching ElevenLabs — using Android multilingual TTS fallback."
            )
        } catch (_: Exception) {
            ElevenLabsSynthesisResult.Failure(
                userMessage = "Voice synthesis interrupted — using Android multilingual TTS fallback."
            )
        }
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
