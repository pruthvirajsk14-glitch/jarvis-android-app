package com.example.voice

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets

class ElevenLabsIntegrationTest {

    @Test
    fun buildTtsUrl_andPayload_useConsistentVoiceAndMultilingualV2ForAllThreeLanguages() {
        val voiceId = ElevenLabsConfig.DEFAULT_VOICE_ID
        assertEquals("wDsJlOXPqcvIUKdLXjDs", voiceId)

        val expectedUrl = "https://api.elevenlabs.io/v1/text-to-speech/wDsJlOXPqcvIUKdLXjDs?output_format=mp3_44100_128"
        assertEquals(expectedUrl, ElevenLabsConfig.buildTtsUrl(voiceId))
        assertEquals(expectedUrl, ElevenLabsConfig.buildTtsUrl("   "))

        val samples = listOf(
            "Hello! I am Jarvis, online and ready to assist you.",
            "नमस्ते! मैं जार्विस हूँ। आपकी सहायता के लिए तैयार हूँ।",
            "नमस्कार! मी जार्विस आहे. मी तुम्हाला कशी मदत करू शकतो?",
            "Jarvis, आज weather update क्या है?"
        )

        samples.forEach { text ->
            val payload = ElevenLabsConfig.buildTtsPayloadJson(text)
            assertTrue(payload.contains("\"model_id\":\"eleven_multilingual_v2\""))
            assertTrue(payload.contains(text))
            assertFalse("voice_settings should not include unsupported speed field", payload.contains("\"speed\""))
        }
    }

    @Test
    fun synthesizeSpeech_succeedsAcrossEnglishHindiAndMarathiWithSameVoiceId() {
        val recordedPaths = mutableListOf<String>()
        val recordedBodies = mutableListOf<String>()
        val recordedApiKeys = mutableListOf<String?>()
        val fakeAudioBytes = byteArrayOf(0x49, 0x44, 0x33, 0x03, 0x00, 0x11, 0x22)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            recordedPaths += exchange.requestURI.toString()
            recordedApiKeys += exchange.requestHeaders.getFirst("xi-api-key")
            recordedBodies += exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8)

            exchange.responseHeaders.add("Content-Type", "audio/mpeg")
            exchange.sendResponseHeaders(200, fakeAudioBytes.size.toLong())
            exchange.responseBody.use { it.write(fakeAudioBytes) }
        }
        server.start()

        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val client = ElevenLabsClient(baseUrl = baseUrl)
            val testSecretKey = "el_test_secret_value_do_not_leak"

            val multilingualInputs = listOf(
                "Hello Jarvis, check my calendar.",
                "नमस्ते जार्विस, आज मौसम कैसा है?",
                "नमस्कार जार्विस, मला आजची बातमी सांग."
            )

            multilingualInputs.forEach { prompt ->
                val result = client.synthesizeSpeech(
                    text = prompt,
                    voiceId = ElevenLabsConfig.DEFAULT_VOICE_ID,
                    apiKey = testSecretKey
                )
                assertTrue(result is ElevenLabsSynthesisResult.Success)
                val success = result as ElevenLabsSynthesisResult.Success
                assertEquals("wDsJlOXPqcvIUKdLXjDs", success.voiceId)
                assertEquals("eleven_multilingual_v2", success.modelId)
                assertEquals(fakeAudioBytes.toList(), success.audioBytes.toList())
            }

            assertEquals(3, recordedPaths.size)
            recordedPaths.forEach { path ->
                assertEquals("/v1/text-to-speech/wDsJlOXPqcvIUKdLXjDs?output_format=mp3_44100_128", path)
            }
            recordedApiKeys.forEach { header ->
                assertEquals(testSecretKey, header)
            }
            assertTrue(recordedBodies[0].contains("Hello Jarvis"))
            assertTrue(recordedBodies[1].contains("नमस्ते जार्विस"))
            assertTrue(recordedBodies[2].contains("नमस्कार जार्विस"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun synthesizeSpeech_handlesApiErrorsAndNetworkFailuresGracefullyWithoutLeakingKey() {
        val secretKey = "super_sensitive_elevenlabs_token_12345"
        var responseCode = 401

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val err = """{"detail":{"status":"unauthorized"}}""".toByteArray()
            exchange.sendResponseHeaders(responseCode, err.size.toLong())
            exchange.responseBody.use { it.write(err) }
        }
        server.start()

        try {
            val client = ElevenLabsClient(baseUrl = "http://127.0.0.1:${server.address.port}")

            val authFailure = client.synthesizeSpeech("Hello", ElevenLabsConfig.DEFAULT_VOICE_ID, secretKey)
            assertTrue(authFailure is ElevenLabsSynthesisResult.Failure)
            authFailure as ElevenLabsSynthesisResult.Failure
            assertEquals(401, authFailure.httpCode)
            assertTrue(authFailure.userMessage.contains("fallback", ignoreCase = true))
            assertFalse(authFailure.userMessage.contains(secretKey))

            responseCode = 429
            val rateLimitFailure = client.synthesizeSpeech("नमस्ते", ElevenLabsConfig.DEFAULT_VOICE_ID, secretKey)
            assertTrue(rateLimitFailure is ElevenLabsSynthesisResult.Failure)
            rateLimitFailure as ElevenLabsSynthesisResult.Failure
            assertEquals(429, rateLimitFailure.httpCode)
            assertTrue(rateLimitFailure.userMessage.contains("rate limit", ignoreCase = true))
            assertFalse(rateLimitFailure.userMessage.contains(secretKey))

            val missingKeyFailure = client.synthesizeSpeech("नमस्कार", ElevenLabsConfig.DEFAULT_VOICE_ID, "MY_ELEVENLABS_API_KEY")
            assertTrue(missingKeyFailure is ElevenLabsSynthesisResult.Failure)
            assertTrue((missingKeyFailure as ElevenLabsSynthesisResult.Failure).userMessage.contains("fallback", ignoreCase = true))
        } finally {
            server.stop(0)
        }

        // Verify network unreachable fallback after server shutdown
        val offlineClient = ElevenLabsClient(baseUrl = "http://127.0.0.1:${server.address.port}")
        val networkFailure = offlineClient.synthesizeSpeech("Hello", ElevenLabsConfig.DEFAULT_VOICE_ID, secretKey)
        assertTrue(networkFailure is ElevenLabsSynthesisResult.Failure)
        assertTrue((networkFailure as ElevenLabsSynthesisResult.Failure).userMessage.contains("fallback", ignoreCase = true))
        assertFalse(networkFailure.userMessage.contains(secretKey))
    }
}
