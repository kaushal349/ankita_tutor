package com.ankitatutor.android.data.ai

import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.ChatMessage
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AiTutorClientTest {

    private lateinit var geminiServer: MockWebServer
    private lateinit var groqServer: MockWebServer
    private lateinit var client: AiTutorClient

    @Before
    fun setup() {
        geminiServer = MockWebServer().apply { start() }
        groqServer = MockWebServer().apply { start() }
        client = AiTutorClient(
            geminiBaseUrl = geminiServer.url("/").toString(),
            groqBaseUrl = groqServer.url("/").toString(),
        )
    }

    @After
    fun tearDown() {
        geminiServer.shutdown()
        groqServer.shutdown()
    }

    @Test
    fun `sendChat falls back to Groq when Gemini returns 429 rate limit`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(429).setBody("""{"error":{"message":"Quota exceeded"}}"""),
        )
        groqServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"choices":[{"message":{"content":"Great idempotency answer! Now what about webhook ordering?"}}]}""",
            ),
        )

        val result = client.sendChat(
            config = AiKeyConfig(geminiKey = "gem_test", groqKey = "gsk_test"),
            messages = listOf(ChatMessage(role = "user", text = "Explain idempotency")),
            systemPrompt = "You are Ankita's tutor.",
        )

        assertTrue(result.isSuccess)
        assertEquals("Groq", result.getOrThrow().provider)
        assertTrue(result.getOrThrow().text.contains("webhook ordering"))
    }

    @Test
    fun `reviewHandwrittenCode sends inlineData base64 image to Gemini Vision`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"1) TRANSCRIBED JAVA\nHashMap...\n5) VERDICT: [SOLVED ALONE]"}]}}]}""",
            ),
        )

        val result = client.reviewHandwrittenCode(
            config = AiKeyConfig(geminiKey = "gem_test"),
            questionTitle = "Two Sum",
            expectedPattern = "Hashing",
            expectedComplexity = "O(n) time, O(n) space",
            imageBase64 = "ZmFrZV9qcGVnX2J5dGVz",
            mimeType = "image/jpeg",
            hinglish = true,
        )

        assertTrue(result.isSuccess)
        assertEquals("Gemini Vision", result.getOrThrow().provider)
        assertTrue(result.getOrThrow().text.contains("[SOLVED ALONE]"))

        val recorded = geminiServer.takeRequest()
        assertEquals("gem_test", recorded.getHeader("x-goog-api-key"))
        val body = recorded.body.readUtf8()
        assertTrue(body.contains("inlineData"))
        assertTrue(body.contains("ZmFrZV9qcGVnX2J5dGVz"))
        assertTrue(body.contains("Two Sum"))
    }

    @Test
    fun `synthesizeNaturalSpeech calls Gemini 3_8 TTS v1beta interactions and decodes WAV`() = runTest {
        val fakeWavB64 = java.util.Base64.getEncoder().encodeToString("RIFFfakewav".toByteArray())
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"steps":[{"type":"model_output","content":[{"type":"audio","mime_type":"audio/wav","data":"$fakeWavB64"}]}]}""",
            ),
        )

        val result = client.synthesizeNaturalSpeech(
            config = AiKeyConfig(geminiKey = "gem_test", tutorVoice = "Kore"),
            rawText = "HashMap lookup is O(1) and stores {abc-123 -> txn_9}",
            hinglish = true,
        )

        assertTrue(result.isSuccess)
        assertEquals("RIFFfakewav", String(result.getOrThrow()))

        val req = geminiServer.takeRequest()
        assertEquals("/v1beta/interactions", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("gemini-3.8-flash-lite-tts"))
        assertTrue(body.contains("speech_metadata"))
        assertTrue(body.contains("Big O of 1"))
        assertTrue(body.contains("Hash Map"))
        assertTrue(body.contains("transaction 9"))
    }
}
