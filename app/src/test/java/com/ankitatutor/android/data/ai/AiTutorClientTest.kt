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
        assertTrue(result.getOrThrow().provider.startsWith("Groq"))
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
        val fakeWavB64 = java.util.Base64.getEncoder().encodeToString("RIFF0000WAVE".toByteArray())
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
        assertEquals("RIFF0000WAVE", String(result.getOrThrow()))

        val req = geminiServer.takeRequest()
        assertEquals("/v1beta/interactions", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("gemini-3.8-flash-lite-tts"))
        assertTrue(body.contains("speech_metadata"))
        assertTrue(body.contains("Big O of 1"))
        assertTrue(body.contains("Hash Map"))
        assertTrue(body.contains("transaction 9"))
    }

    @Test
    fun `reviewHandwrittenCodeStructured parses JSON annotations and missing complexity flags`() = runTest {
        val structuredJson = """
            {
              "verdict": "hint",
              "score": 78,
              "timeComplexity": "O(n)",
              "spaceComplexity": "O(n)",
              "timeComplexityWritten": false,
              "spaceComplexityWritten": true,
              "complexityPrompt": "You wrote Space Complexity, but Time Complexity is missing. Could you state it aloud?",
              "spokenFeedback": "Clean HashMap lookup! Just note the Time Complexity on the sheet.",
              "annotations": [
                {"yPercent": 32, "type": "correct", "label": "Good O(1) lookup", "fix": ""},
                {"yPercent": 72, "type": "warning", "label": "Add Time O(n)", "fix": "// Time: O(n), Space: O(n)"}
              ],
              "strengthTags": ["HashMap complement"],
              "struggleTags": ["Missing Time Big-O"]
            }
        """.trimIndent().replace("\"", "\\\"").replace("\n", "")
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"$structuredJson"}]}}]}""",
            ),
        )

        val result = client.reviewHandwrittenCodeStructured(
            config = AiKeyConfig(geminiKey = "gem_test"),
            questionTitle = "Two Sum",
            expectedPattern = "HashMap",
            expectedComplexity = "O(n) time, O(n) space",
            imageBase64 = "ZmFrZV9qcGVn",
            hinglish = false,
        )

        assertTrue(result.isSuccess)
        val rev = result.getOrThrow()
        assertEquals("hint", rev.verdict)
        assertEquals(78, rev.score)
        assertEquals(false, rev.timeComplexityWritten)
        assertEquals(true, rev.spaceComplexityWritten)
        assertEquals(2, rev.annotations.size)
        assertEquals("Good O(1) lookup", rev.annotations[0].label)
    }

    @Test
    fun `evaluateSpokenComplexity parses CORRECT marker cleanly`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"[CORRECT] Exactly right! Single pass gives O(n) time and the HashMap uses O(n) space."}]}}]}""",
            ),
        )

        val result = client.evaluateSpokenComplexity(
            config = AiKeyConfig(geminiKey = "gem_test"),
            questionTitle = "Two Sum",
            expectedTime = "O(n)",
            expectedSpace = "O(n)",
            missingTime = true,
            missingSpace = false,
            learnerAnswer = "Time is O of n",
            hinglish = false,
        )

        assertTrue(result.isSuccess)
        val (passed, feedback) = result.getOrThrow()
        assertTrue(passed)
        assertTrue(feedback.contains("Single pass"))
    }

    @Test
    fun `normalizeForSpeech cleanly converts Big-O and powers of 10`() {
        val spoken = AiTutorClient.normalizeForSpeech(
            "When n <= 10^9 or n = 10⁹, O(log n) and O((V + E) log V) beat O(n²) and O(2^n) with dist = ∞.",
        )
        assertTrue(spoken.contains("10 to the power 9"))
        assertTrue(spoken.contains("Big O of log n"))
        assertTrue(spoken.contains("Big O of V plus E times log V"))
        assertTrue(spoken.contains("Big O of n squared"))
        assertTrue(spoken.contains("Big O of 2 to the power n"))
        assertTrue(spoken.contains("infinity"))
    }

    @Test
    fun `sendPremierLessonChat upgrades flash-lite to gemini-helium and reports reset time on 429`() = runTest {
        geminiServer.enqueue(
            MockResponse()
                .setResponseCode(429)
                .addHeader("Retry-After", "90")
                .setBody("""{"error":{"message":"Quota exceeded"}}"""),
        )
        geminiServer.enqueue(
            MockResponse()
                .setResponseCode(429)
                .setBody("""{"error":{"message":"Quota exceeded"}}"""),
        )

        val result = client.sendPremierLessonChat(
            config = AiKeyConfig(geminiKey = "gem_test", geminiModel = "gemini-3.5-flash-lite"),
            messages = listOf(ChatMessage("user", "Author a masterclass on Binary Search")),
            systemPrompt = "Return JSON",
        )

        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is AiRateLimitException)
        assertTrue((ex?.message ?: "").contains("2 min"))
        val req1 = geminiServer.takeRequest()
        val req2 = geminiServer.takeRequest()
        assertTrue((req1.path ?: "").contains("gemini-helium"))
        assertTrue((req2.path ?: "").contains("gemini-4-hydrogen"))
        assertTrue(!(req1.path ?: "").contains("flash-lite"))
        assertTrue(!(req2.path ?: "").contains("flash-lite"))
    }

    @Test
    fun `simulateStudentAndRefineMasterclass parses dual persona scores and redraftDirective`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"{\"beginnerScore\":76,\"interviewerScore\":82,\"rewardScore\":79,\"redraftDirective\":\"Add a concrete 4-element trace before naming Binary Search.\",\"fixesApplied\":[\"Added concrete analogy\"],\"improvedUseCaseEn\":\"Imagine looking up a name in a sorted phonebook.\",\"improvedAltBody\":\"Flip to the middle page and discard half.\",\"improvedSimple\":\"Cut the sorted search space in half every step.\",\"improvedTypedAltExample\":\"Finding page 420 in a 1000-page dictionary.\"}"}]}}]}""",
            ),
        )

        val dummyAnim = com.ankitatutor.android.data.model.AnimationSpec(
            title = "Anim",
            kind = "row",
            frames = listOf(com.ankitatutor.android.data.model.AnimationFrame("Cap", listOf("1", "2", "3"))),
        )
        val dummyMcq = com.ankitatutor.android.data.model.McqItem(
            question = "Retry?",
            options = listOf("A", "B"),
            correctIndex = 0,
            explanation = "Because A",
        )
        val draft = com.ankitatutor.android.data.model.TeacherTopic(
            id = "bin_search",
            title = "Binary Search",
            pillar = "DSA",
            day = 5,
            goal = "Understand binary search halving invariant",
            useCaseEn = "Old intro",
            step1 = com.ankitatutor.android.data.model.LessonStep("Title", "Body", "Body"),
            animation = dummyAnim,
            check = com.ankitatutor.android.data.model.CrossQuestionSpec(
                question = "Q?",
                options = listOf("A", "B"),
                correctIndex = 0,
                explanation = "Exp",
                altTitle = "Alt",
                altBody = "Old alt",
                altAnimation = dummyAnim,
                retry = dummyMcq,
                simple = "Old simple",
                harder = dummyMcq,
            ),
            step2 = com.ankitatutor.android.data.model.LessonStep("S2", "B2", "B2"),
            typed = com.ankitatutor.android.data.model.TypedExplainSpec(
                prompt = "Explain",
                rubric = emptyList(),
                modelAnswer = "Model",
                altExample = "Old ex",
                retryPrompt = "Try again",
            ),
        )

        val res = client.simulateStudentAndRefineMasterclass(
            config = AiKeyConfig(geminiKey = "gem_test"),
            draftTopic = draft,
            learnerDisengagements = "Weakest competency axes: COMPLEXITY (40%)",
        )

        assertTrue(res.isSuccess)
        val audit = res.getOrThrow()
        assertEquals(79, audit.rewardScore)
        assertEquals(76, audit.beginnerScore)
        assertEquals(82, audit.interviewerScore)
        assertTrue(audit.redraftDirective.contains("4-element trace"))
        assertTrue(audit.patchedTopic.useCaseEn.contains("phonebook"))
    }

    @Test
    fun `pointerMap preserves labels containing commas and tuples`() {
        val frame1 = com.ankitatutor.android.data.model.AnimationFrame(
            caption = "Two pointers",
            items = listOf("1", "2", "3"),
            pointers = "0:L,R,2:end",
        )
        assertEquals(mapOf(0 to "L,R", 2 to "end"), frame1.pointerMap())

        val frame2 = com.ankitatutor.android.data.model.AnimationFrame(
            caption = "BST range",
            items = listOf("10", "5", "15"),
            pointers = "0:(−∞,+∞),1:(−∞,10),2:(5,10) ✗",
        )
        assertEquals(mapOf(0 to "(−∞,+∞)", 1 to "(−∞,10)", 2 to "(5,10) ✗"), frame2.pointerMap())
    }

    @Test
    fun `callGemini filters out thought=true parts and Groq strips unclosed think tags`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"thought":true,"text":"Internal reasoning {bad json}"},{"text":"Clean answer about Binary Search requiring sorted input."}]}}]}""",
            ),
        )
        val gemRes = client.sendChat(
            config = AiKeyConfig(geminiKey = "gem_test"),
            messages = listOf(ChatMessage("user", "Explain O(log n)")),
            systemPrompt = "Mentor",
        )
        assertTrue(gemRes.isSuccess)
        assertEquals("Clean answer about Binary Search requiring sorted input.", gemRes.getOrThrow().text)

        groqServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"choices":[{"message":{"content":"Sorted array is mandatory.<think>truncated internal chain of thought"}}]}""",
            ),
        )
        val groqRes = client.sendChat(
            config = AiKeyConfig(groqKey = "gsk_test"),
            messages = listOf(ChatMessage("user", "Precondition?")),
            systemPrompt = "Mentor",
        )
        assertTrue(groqRes.isSuccess)
        assertEquals("Sorted array is mandatory.", groqRes.getOrThrow().text)
    }

    @Test
    fun `simulateStudentAndRefineMasterclass enforces semantic gate on missing crucial concepts`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"{\"beginnerScore\":90,\"interviewerScore\":88,\"semanticConfidence\":72,\"rewardScore\":89,\"missingCrucialConcepts\":[\"Must state input array must be sorted or monotonic for O(log n)\"],\"redraftDirective\":\"Add explicit sorted precondition check.\",\"fixesApplied\":[\"Flagged missing sorted precondition\"],\"improvedUseCaseEn\":\"Binary search requires sorted order.\",\"improvedAltBody\":\"Dictionary pages are sorted alphabetically.\",\"improvedSimple\":\"Sorted order lets each step cut half.\",\"improvedTypedAltExample\":\"Phonebook lookup.\"}"}]}}]}""",
            ),
        )
        val dummyAnim = com.ankitatutor.android.data.model.AnimationSpec(
            title = "Anim",
            kind = "row",
            frames = listOf(com.ankitatutor.android.data.model.AnimationFrame("Cap", listOf("1", "2", "3"))),
        )
        val dummyMcq = com.ankitatutor.android.data.model.McqItem("Q", listOf("A", "B"), 0, "E")
        val draft = com.ankitatutor.android.data.model.TeacherTopic(
            id = "bigo",
            title = "Big-O",
            pillar = "DSA",
            day = 1,
            goal = "Complexity",
            step1 = com.ankitatutor.android.data.model.LessonStep("S1", "B1"),
            animation = dummyAnim,
            check = com.ankitatutor.android.data.model.CrossQuestionSpec("Q", listOf("A", "B"), 0, "E", "Alt", "B", dummyAnim, dummyMcq, "S", dummyMcq),
            step2 = com.ankitatutor.android.data.model.LessonStep("S2", "B2"),
            typed = com.ankitatutor.android.data.model.TypedExplainSpec("P", emptyList(), "M", "A", "R"),
        )
        val audit = client.simulateStudentAndRefineMasterclass(
            config = AiKeyConfig(geminiKey = "gem_test"),
            draftTopic = draft,
        ).getOrThrow()
        assertEquals(72, audit.semanticConfidence)
        assertTrue(audit.rewardScore <= 78) // Hard semantic gate caps score <= 78 when crucial precondition is missing!
        assertEquals(1, audit.missingCrucialConcepts.size)
    }

    @Test
    fun `normalizeForSpeech generically handles Unicode digits, arbitrary powers, and code operators`() {
        val spoken = AiTutorClient.normalizeForSpeech(
            "For n = १०^१२ or 2^k and n^4, O(V * E) with a != b && c >= d => i++ and j--, dp[i][j], ConcurrentHashMap, array--so.",
        )
        assertTrue(spoken.contains("10 to the power 12"))
        assertTrue(spoken.contains("2 to the power k"))
        assertTrue(spoken.contains("n to the power 4"))
        assertTrue(spoken.contains("Big O of V times E"))
        assertTrue(spoken.contains("not equal to"))
        assertTrue(spoken.contains(" and "))
        assertTrue(spoken.contains("greater than or equal to"))
        assertTrue(spoken.contains("implies"))
        assertTrue(spoken.contains("i plus plus"))
        assertTrue(spoken.contains("j minus minus"))
        assertTrue(spoken.contains("dp of i of j"))
        assertTrue(spoken.contains("Concurrent Hash Map"))
        assertTrue(spoken.contains("array--so"))
    }

    @Test
    fun `AdaptiveTtsPacer dynamically widens on 429 and converges to sweet spot on successes`() {
        val pacer = AdaptiveTtsPacer(initialDelayMs = 800L, minDelayMs = 400L, maxDelayMs = 15_000L)
        assertEquals(800L, pacer.currentDelayMs())

        // Server supplies Retry-After = 5s -> pacer honors 5s cooldown, widens interval & sets safe floor
        val cooldown = pacer.recordRateLimit(retryAfterMs = 5_000L)
        assertEquals(5_000L, cooldown)
        assertEquals(2_000L, pacer.currentDelayMs())
        assertEquals(1_400L, pacer.floorDelayMs())

        // 3 consecutive successes probe faster by 300ms
        pacer.recordSuccess()
        pacer.recordSuccess()
        assertEquals(1_700L, pacer.recordSuccess())

        // Next 3 successes probe down to the learned safe floor (1_400ms) and don't drop below it immediately
        pacer.recordSuccess()
        pacer.recordSuccess()
        assertEquals(1_400L, pacer.recordSuccess())
    }

    @Test
    fun `preloadDeterministicSlides dynamically adapts across 429 Retry-After without dropping slides`() = runTest {
        val validWav = ByteArray(16).apply {
            this[0] = 'R'.code.toByte()
            this[1] = 'I'.code.toByte()
            this[2] = 'F'.code.toByte()
            this[3] = 'F'.code.toByte()
        }
        val wavB64 = java.util.Base64.getEncoder().encodeToString(validWav)
        val okBody = """{"steps":[{"type":"model_output","content":[{"type":"audio","data":"$wavB64"}]}]}"""

        // Slide 1: both TTS models hit 429 with Retry-After: 4 on first attempt, then primary succeeds on retry!
        geminiServer.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "4").setBody("""{"error":{"message":"RPM limit"}}"""))
        geminiServer.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "4").setBody("""{"error":{"message":"RPM limit"}}"""))
        geminiServer.enqueue(MockResponse().setResponseCode(200).setBody(okBody))
        // Slide 2: succeeds immediately on first try
        geminiServer.enqueue(MockResponse().setResponseCode(200).setBody(okBody))

        val pacer = AdaptiveTtsPacer(initialDelayMs = 800L)
        val recordedDelays = mutableListOf<Long>()
        val cached = client.preloadDeterministicSlides(
            config = AiKeyConfig(geminiKey = "gem_test"),
            slideTexts = listOf("Slide one intro", "Slide two trace"),
            hinglish = true,
            pacer = pacer,
            delayFn = { ms -> recordedDelays.add(ms) },
        )

        assertEquals(2, cached)
        assertTrue(recordedDelays.contains(4_000L)) // Honored server Retry-After cooldown
        assertTrue(recordedDelays.last() >= 2_000L) // Widened dynamic pacing before Slide 2
    }

    @Test
    fun `synthesizeNaturalSpeech retries live 429 and rejects corrupt non-RIFF audio`() = runTest {
        val corruptB64 = java.util.Base64.getEncoder().encodeToString("NOT_A_WAV_FILE".toByteArray())
        val validWav = ByteArray(16).apply {
            this[0] = 'R'.code.toByte()
            this[1] = 'I'.code.toByte()
            this[2] = 'F'.code.toByte()
            this[3] = 'F'.code.toByte()
        }
        val validB64 = java.util.Base64.getEncoder().encodeToString(validWav)

        // Attempt 1: both models 429; Attempt 2: primary returns valid RIFF WAV
        geminiServer.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "3").setBody("""{"error":{"message":"Quota"}}"""))
        geminiServer.enqueue(MockResponse().setResponseCode(429).addHeader("Retry-After", "3").setBody("""{"error":{"message":"Quota"}}"""))
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"steps":[{"type":"model_output","content":[{"type":"audio","data":"$validB64"}]}]}""",
            ),
        )
        val liveRes = client.synthesizeNaturalSpeech(
            config = AiKeyConfig(geminiKey = "gem_test"),
            rawText = "Live doubt answer",
            hinglish = true,
            maxRateLimitRetries = 1,
            delayFn = { },
        )
        assertTrue(liveRes.isSuccess)
        assertEquals(16, liveRes.getOrThrow().size)

        // Corrupt non-RIFF payload must fail cleanly instead of polluting disk cache
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"steps":[{"type":"model_output","content":[{"type":"audio","data":"$corruptB64"}]}]}""",
            ),
        )
        val corruptRes = client.synthesizeNaturalSpeech(
            config = AiKeyConfig(geminiKey = "gem_test"),
            rawText = "Corrupt audio check",
            hinglish = false,
            delayFn = { },
        )
        assertTrue(corruptRes.isFailure)
    }

    @Test
    fun `simulateStudentAndRefineMasterclass rejects off-topic drift via topicFocusScore gate`() = runTest {
        geminiServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"candidates":[{"content":{"parts":[{"text":"{\"beginnerScore\":92,\"interviewerScore\":90,\"semanticConfidence\":91,\"topicFocusScore\":65,\"rewardScore\":88,\"missingCrucialConcepts\":[],\"offTopicDriftIssues\":[\"Frames 5-8 drifted into teaching full Binary Search implementation instead of staying focused on Big-O\"],\"redraftDirective\":\"Keep O(log n) Binary Search example to 1 sentence with sorted precondition and focus on Big-O growth analysis.\",\"fixesApplied\":[\"Flagged off-topic Binary Search tangent\"],\"improvedUseCaseEn\":\"Big-O measures growth rate.\",\"improvedAltBody\":\"Compare counting steps as input doubles.\",\"improvedSimple\":\"Big-O tracks worst-case growth as n scales.\",\"improvedTypedAltExample\":\"10 vs 1,000,000 items.\"}"}]}}]}""",
            ),
        )
        val dummyAnim = com.ankitatutor.android.data.model.AnimationSpec(
            title = "Anim",
            kind = "row",
            frames = listOf(com.ankitatutor.android.data.model.AnimationFrame("Cap", listOf("1", "2", "3"))),
        )
        val dummyMcq = com.ankitatutor.android.data.model.McqItem("Q", listOf("A", "B"), 0, "E")
        val draft = com.ankitatutor.android.data.model.TeacherTopic(
            id = "bigo",
            title = "Big-O",
            pillar = "DSA",
            day = 1,
            goal = "Complexity",
            step1 = com.ankitatutor.android.data.model.LessonStep("S1", "B1"),
            animation = dummyAnim,
            check = com.ankitatutor.android.data.model.CrossQuestionSpec("Q", listOf("A", "B"), 0, "E", "Alt", "B", dummyAnim, dummyMcq, "S", dummyMcq),
            step2 = com.ankitatutor.android.data.model.LessonStep("S2", "B2"),
            typed = com.ankitatutor.android.data.model.TypedExplainSpec("P", emptyList(), "M", "A", "R"),
        )
        val audit = client.simulateStudentAndRefineMasterclass(
            config = AiKeyConfig(geminiKey = "gem_test"),
            draftTopic = draft,
        ).getOrThrow()
        assertEquals(65, audit.topicFocusScore)
        assertEquals(1, audit.offTopicDriftIssues.size)
        assertTrue(audit.rewardScore <= 78) // Hard anti-drift gate caps score <= 78!
    }
}
