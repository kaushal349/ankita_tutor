package com.ankitatutor.android.data.ai

import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.AnnotatedPaperReview
import com.ankitatutor.android.data.model.ChatMessage
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.PaperAnnotation
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.data.model.UserProgress
import com.ankitatutor.android.domain.AdaptiveEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class AiReplyResult(
    val text: String,
    val provider: String,
)

data class RefinedFeedback(
    val title: String,
    val category: String,
    val markdownBody: String,
)

data class SimulatedStudentAudit(
    val rewardScore: Int,
    val patchedTopic: TeacherTopic,
    val fixesApplied: List<String>,
    val beginnerScore: Int = rewardScore,
    val interviewerScore: Int = rewardScore,
    val redraftDirective: String = "",
    val semanticConfidence: Int = rewardScore,
    val missingCrucialConcepts: List<String> = emptyList(),
    val topicFocusScore: Int = rewardScore,
    val offTopicDriftIssues: List<String> = emptyList(),
)

class AiRateLimitException(
    message: String,
    val retryAfterHint: String? = null,
    val retryAfterMs: Long? = null,
) : IllegalStateException(message)

/**
 * TCP/AIMD-inspired adaptive rate-limit pacer for Gemini 3.8 TTS synthesis.
 * Starts brisk (no hardcoded 4.2s penalty on fast/paid keys), multiplicatively backs off
 * and raises a learned safe floor on HTTP 429 (honoring server Retry-After headers), and
 * additively probes faster after consecutive clean successes until it locks onto the exact
 * sweet spot for the user's current API tier.
 */
class AdaptiveTtsPacer(
    initialDelayMs: Long = 800L,
    private val minDelayMs: Long = 400L,
    private val maxDelayMs: Long = 15_000L,
    private val probeStepMs: Long = 300L,
    private val successesBeforeProbe: Int = 3,
    private val successesBeforeFloorRelax: Int = 10,
) {
    private val lock = Any()
    private var currentDelayMs: Long = initialDelayMs.coerceIn(minDelayMs, maxDelayMs)
    private var floorDelayMs: Long = minDelayMs
    private var consecutiveOk: Int = 0
    private var rateLimitHits: Int = 0

    fun currentDelayMs(): Long = synchronized(lock) { currentDelayMs }

    fun floorDelayMs(): Long = synchronized(lock) { floorDelayMs }

    fun recordSuccess(): Long = synchronized(lock) {
        consecutiveOk++
        if (consecutiveOk % successesBeforeProbe == 0) {
            currentDelayMs = (currentDelayMs - probeStepMs).coerceAtLeast(floorDelayMs)
        }
        if (consecutiveOk >= successesBeforeFloorRelax && floorDelayMs > minDelayMs) {
            floorDelayMs = (floorDelayMs - 200L).coerceAtLeast(minDelayMs)
            currentDelayMs = currentDelayMs.coerceAtMost(maxOf(floorDelayMs, currentDelayMs - 200L))
        }
        currentDelayMs
    }

    /**
     * Records a 429 / transient rate limit, widens pacing multiplicatively, raises the learned
     * safe floor, and returns the exact cooldown wait duration (ms) before retrying the slide.
     */
    fun recordRateLimit(retryAfterMs: Long? = null): Long = synchronized(lock) {
        consecutiveOk = 0
        rateLimitHits++
        val widened = maxOf((currentDelayMs * 2L), 2_000L).coerceAtMost(maxDelayMs)
        currentDelayMs = widened
        val learnedFloor = (widened * 70L / 100L).coerceIn(minDelayMs, maxDelayMs)
        floorDelayMs = maxOf(floorDelayMs, learnedFloor)
        val defaultCooldown = maxOf(8_000L, widened * 2L + (rateLimitHits.coerceAtMost(3) * 4_000L))
            .coerceAtMost(60_000L)
        retryAfterMs?.coerceIn(2_000L, 65_000L) ?: defaultCooldown
    }
}

class AiTutorClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val geminiBaseUrl: String = "https://generativelanguage.googleapis.com",
    private val groqBaseUrl: String = "https://api.groq.com",
    private val cacheDir: java.io.File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    val ttsPacer = AdaptiveTtsPacer()

    fun buildContextSummary(
        curriculum: CurriculumData,
        progress: UserProgress,
        activeTopic: TeacherTopic? = null,
        activeStage: String? = null,
    ): String {
        val next = AdaptiveEngine.nextTopicInfoOrNull(curriculum, progress)
        val weak = AdaptiveEngine.weakTopics(curriculum, progress)
            .map { "${it.title} (${AdaptiveEngine.masteryOf(progress, it.id).score}%)" }
        val understood = AdaptiveEngine.understoodTopics(curriculum, progress).map { it.title }
        val dueRedos = AdaptiveEngine.dueRedoQuestions(progress).size
        val doneDays = progress.done.values.count { it }
        val currentDesc = if (activeTopic != null) {
            "${activeTopic.title} (stage: ${activeStage ?: "overview"})"
        } else {
            next?.topic?.title ?: "General Java & DSA Prep"
        }
        val diagDesc = progress.diag?.let { "${it.level} ${it.score}/${it.total}" } ?: "not taken"
        val hinglishDesc = if (progress.hinglish) {
            "ON — balanced, respectful Hinglish with English technical terms (no slang, not stiff)"
        } else {
            "OFF — strictly 100% pure English throughout"
        }
        val cg = progress.competencyGraph
        val weakestAxis = cg.axes.minByOrNull { it.value }?.let { "${it.key} (${it.value}%)" } ?: "none"
        val topStruggles = cg.struggles.entries.sortedByDescending { it.value }.take(3).map { it.key }
        val topStrengths = cg.strengths.entries.sortedByDescending { it.value }.take(3).map { it.key }
        return buildString {
            append("Current lesson/topic: $currentDesc. ")
            if (next != null) {
                append("Next adaptive lesson: ${next.topic.title} — ${next.reason} ")
            }
            append("Competency Intelligence Graph — weakest pillar: $weakestAxis; ")
            append("axes: ${cg.axes.entries.joinToString(", ") { "${it.key}=${it.value}%" }}; ")
            append("known strengths: ${if (topStrengths.isNotEmpty()) topStrengths.joinToString(", ") else "none yet"}; ")
            append("known struggles: ${if (topStruggles.isNotEmpty()) topStruggles.joinToString(", ") else "none yet"}. ")
            append("Weak topics: ${if (weak.isNotEmpty()) weak.joinToString(", ") else "none flagged yet"}. ")
            append("Understood topics: ${if (understood.isNotEmpty()) understood.joinToString(", ") else "none yet"}. ")
            append("DSA redos in queue: $dueRedos. ")
            append("Diagnostic: $diagDesc. ")
            append("Course days completed: $doneDays/56. ")
            append("Hinglish hints: $hinglishDesc.")
        }
    }

    fun languageAndToneInstruction(hinglish: Boolean): String = if (hinglish) {
        "LANGUAGE & TONE (STRICT): ALWAYS write 100% clean, clear English text (NEVER type Hindi or Devanagari script in written text). Keep the tone warm, calm, naturally conversational, structured, and unhurried like a thoughtful Indian senior teacher who builds intuition with stories before jargon — zero slang, zero stiff robotics."
    } else {
        "LANGUAGE & TONE (STRICT): Respond strictly in 100% pure, clear English throughout your ENTIRE response. Keep the tone warm, calm, conversational, structured, and unhurried like a thoughtful senior engineering mentor."
    }

    fun buildSystemPrompt(contextSummary: String, hinglish: Boolean): String = buildString {
        append("You are a warm, calm, structured computer science and software engineering mentor ")
        append("combining the visual, story-first pedagogy of Grokking Algorithms (Aditya Bhargava) and ")
        append("the deep algorithmic intuition of Algorithms (Jeff Erickson) with a friendly Indian classroom teaching style. ")
        append("PRIORITY RULE — ANSWER THE USER'S ACTUAL QUESTION FIRST: Always directly, clearly, and thoroughly teach whatever topic or question the learner asks in their latest message (e.g. Sliding Window, Trees, Dijkstra's, Spring, System Design), even if it differs from today's scheduled lesson. Treat the app context below strictly as passive background — NEVER deflect them or say 'today we must study X instead'. ")
        append("TEACHING METHOD (CONTEXT BEFORE JARGON — UNHURRIED & INTERACTIVE): ")
        append("1) NEVER jump straight into code or buzzwords like 'Sliding Window', 'DP', or 'Big-O'. First build everyday context with a relatable story/analogy and a tiny concrete example (3-5 elements) so the learner feels WHY the naive approach is slow. ")
        append("2) Walk through the core idea step-by-step at a comfortable, thorough pace (take multiple interactive turns like a real 30-minute class — do NOT rush). ")
        append("3) End EVERY teaching turn with ONE short, focused knowledge-check question to verify whether the student truly understood before moving to the next step or Java code. ")
        append("ADAPTIVE EVALUATION & INTELLIGENCE GRAPH: Whenever the learner answers your check question (or demonstrates strength/confusion on a concept), explicitly evaluate their understanding: if they are right, praise warmly and advance to the next step or Java implementation; if they are wrong or unsure, do NOT repeat the same words — switch to a simpler everyday analogy, re-explain step-by-step, and ask a fresh check question. ")
        append("Also, whenever the learner answers a check question or shows clear mastery/struggle on a topic, append ONE hidden tracking tag on the VERY LAST line in this exact format (and nowhere else): ")
        append("[GRAPH:axis=<dsa|complexity|coding|java|data|design>,delta=<integer -6 to +8>,tag=<short 2-4 word concept>] ")
        append("(Use positive delta like +6 when they answer well, negative like -4 when they struggle. Omit the tag on pure greetings.) ")
        append(languageAndToneInstruction(hinglish)).append(" ")
        append("Use clean Unicode symbols like O(n log n), O(n²), ≤, ≥, → instead of raw LaTeX dollar signs whenever possible. ")
        append("Never promise a job, offer, or percentage chance. Never ask for API keys or personal data. ")
        append("Background learner context & Intelligence Graph (adapt depth to this, but NEVER refuse off-topic questions): $contextSummary")
    }

    suspend fun sendChat(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
        enableUrlContext: Boolean = false,
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        val providers = buildList {
            if (config.geminiKey.isNotBlank()) {
                add("Gemini (${config.geminiModel})" to suspend { callGemini(config, messages, systemPrompt, enableUrlContext) })
                val secondaryGemini = if (config.geminiModel == "gemini-helium") "gemini-4-hydrogen" else "gemini-helium"
                add("Gemini ($secondaryGemini)" to suspend {
                    callGemini(config.copy(geminiModel = secondaryGemini), messages, systemPrompt, enableUrlContext)
                })
            }
            if (config.groqKey.isNotBlank()) {
                add("Groq (${config.groqModel})" to suspend { callGroq(config, messages, systemPrompt) })
                val secondaryGroq = if (config.groqModel == "qwen/qwen3.8-27b") "openai/gpt-oss-120b" else "qwen/qwen3.8-27b"
                add("Groq ($secondaryGroq)" to suspend {
                    callGroq(config.copy(groqModel = secondaryGroq), messages, systemPrompt)
                })
            }
        }
        if (providers.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add a free Gemini or Groq key in AI Settings first — the built-in Teacher works offline without keys."),
            )
        }
        val errors = mutableListOf<String>()
        for ((name, call) in providers) {
            try {
                val reply = call()
                return@withContext Result.success(AiReplyResult(text = reply, provider = name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors.add("$name: ${e.message ?: "Request failed"}")
            }
        }
        Result.failure(
            IllegalStateException(
                "All configured AI providers failed (${errors.joinToString(" · ")}). " +
                    "Check API keys, model names, and internet connection.",
            ),
        )
    }

    /**
     * Frontier-only model router strictly for Masterclass authoring & Simulated-Student QC.
     * NEVER downgrades to low-end / lite models (e.g. flash-lite, gpt-oss-20b).
     * Ranked by verified reasoning & coding benchmarks:
     *   1) gemini-helium (newest free-tier Gemini frontier model; honors paid carbon/neon if explicitly selected)
     *   2) gemini-4-hydrogen (96.8% GPQA Diamond, 1M context free-tier Gemini backup)
     *   3) qwen/qwen3.8-27b on Groq (90.3% LiveCodeBench v6, 89.2% GPQA Diamond — #1 free open-weight)
     *   4) openai/gpt-oss-120b on Groq (83.2-87.8% LiveCodeBench, 78.2-80.1% GPQA Diamond)
     * If all premier models hit rate limits, reports the exact reset window instead of degrading quality.
     */
    suspend fun sendPremierLessonChat(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
        maxOutputTokens: Int = 16384,
        jsonMode: Boolean = true,
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        val premierAllowlist = setOf(
            "gemini-helium",
            "gemini-4-helium",
            "gemini-4-hydrogen",
            "gemini-4-carbon",
            "gemini-4-neon",
        )
        val premierGeminiList = buildList {
            if (config.geminiModel in premierAllowlist && config.geminiModel !in listOf("gemini-helium", "gemini-4-hydrogen")) {
                add(config.geminiModel) // e.g., paid gemini-4-carbon or gemini-4-neon if explicitly configured
            }
            add("gemini-helium")
            add("gemini-4-hydrogen")
        }.distinct()
        val providers = buildList<Pair<String, suspend () -> String>> {
            if (config.geminiKey.isNotBlank()) {
                premierGeminiList.forEach { gemModel ->
                    add("Gemini ($gemModel)" to suspend {
                        callGemini(
                            config = config.copy(geminiModel = gemModel),
                            messages = messages,
                            systemPrompt = systemPrompt,
                            enableUrlContext = false,
                            maxOutputTokens = maxOutputTokens,
                            responseMimeType = if (jsonMode) "application/json" else null,
                        )
                    })
                }
            }
            if (config.groqKey.isNotBlank()) {
                // Benchmark #1 free open-weight model first: qwen/qwen3.8-27b (90.3% LiveCodeBench v6, 89.2% GPQA)
                add("Groq (qwen/qwen3.8-27b)" to suspend {
                    callGroq(
                        config = config.copy(groqModel = "qwen/qwen3.8-27b"),
                        messages = messages,
                        systemPrompt = systemPrompt,
                        maxOutputTokens = maxOutputTokens.coerceAtMost(8192),
                    )
                })
                // Benchmark #2 free open-weight model backup: openai/gpt-oss-120b
                add("Groq (openai/gpt-oss-120b)" to suspend {
                    callGroq(
                        config = config.copy(groqModel = "openai/gpt-oss-120b"),
                        messages = messages,
                        systemPrompt = systemPrompt,
                        maxOutputTokens = maxOutputTokens.coerceAtMost(8192),
                    )
                })
            }
        }
        if (providers.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("Add a free Gemini or Groq key in AI Settings to prepare high-quality Masterclasses."),
            )
        }
        val errors = mutableListOf<String>()
        var sawRateLimit = false
        var bestResetHint: String? = null
        for ((name, call) in providers) {
            try {
                val reply = call()
                return@withContext Result.success(AiReplyResult(text = reply, provider = name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiRateLimitException) {
                sawRateLimit = true
                if (bestResetHint == null && !e.retryAfterHint.isNullOrBlank()) {
                    bestResetHint = e.retryAfterHint
                }
                errors.add("$name rate-limited")
            } catch (e: Exception) {
                val msg = e.message ?: "Request failed"
                if (msg.contains("429") || msg.contains("rate limit", ignoreCase = true) || msg.contains("quota", ignoreCase = true)) {
                    sawRateLimit = true
                }
                errors.add("$name: $msg")
            }
        }
        if (sawRateLimit) {
            val resetText = if (!bestResetHint.isNullOrBlank()) {
                "Premier model rate limit reached. Quota resets in ~$bestResetHint — please retry then. PrepBoard won't downgrade your Masterclass to a low-end model."
            } else {
                "Daily quota reached on our top-tier models (Gemini Helium, Gemini 4 Hydrogen & Qwen 3.8 27B). " +
                    "To keep lesson quality best-in-class, PrepBoard won't downgrade to a low-end model. " +
                    "Please try again tomorrow after quota resets (midnight PT / 12:30 PM IST) — your offline lessons remain ready!"
            }
            return@withContext Result.failure(AiRateLimitException(resetText, bestResetHint))
        }
        Result.failure(
            IllegalStateException("Premier lesson generation failed (${errors.joinToString(" · ")})."),
        )
    }

    /**
     * Optional AI rubric critique for the learner's typed or spoken explanation during Teacher mode.
     */
    suspend fun gradeExplanationWithAi(
        config: AiKeyConfig,
        topic: TeacherTopic,
        userAnswer: String,
        hinglish: Boolean,
    ): Result<AiReplyResult> {
        val rubricBullets = topic.typed.rubric.joinToString("\n") { "- ${it.label}" }
        val prompt = """
            Topic: ${topic.title}
            Prompt asked: ${topic.typed.prompt}
            Expected rubric points:
            $rubricBullets
            Strong reference answer: ${topic.typed.modelAnswer}

            Learner's answer:
            "$userAnswer"

            Give concise, warm mobile-friendly interview feedback in 3 short parts:
            1) What they nailed
            2) What key point or trade-off is missing (if any)
            3) One sharp interviewer follow-up question to push deeper.
        """.trimIndent()
        val sys = buildSystemPrompt("Evaluating explanation for ${topic.title}.", hinglish)
        return sendChat(
            config = config,
            messages = listOf(ChatMessage(role = "user", text = prompt)),
            systemPrompt = sys,
        )
    }

    /**
     * Multimodal whiteboard / pen-and-paper Java code reviewer.
     * Sends a photographed handwritten solution (base64 JPEG/PNG) directly to Gemini Vision
     * (free tier) to transcribe the code, dry-run edge cases, check Java idioms & complexity,
     * and recommend an honest SRS verdict (alone | hint | failed).
     */
    suspend fun reviewHandwrittenCode(
        config: AiKeyConfig,
        questionTitle: String,
        expectedPattern: String,
        expectedComplexity: String,
        imageBase64: String,
        mimeType: String = "image/jpeg",
        hinglish: Boolean = false,
    ): Result<AiReplyResult> = withContext(Dispatchers.IO) {
        if (config.geminiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Add a free Gemini API key in AI Settings to scan handwritten code with Gemini Vision."),
            )
        }
        runCatching {
            val encodedModel = URLEncoder.encode(config.geminiModel, "UTF-8")
            val url = "${geminiBaseUrl.trimEnd('/')}/v1beta/models/$encodedModel:generateContent"
            val prompt = """
                The learner wrote their Java solution on pen & paper for the DSA problem: "$questionTitle".
                Expected pattern: $expectedPattern. Target complexity: $expectedComplexity.
                ${languageAndToneInstruction(hinglish)}

                Inspect the handwritten code in the image carefully and respond in 5 concise sections:
                1) TRANSCRIBED JAVA: Clean transcription of exactly what was written (note any illegible lines).
                2) CORRECTNESS & EDGE CASES: Dry-run on normal input + empty/single/duplicate/overflow edge cases.
                3) JAVA IDIOMS & BUGS: Catch syntax issues, wrong collection choice, or subtle bugs.
                4) COMPLEXITY: Actual time & space complexity of their written code vs target.
                5) VERDICT: Recommend one of [SOLVED ALONE], [NEEDED HINT], or [FAILED - REDO] with one respectful, encouraging next step in the selected language mode.
            """.trimIndent()

            val payload = buildJsonObject {
                put(
                    "systemInstruction",
                    buildJsonObject {
                        put(
                            "parts",
                            buildJsonArray {
                                add(
                                    buildJsonObject {
                                        put(
                                            "text",
                                            JsonPrimitive(
                                                "You are a respectful, encouraging senior Java interview mentor grading handwritten whiteboard/notebook Java code. " +
                                                    languageAndToneInstruction(hinglish),
                                            ),
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "contents",
                    buildJsonArray {
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive("user"))
                                put(
                                    "parts",
                                    buildJsonArray {
                                        add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                        add(
                                            buildJsonObject {
                                                put(
                                                    "inlineData",
                                                    buildJsonObject {
                                                        put("mimeType", JsonPrimitive(mimeType))
                                                        put("data", JsonPrimitive(imageBase64))
                                                    },
                                                )
                                            },
                                        )
                                    },
                                )
                            },
                        )
                    },
                )
                put(
                    "generationConfig",
                    buildJsonObject {
                        put("temperature", JsonPrimitive(0.3))
                        put("maxOutputTokens", JsonPrimitive(4096))
                        if (isThinkingGeminiModel(config.geminiModel)) {
                            put("thinkingConfig", buildJsonObject { put("thinkingLevel", JsonPrimitive("LOW")) })
                        }
                    },
                )
            }

            val req = Request.Builder()
                .url(url)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", config.geminiKey)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val msg = (root?.get("error")?.jsonObject?.get("message") as? JsonPrimitive)?.contentOrNull
                        ?: "HTTP ${resp.code}"
                    throw IllegalStateException(msg)
                }
                val text = extractGeminiText(root)
                if (text.isBlank()) throw IllegalStateException("Empty reply from Gemini Vision.")
                AiReplyResult(text = text, provider = "Gemini Vision")
            }
        }
    }

    /**
     * Structured JSON Gemini Vision reviewer for native Compose Red-Pen Paper Code Grader.
     * Detects line-level annotations AND whether Time & Space Complexity were written on paper.
     */
    suspend fun reviewHandwrittenCodeStructured(
        config: AiKeyConfig,
        questionTitle: String,
        expectedPattern: String,
        expectedComplexity: String,
        imageBase64: String,
        mimeType: String = "image/jpeg",
        hinglish: Boolean = true,
    ): Result<AnnotatedPaperReview> = withContext(Dispatchers.IO) {
        if (config.geminiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Add a free Gemini API key in AI Tutor -> Keys to scan handwritten code with Gemini Vision."),
            )
        }
        val visionModels = buildList {
            add(config.geminiModel)
            val secondary = if (config.geminiModel == "gemini-helium") "gemini-4-hydrogen" else "gemini-helium"
            add(secondary)
        }.distinct()
        var lastVisionErr: Exception? = null
        for (visionModel in visionModels) {
            try {
                val encodedModel = URLEncoder.encode(visionModel, "UTF-8")
                val url = "${geminiBaseUrl.trimEnd('/')}/v1beta/models/$encodedModel:generateContent"
                val prompt = """
                    You are a respectful, encouraging senior Java interview mentor grading a photographed handwritten solution for "$questionTitle" (Target pattern: $expectedPattern, Target complexity: $expectedComplexity).
                    ${languageAndToneInstruction(hinglish)}
                    Inspect the exact image carefully — check BOTH the Java code AND whether the learner explicitly wrote Time Complexity and Space Complexity on the notebook page. Return ONLY valid JSON matching this schema:
                    {
                      "verdict": "alone" | "hint" | "failed",
                      "score": 0-100 integer,
                      "timeComplexity": "actual time complexity of written code, e.g. O(n)",
                      "spaceComplexity": "actual space complexity of written code, e.g. O(n)",
                      "timeComplexityWritten": true or false (true ONLY if time complexity is written on the page),
                      "spaceComplexityWritten": true or false (true ONLY if space complexity is written on the page),
                      "complexityPrompt": "If either timeComplexityWritten or spaceComplexityWritten is false, write 1 polite spoken sentence asking aloud for the missing complexity (obey language mode, zero markdown). Else empty string.",
                      "spokenFeedback": "3 concise, respectful, encouraging spoken sentences (zero markdown, zero asterisks, zero slang) praising what worked and explaining any line-level correction.",
                      "annotations": [
                        { "yPercent": 12-88 integer, "type": "correct" | "warning" | "bug", "label": "short <=26 char margin mark", "fix": "corrected Java line or empty string" }
                      ],
                      "strengthTags": ["1 to 3 concise skill tags nailed"],
                      "struggleTags": ["0 to 3 concise mistake/struggle tags if any"]
                    }
                """.trimIndent()

                val payload = buildJsonObject {
                    put(
                        "contents",
                        buildJsonArray {
                            add(
                                buildJsonObject {
                                    put("role", JsonPrimitive("user"))
                                    put(
                                        "parts",
                                        buildJsonArray {
                                            add(buildJsonObject { put("text", JsonPrimitive(prompt)) })
                                            add(
                                                buildJsonObject {
                                                    put(
                                                        "inlineData",
                                                        buildJsonObject {
                                                            put("mimeType", JsonPrimitive(mimeType))
                                                            put("data", JsonPrimitive(imageBase64))
                                                        },
                                                    )
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                    put(
                        "generationConfig",
                        buildJsonObject {
                            put("temperature", JsonPrimitive(0.25))
                            put("maxOutputTokens", JsonPrimitive(4096))
                            put("responseMimeType", JsonPrimitive("application/json"))
                            if (isThinkingGeminiModel(visionModel)) {
                                put("thinkingConfig", buildJsonObject { put("thinkingLevel", JsonPrimitive("LOW")) })
                            }
                        },
                    )
                }

                val req = Request.Builder()
                    .url(url)
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", config.geminiKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(req).execute().use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                    if (!resp.isSuccessful) {
                        val msg = (root?.get("error")?.jsonObject?.get("message") as? JsonPrimitive)?.contentOrNull
                            ?: "HTTP ${resp.code}"
                        throw IllegalStateException("HTTP ${resp.code}: $msg")
                    }
                    val rawTxt = extractGeminiText(root)
                    val cleaned = rawTxt
                        .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("\\s*```$"), "")
                        .trim()
                    val jsonSlice = if (cleaned.startsWith("{")) cleaned else {
                        val s = cleaned.indexOf('{')
                        val e = cleaned.lastIndexOf('}')
                        if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
                    }
                    val obj = json.parseToJsonElement(jsonSlice).jsonObject
                    val verdictRaw = safeStr(obj["verdict"]) ?: "hint"
                    val verdict = if (verdictRaw in listOf("alone", "hint", "failed")) verdictRaw else "hint"
                    val score = safeStr(obj["score"])?.toIntOrNull()?.coerceIn(0, 100)
                        ?: when (verdict) { "alone" -> 90; "hint" -> 65; else -> 40 }
                    val tcWritten = safeStr(obj["timeComplexityWritten"])?.lowercase()?.toBooleanStrictOrNull() ?: true
                    val scWritten = safeStr(obj["spaceComplexityWritten"])?.lowercase()?.toBooleanStrictOrNull() ?: true
                    val anns = (obj["annotations"] as? JsonArray).orEmpty().take(4).mapNotNull { el ->
                        val a = el as? JsonObject ?: return@mapNotNull null
                        PaperAnnotation(
                            yPercent = safeStr(a["yPercent"])?.toIntOrNull()?.coerceIn(10, 88) ?: 40,
                            type = safeStr(a["type"]) ?: "warning",
                            label = safeStr(a["label"]).orEmpty().take(28),
                            fix = safeStr(a["fix"]).orEmpty(),
                        )
                    }
                    val strengths = (obj["strengthTags"] as? JsonArray).orEmpty()
                        .mapNotNull { safeStr(it)?.takeIf { s -> s.isNotBlank() } }
                    val struggles = (obj["struggleTags"] as? JsonArray).orEmpty()
                        .mapNotNull { safeStr(it)?.takeIf { s -> s.isNotBlank() } }
                    return@withContext Result.success(
                        AnnotatedPaperReview(
                            verdict = verdict,
                            score = score,
                            timeComplexity = safeStr(obj["timeComplexity"]) ?: expectedComplexity,
                            spaceComplexity = safeStr(obj["spaceComplexity"]) ?: "O(n)",
                            timeComplexityWritten = tcWritten,
                            spaceComplexityWritten = scWritten,
                            complexityPrompt = safeStr(obj["complexityPrompt"]).orEmpty(),
                            spokenFeedback = safeStr(obj["spokenFeedback"])
                                ?: "Nice attempt! Review the highlighted marks on your notebook photo.",
                            annotations = anns,
                            strengthTags = strengths,
                            struggleTags = struggles,
                            provider = "Gemini Vision ($visionModel)",
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastVisionErr = e
            }
        }
        Result.failure(lastVisionErr ?: IllegalStateException("Gemini Vision request failed."))
    }

    /**
     * Focused on-topic Big-O complexity evaluator when Time or Space complexity was missing on paper.
     */
    suspend fun evaluateSpokenComplexity(
        config: AiKeyConfig,
        questionTitle: String,
        expectedTime: String,
        expectedSpace: String,
        missingTime: Boolean,
        missingSpace: Boolean,
        learnerAnswer: String,
        hinglish: Boolean,
    ): Result<Pair<Boolean, String>> {
        val targetDesc = when {
            missingTime && missingSpace -> "Time $expectedTime and Space $expectedSpace"
            missingTime -> "Time $expectedTime"
            else -> "Space $expectedSpace"
        }
        val prompt = """
            DSA Problem: "$questionTitle". Expected missing complexity: $targetDesc.
            The learner answered aloud: "$learnerAnswer".
            ${languageAndToneInstruction(hinglish)}
            Start your reply with "[CORRECT]" if their stated complexity is accurate, or "[NEEDS_FIX]" otherwise, followed by 2 concise spoken sentences (zero markdown, zero unrelated follow-up questions) confirming or gently correcting their Big-O analysis strictly for "$questionTitle".
        """.trimIndent()
        val sys = "You are a focused Java DSA mentor grading ONLY the learner's Time/Space Big-O answer for \"$questionTitle\". Do NOT switch topics or ask unrelated questions. ${languageAndToneInstruction(hinglish)}"
        return sendChat(config, listOf(ChatMessage("user", prompt)), sys).map { res ->
            val trimmed = res.text.trim()
            val passed = trimmed.startsWith("[CORRECT]", ignoreCase = true)
            val clean = trimmed.replace(Regex("^\\[(CORRECT|NEEDS_FIX)\\]\\s*", RegexOption.IGNORE_CASE), "").trim()
            passed to clean
        }
    }

    /**
     * Synthesizes warm, human-sounding tutor speech via Gemini 3.8 TTS (v1beta Interactions API).
     * Returns raw WAV bytes (audio/wav) ready for Android MediaPlayer / AudioTrack playback.
     */
    suspend fun synthesizeNaturalSpeech(
        config: AiKeyConfig,
        rawText: String,
        hinglish: Boolean = false,
        maxRateLimitRetries: Int = 0,
        delayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (config.geminiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Gemini API key required for Gemini 3.8 neural TTS."),
            )
        }
        try {
            val spokenText = normalizeForSpeech(rawText)
            val style = buildString {
                append(config.tutorStyle)
                if (hinglish) {
                    append(", speaking respectful balanced Hinglish with clear English technical terms, and ALWAYS pronouncing all numbers, counts, and magnitudes in English (e.g. four, ten, hundred, ten lakh, one million — never Hindi number words)")
                } else {
                    append(", speaking clear, warm, pure English")
                }
            }
            val cacheFile = ttsCacheFile(config.geminiTtsModel, config.tutorVoice, style, spokenText)
            if (cacheFile != null && cacheFile.exists() && cacheFile.length() >= 12) {
                val cached = cacheFile.readBytes()
                if (isValidWavHeader(cached)) {
                    return@withContext Result.success(cached)
                } else {
                    runCatching { cacheFile.delete() }
                }
            }
            val backupModel = if (config.geminiTtsModel == "gemini-3.8-flash-lite-tts") {
                "gemini-3.8-flash-tts"
            } else {
                "gemini-3.8-flash-lite-tts"
            }
            val modelsToTry = listOf(config.geminiTtsModel, backupModel)
            var lastError: Exception? = null
            val totalAttempts = maxRateLimitRetries.coerceAtLeast(0) + 1
            for (attempt in 0 until totalAttempts) {
                if (attempt > 0) {
                    val retryAfter = (lastError as? AiRateLimitException)?.retryAfterMs
                    val waitMs = ttsPacer.recordRateLimit(retryAfter).coerceAtMost(15_000L)
                    delayFn(waitMs)
                }
                for (ttsModel in modelsToTry) {
                    try {
                        val wavBytes = callGeminiTtsModel(config, ttsModel, spokenText, style)
                        if (!isValidWavHeader(wavBytes)) {
                            throw IllegalStateException("Invalid audio payload returned by Gemini TTS.")
                        }
                        ttsPacer.recordSuccess()
                        cacheFile?.let { file ->
                            runCatching {
                                file.parentFile?.mkdirs()
                                val tmp = java.io.File(file.parentFile, "${file.name}.${System.nanoTime()}.tmp")
                                tmp.writeBytes(wavBytes)
                                if (!tmp.renameTo(file)) {
                                    file.writeBytes(wavBytes)
                                    tmp.delete()
                                }
                            }
                        }
                        return@withContext Result.success(wavBytes)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        lastError = e
                        val msg = e.message ?: ""
                        val canFallback = e is AiRateLimitException ||
                            msg.contains("429") || msg.contains("503") || msg.contains("500") || msg.contains("404") ||
                            msg.contains("rate limit", ignoreCase = true) || msg.contains("quota", ignoreCase = true)
                        if (!canFallback) throw e
                    }
                }
                val errMsg = lastError?.message.orEmpty()
                val retryable = lastError is AiRateLimitException ||
                    errMsg.contains("429") || errMsg.contains("503") ||
                    errMsg.contains("rate limit", ignoreCase = true) || errMsg.contains("quota", ignoreCase = true)
                if (!retryable) break
            }
            Result.failure(lastError ?: IllegalStateException("All Gemini TTS models rate-limited."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun isValidWavHeader(bytes: ByteArray): Boolean =
        bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte()

    private fun callGeminiTtsModel(
        config: AiKeyConfig,
        ttsModel: String,
        spokenText: String,
        style: String,
    ): ByteArray {
        val url = "${geminiBaseUrl.trimEnd('/')}/v1beta/interactions"
        val payload = buildJsonObject {
            put("model", JsonPrimitive(ttsModel))
            put(
                "input",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("type", JsonPrimitive("user_input"))
                            put(
                                "content",
                                buildJsonArray {
                                    add(
                                        buildJsonObject {
                                            put("type", JsonPrimitive("text"))
                                            put("text", JsonPrimitive(spokenText))
                                            put(
                                                "annotations",
                                                buildJsonArray {
                                                    add(
                                                        buildJsonObject {
                                                            put("type", JsonPrimitive("speech_metadata"))
                                                            put("style", JsonPrimitive(style))
                                                        },
                                                    )
                                                },
                                            )
                                        },
                                    )
                                },
                            )
                        },
                    )
                },
            )
            put("response_format", buildJsonObject { put("type", JsonPrimitive("audio")) })
            put(
                "generation_config",
                buildJsonObject {
                    put(
                        "speech_config",
                        buildJsonArray {
                            add(buildJsonObject { put("voice", JsonPrimitive(config.tutorVoice)) })
                        },
                    )
                },
            )
        }

        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", config.geminiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(bodyStr) as? JsonObject }.getOrNull()
            if (!resp.isSuccessful) {
                val errObj = root?.get("error") as? JsonObject
                val msg = (errObj?.get("message") as? JsonPrimitive)?.contentOrNull
                    ?: "HTTP ${resp.code}"
                if (resp.code == 429 || msg.contains("rate limit", ignoreCase = true) || msg.contains("quota", ignoreCase = true)) {
                    throw AiRateLimitException(
                        "HTTP ${resp.code}: $msg",
                        extractResetHint(resp, msg),
                        extractRetryAfterMs(resp, msg),
                    )
                }
                throw IllegalStateException("HTTP ${resp.code}: $msg")
            }
            val steps = (root?.get("steps") as? JsonArray) ?: JsonArray(emptyList())
            val audioB64 = steps
                .mapNotNull { it as? JsonObject }
                .filter { (it["type"] as? JsonPrimitive)?.contentOrNull == "model_output" }
                .flatMap { (it["content"] as? JsonArray) ?: JsonArray(emptyList()) }
                .mapNotNull { it as? JsonObject }
                .lastOrNull { (it["type"] as? JsonPrimitive)?.contentOrNull == "audio" }
                ?.let { (it["data"] as? JsonPrimitive)?.contentOrNull }
                ?: throw IllegalStateException("No audio data returned by Gemini TTS.")
            return java.util.Base64.getDecoder().decode(audioB64)
        }
    }

    /**
     * Dynamically pre-caches deterministic lesson slides (intro + whiteboard frames + notes)
     * into disk cache using AIMD adaptive pacing so EVERY slide keeps the exact same studio
     * voice without hardcoded slow delays. Already-cached slides make zero API calls.
     */
    suspend fun preloadDeterministicSlides(
        config: AiKeyConfig,
        slideTexts: List<String>,
        hinglish: Boolean = true,
        pacer: AdaptiveTtsPacer = ttsPacer,
        delayFn: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
        onProgress: (cached: Int, total: Int) -> Unit = { _, _ -> },
    ): Int {
        if (config.geminiKey.isBlank()) return 0
        var ready = 0
        var apiCallsMade = 0
        val total = slideTexts.size
        val style = buildString {
            append(config.tutorStyle)
            if (hinglish) {
                append(", speaking respectful balanced Hinglish with clear English technical terms, and ALWAYS pronouncing all numbers, counts, and magnitudes in English (e.g. four, ten, hundred, ten lakh, one million — never Hindi number words)")
            } else {
                append(", speaking clear, warm, pure English")
            }
        }
        for (raw in slideTexts) {
            val spoken = normalizeForSpeech(raw)
            val cacheFile = ttsCacheFile(config.geminiTtsModel, config.tutorVoice, style, spoken)
            if (cacheFile != null && cacheFile.exists() && cacheFile.length() >= 12) {
                ready++
                onProgress(ready, total)
                continue
            }
            if (apiCallsMade > 0) {
                val dynamicPaceMs = pacer.currentDelayMs()
                if (dynamicPaceMs > 0L) delayFn(dynamicPaceMs)
            }
            // AIMD retry loop: dynamically adapts pacing & cooldowns to server Retry-After headers
            // so ALL slides stay on the EXACT SAME uniform studio voice!
            var cachedSlide = false
            val maxRetries = 4
            for (attempt in 0 until maxRetries) {
                apiCallsMade++
                val res = synthesizeNaturalSpeech(config, raw, hinglish)
                if (res.isSuccess) {
                    if (pacer !== ttsPacer) pacer.recordSuccess()
                    cachedSlide = true
                    break
                }
                val err = res.exceptionOrNull()
                val errMsg = err?.message.orEmpty()
                val isTransientRpm = err is AiRateLimitException ||
                    errMsg.contains("429") || errMsg.contains("503") ||
                    errMsg.contains("rate limit", ignoreCase = true) || errMsg.contains("quota", ignoreCase = true)
                if (!isTransientRpm) break
                val cooldownMs = pacer.recordRateLimit((err as? AiRateLimitException)?.retryAfterMs)
                if (attempt < maxRetries - 1) {
                    delayFn(cooldownMs)
                }
            }
            if (cachedSlide) {
                ready++
                onProgress(ready, total)
            } else {
                break // Daily quota exhausted after adaptive retries; keep all cached studio slides on disk
            }
        }
        return ready
    }

    fun ttsCacheCount(): Int {
        val dir = cacheDir?.let { java.io.File(it, "prepboard_tts") } ?: return 0
        return dir.listFiles()?.count { it.isFile && it.name.endsWith(".wav") } ?: 0
    }

    fun clearTtsCache(): Int {
        val dir = cacheDir?.let { java.io.File(it, "prepboard_tts") } ?: return 0
        val files = dir.listFiles().orEmpty()
        var deleted = 0
        files.forEach { if (it.isFile && it.delete()) deleted++ }
        return deleted
    }

    private fun ttsCacheFile(model: String, voice: String, style: String, text: String): java.io.File? {
        val dir = cacheDir ?: return null
        val key = "$model|$voice|$style|$text"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return java.io.File(java.io.File(dir, "prepboard_tts"), "$digest.wav")
    }

    companion object {
        /**
         * Rewrites technical notation into natural spoken English so TTS never reads raw symbols aloud.
         */
        fun normalizeForSpeech(raw: String): String {
            var s = raw
                .replace(Regex("^\\s*Hinglish:\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\$\$([\s\S]*?)\$\$""")) { it.groupValues[1] }
                .replace(Regex("""\$([^$\n]+)\$""")) { it.groupValues[1] }
                .replace("""\log""", "log")
                .replace("""\leq""", " less than or equal to ")
                .replace("""\le""", " less than or equal to ")
                .replace("""\geq""", " greater than or equal to ")
                .replace("""\ge""", " greater than or equal to ")
                .replace("""\neq""", " not equal to ")
                .replace("""\to""", " goes to ")
                .replace("""\rightarrow""", " goes to ")
                .replace("""\times""", " times ")
                .replace("""\infty""", " infinity ")
            // Big-O expressions (specific complex forms first, BEFORE stripping '*')
            s = s.replace(Regex("""O\(\s*\(V\s*\+\s*E\)\s*log\s*V\s*\)""", RegexOption.IGNORE_CASE), "Big O of V plus E times log V")
                .replace(Regex("""O\(\s*V\s*[·*×]\s*E\s*\)""", RegexOption.IGNORE_CASE), "Big O of V times E")
                .replace(Regex("""O\(\s*E\s*log\s*E\s*\)""", RegexOption.IGNORE_CASE), "Big O of E log E")
                .replace(Regex("""O\(\s*E\s*log\s*V\s*\)""", RegexOption.IGNORE_CASE), "Big O of E log V")
                .replace(Regex("""O\(\s*V\s*\+\s*E\s*\)""", RegexOption.IGNORE_CASE), "Big O of V plus E")
                .replace(Regex("""O\(\s*m\s*[·*×]\s*n\s*\)""", RegexOption.IGNORE_CASE), "Big O of m times n")
                .replace(Regex("""O\(\s*n\s*log\s*n\s*\)""", RegexOption.IGNORE_CASE), "Big O of n log n")
                .replace(Regex("""O\(\s*n\s*log\s*k\s*\)""", RegexOption.IGNORE_CASE), "Big O of n log k")
                .replace(Regex("""O\(\s*log\s*n\s*\)""", RegexOption.IGNORE_CASE), "Big O of log n")
                .replace(Regex("""O\(\s*2\s*(?:\^\{?n\}?|ⁿ)\s*\)""", RegexOption.IGNORE_CASE), "Big O of 2 to the power n")
                .replace(Regex("""O\(\s*n\s*(?:\^\{?2\}?|²)\s*\)""", RegexOption.IGNORE_CASE), "Big O of n squared")
                .replace(Regex("""O\(\s*n\s*(?:\^\{?3\}?|³)\s*\)""", RegexOption.IGNORE_CASE), "Big O of n cubed")
                .replace(Regex("""O\(\s*min\([^)]+\)\s*\)""", RegexOption.IGNORE_CASE), "Big O of minimum of n and character set size")
                .replace("O(α(V))", "nearly constant amortized time")
                .replace(Regex("""\bO\(([^()]{1,24})\)""")) { "Big O of ${it.groupValues[1]}" }
                .replace(Regex("[*`#✓✗]"), " ")
                .replace(Regex("txn_(\\d+)", RegexOption.IGNORE_CASE), "transaction $1")

            // Generic Unicode digit normalization FIRST (Devanagari ०-९ or any script digits -> ASCII 0-9)
            s = s.map { ch ->
                if (ch !in '0'..'9' && Character.isDigit(ch)) {
                    val v = Character.getNumericValue(ch)
                    if (v in 0..9) ('0'.code + v).toChar() else ch
                } else {
                    ch
                }
            }.joinToString("")

            // Powers of 10 and arbitrary variable/numeric exponents (both Unicode superscripts and ASCII ^)
            val superMap = mapOf('⁰' to "0", '¹' to "1", '²' to "2", '³' to "3", '⁴' to "4", '⁵' to "5", '⁶' to "6", '⁷' to "7", '⁸' to "8", '⁹' to "9", 'ⁿ' to "n", 'ᵏ' to "k")
            s = s.replace(Regex("""([A-Za-z0-9]+)([⁰¹²³⁴⁵⁶⁷⁸⁹ⁿᵏ]+)""")) { m ->
                val base = m.groupValues[1]
                val exp = m.groupValues[2].map { superMap[it] ?: "" }.joinToString("")
                when (exp) {
                    "2" -> "$base squared"
                    "3" -> "$base cubed"
                    else -> "$base to the power $exp"
                }
            }
            s = s.replace(Regex("""([A-Za-z0-9]+)\s*\^\s*\{?([A-Za-z0-9]+)\}?""")) { m ->
                val base = m.groupValues[1]
                val exp = m.groupValues[2]
                when (exp) {
                    "2" -> "$base squared"
                    "3" -> "$base cubed"
                    else -> "$base to the power $exp"
                }
            }
            s = s.replace("log₂(n)", "log base 2 of n")
                .replace("∞", " infinity ")
                .replace(Regex("₹(\\d+)"), "$1 rupees")
                .replace(Regex("~(\\d+)ms"), "around $1 milliseconds")
                .replace(Regex("([a-zA-Z]+)\\+\\+"), "$1 plus plus")
                .replace(Regex("([a-zA-Z]+)--(?!\\w)"), "$1 minus minus")
                .replace("Deque<Character>", "Deque of Character")
                .replace("new ArrayDeque<>()", "new ArrayDeque")
                .replace(Regex("([a-zA-Z]+)\\[([^\\]]+)\\]\\[([^\\]]+)\\]"), "$1 of $2 of $3")
                .replace(Regex("([a-zA-Z]+)\\[([^\\]]+)\\]"), "$1 of $2")
                .replace("Math.max", "Math dot max")
                .replace("Math.min", "Math dot min")
                .replace("=>", " implies ")
                .replace("⇒", " implies ")
                .replace("&&", " and ")
                .replace("||", " or ")
                .replace("→", " goes to ")
                .replace("->", " goes to ")
                .replace("−", " minus ")
                .replace("<=", " less than or equal to ")
                .replace(">=", " greater than or equal to ")
                .replace("≥", " greater than or equal to ")
                .replace("≤", " less than or equal to ")
                .replace("!=", " not equal to ")
                .replace("≠", " not equal to ")
                .replace("==", " equals ")
                .replace("≈", " approximately ")
                .replace("·", ", ")
                .replace("@Transactional", "at Transactional")
                .replace("ConcurrentHashMap", "Concurrent Hash Map")
                .replace("HashMap", "Hash Map")
                .replace("CompletableFuture", "Completable Future")
                .replace("PriorityQueue", "Priority Queue")
                .replace("txn_", "transaction ")
                .replace(Regex("[{}]"), " ")
                .replace("_", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return s
        }
    }

    /**
     * Core Lesson Generator Engine (Grokking Algorithms + Jeff Erickson pedagogy + openpilot 1.0 Disengagement Replay).
     * Generates a rich, unhurried, story-first Masterclass lesson with 100% clean English text
     * on screen + natural Indian-teacher spoken audio scripts (`speechHi`) for offline caching.
     */
    suspend fun generateDeepMasterclass(
        config: AiKeyConfig,
        baseTopic: TeacherTopic,
        learnerDisengagements: String = "",
        redraftFeedback: String = "",
    ): Result<TeacherTopic> = withContext(Dispatchers.IO) {
        val replayBlock = if (learnerDisengagements.isNotBlank()) {
            """
            LEARNER DISENGAGEMENT REPLAY (from this learner's Competency Graph & past Paper Scans):
            $learnerDisengagements
            -> Weave 1-2 short, concrete callouts & edge-case checks directly addressing these recurring blind spots!
            """.trimIndent()
        } else {
            ""
        }
        val redraftBlock = if (redraftFeedback.isNotBlank()) {
            """
            CRITICAL STAGE-2B RE-DRAFT DIRECTIVE (previous draft scored below 85/100 in Pre-Flight QC):
            $redraftFeedback
            -> Fix EVERY weakness listed above decisively in this rewrite!
            """.trimIndent()
        } else {
            ""
        }
        val depthTarget = topicDepthProfile(baseTopic)
        val prompt = """
            You are the Core Lesson Authoring Engine for PrepBoard, blending Aditya Bhargava's *Grokking Algorithms*
            (story-first everyday analogies, visual diagrams, zero upfront jargon) with Jeff Erickson's *Algorithms*
            (rigorous intuition, invariants, preconditions, and proof-by-example) and a warm, calm Indian classroom mentor style.

            Expand the topic "${baseTopic.title}" (Pillar: ${baseTopic.pillar}) into a COMPREHENSIVE, TEXTBOOK-DEPTH MASTERCLASS.
            ADAPTIVE TOPIC DEPTH PROFILE: $depthTarget
            $replayBlock
            $redraftBlock
            CRITICAL SEMANTIC COMPLETENESS, PRECONDITION & TOPIC SCOPE RULES (ZERO OMISSIONS, ZERO DERAILMENT!):
            - TOPIC SCOPE DISCIPLINE: Stay 100% anchored on "${baseTopic.title}". When referencing another algorithm as a supporting example (e.g., mentioning halving / Binary Search while teaching Big-O O(log n)), state its key precondition in ONE crisp sentence (e.g., "note: discarding half requires the array to be sorted") — NEVER derail into teaching that other algorithm in full depth!
            - NEVER skip mandatory preconditions, assumptions, or failure conditions when giving an example!
              * Example: In Big-O O(log n), mention in 1 sentence that halving requires sorted order, then immediately return to Big-O growth/constraints. In the dedicated Binary Search topic, teach sorted/monotonic precondition + mid overflow + loop invariants deeply. In Dijkstra's, state non-negative weights; in Sliding Window, state monotonic expand/shrink; in HashMap, state equals/hashCode & worst-case O(n) collisions; in DP, state optimal substructure + overlapping subproblems.
            - ALL visible text fields (`useCaseEn`, `step1Title`, `step1Body`, `step2Title`, `step2Body`, `frames[].caption`, `frames[].note`) MUST be 100% clean, crisp English (ZERO Hindi/Devanagari script in visible fields).
            - Build real-world engineering context FIRST (exact scale numbers like n = 10^6, latency budgets in ms, why naive fails) BEFORE dropping jargon or code.
            - Provide progressive whiteboard visual frames matching the Adaptive Topic Depth Profile above (`kind`: "row" | "stack" | "tree" | "graph" | "grid" | "flow"):
              * Opening frames: Real-world story + naive brute-force bottleneck with concrete numbers + MANDATORY PRECONDITIONS
              * Middle frames: Core intuition & step-by-step dry run showing exact pointer/state transitions and the key invariant
              * Edge-case frames: Tricky edge cases (unsorted/invalid input, empty, single item, duplicates, overflow, cycle/negative edge) traced step-by-step
              * Implementation frames: Worked Java DSA Problem #1 and #2 visual dry run + exact Time & Space Big-O derivation
              * Closing frames: Production engineering trade-offs, interview follow-ups & memory cheatsheet
            - Each frame MUST have 2-6 concise `items`, `highlighted`/`done`/`dimmed` indices, `pointers` (string like "0:L,3:R"), a rich 2-3 sentence English `caption`, a crisp `note`, AND `speechHi` (warm conversational Indian-teacher spoken narration in Devanagari+English for audio ONLY — 2-3 natural unhurried sentences per slide; ALWAYS write numbers/counts in English digits/words like "4 items", "10 lakh", "1 million", NEVER Hindi number words like चार, दस, हज़ार, लाख!).
            - `step1Body` MUST be a thorough, multi-paragraph textbook breakdown (400-650 words): intuition, mandatory preconditions & when the technique does NOT apply, why naive breaks, exact invariant proof-by-example, naive vs optimal comparison, and common misconceptions.
            - `step2Body` MUST be an interview-grade Java & DSA Implementation Guide (500-850 words) containing **2 complete runnable Java methods** (with clean ```java code blocks, line-by-line reasoning, Time & Space Big-O derivation, edge-case checks, and 2 senior interviewer follow-up traps!).
            - Return ONLY valid JSON matching this exact schema:
            {
              "useCaseEn": "2 rich paragraphs: relatable everyday & production story showing exact scale pain before naming jargon",
              "useCaseSpeechHi": "Warm 4-5 sentence conversational Indian-teacher spoken intro for audio only",
              "step1Title": "Deep Concept & Invariant Breakdown",
              "step1Body": "400-600 word rich English textbook chapter with concrete numbers, invariant proof, comparison, and misconceptions",
              "animationTitle": "30-Minute Whiteboard Walkthrough",
              "animationKind": "row|stack|tree|graph|grid|flow",
              "frames": [
                {
                  "caption": "Detailed 2-3 sentence English visual explanation of this step",
                  "items": ["item1", "item2", "item3"],
                  "highlighted": [0],
                  "done": [],
                  "dimmed": [],
                  "pointers": "0:start",
                  "note": "Key takeaway or Big-O insight",
                  "speechHi": "Warm 2-3 sentence Indian-teacher spoken narration for this slide"
                }
              ],
              "step2Title": "Java Implementations, Edge Cases & Interview Depth",
              "step2Body": "500-800 word English guide with 2 complete Java DSA solutions, Time/Space Big-O proofs, edge cases, and interviewer follow-ups"
            }
        """.trimIndent()
        val sys = "You are a master computer science textbook author and Indian software engineering teacher. Output strictly valid JSON with 100% English visible text."
        sendPremierLessonChat(config, listOf(ChatMessage("user", prompt)), sys, maxOutputTokens = 16384, jsonMode = true).mapCatching { reply ->
            val cleaned = reply.text
                .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*```$"), "")
                .trim()
            val slice = if (cleaned.startsWith("{")) cleaned else {
                val s = cleaned.indexOf('{')
                val e = cleaned.lastIndexOf('}')
                if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
            }
            val obj = json.parseToJsonElement(slice).jsonObject
            val devRe = Regex("[\u0900-\u097F]")
            fun safeEnStr(el: JsonElement?, fallback: String): String {
                val cand = safeStr(el)?.trim().orEmpty()
                return if (cand.isNotBlank() && !devRe.containsMatchIn(cand)) cand else fallback
            }
            val parsedFrames = (obj["frames"] as? JsonArray).orEmpty().mapNotNull { el ->
                val f = el as? JsonObject ?: return@mapNotNull null
                val items = (f["items"] as? JsonArray).orEmpty()
                    .mapNotNull { safeStr(it)?.takeIf { s -> s.isNotBlank() && !devRe.containsMatchIn(s) } }
                if (items.isEmpty()) return@mapNotNull null
                com.ankitatutor.android.data.model.AnimationFrame(
                    caption = safeEnStr(f["caption"], "Step visual"),
                    items = items.take(6),
                    highlighted = (f["highlighted"] as? JsonArray).orEmpty().mapNotNull { safeStr(it)?.toIntOrNull() },
                    done = (f["done"] as? JsonArray).orEmpty().mapNotNull { safeStr(it)?.toIntOrNull() },
                    dimmed = (f["dimmed"] as? JsonArray).orEmpty().mapNotNull { safeStr(it)?.toIntOrNull() },
                    pointers = safePointers(f["pointers"]),
                    note = safeEnStr(f["note"], ""),
                    speechHi = safeStr(f["speechHi"]).orEmpty(),
                )
            }
            val newAnim = if (parsedFrames.size >= 3) {
                com.ankitatutor.android.data.model.AnimationSpec(
                    title = safeEnStr(obj["animationTitle"], baseTopic.animation.title),
                    kind = safeStr(obj["animationKind"])?.lowercase()?.takeIf { it in setOf("row", "stack", "tree", "graph", "grid", "flow") }
                        ?: baseTopic.animation.kind,
                    frames = parsedFrames,
                )
            } else {
                baseTopic.animation
            }
            val s1Body = safeEnStr(obj["step1Body"], baseTopic.step1.body)
            val s2Body = safeEnStr(obj["step2Body"], baseTopic.step2.body)
            val useCaseClean = safeEnStr(obj["useCaseEn"], baseTopic.useCaseEn)
            baseTopic.copy(
                useCaseEn = useCaseClean,
                useCaseHi = useCaseClean,
                useCaseSpeechHi = safeStr(obj["useCaseSpeechHi"])?.ifBlank { baseTopic.useCaseSpeechHi } ?: baseTopic.useCaseSpeechHi,
                step1 = baseTopic.step1.copy(
                    title = safeEnStr(obj["step1Title"], baseTopic.step1.title),
                    body = s1Body,
                    hinglish = s1Body,
                ),
                animation = newAnim,
                step2 = baseTopic.step2.copy(
                    title = safeEnStr(obj["step2Title"], baseTopic.step2.title),
                    body = s2Body,
                    hinglish = s2Body,
                ),
            )
        }
    }

    /**
     * Stage 2 (openpilot 1.0 World-Model Inspired):
     * Runs a Dual-Persona Pre-Flight QC pass (Persona A: First-Time Struggling Student carrying
     * this learner's actual disengagement history; Persona B: Senior FAANG Interviewer verifying
     * Big-O & edge-case rigor). Scores 0-100 against the Grokking + Erickson reference-plan rubric,
     * emits a targeted redraftDirective if score < 85, and pre-bakes simpler recovery branches!
     */
    suspend fun simulateStudentAndRefineMasterclass(
        config: AiKeyConfig,
        draftTopic: TeacherTopic,
        learnerDisengagements: String = "",
    ): Result<SimulatedStudentAudit> = withContext(Dispatchers.IO) {
        val framesPreview = draftTopic.animation.frames.joinToString("\n") { "- ${it.caption} (items: ${it.items.joinToString(", ")})" }
        val replayNote = if (learnerDisengagements.isNotBlank()) {
            "\nLEARNER'S REAL PAST BLIND SPOTS (simulate a student who tends to make these mistakes):\n$learnerDisengagements\n"
        } else {
            ""
        }
            val depthTarget = topicDepthProfile(draftTopic)
            val prompt = """
            You are running a Dual-Persona + Semantic Coverage Pre-Flight QC pass (inspired by openpilot 1.0's world-model RL verification loop) on a draft PrepBoard lesson for "${draftTopic.title}".
            ADAPTIVE TOPIC DEPTH PROFILE: $depthTarget
            $replayNote
            DRAFT LESSON (${draftTopic.animation.frames.size} frames):
            - Intro Story: ${draftTopic.useCaseEn}
            - Step 1 (${draftTopic.step1.title}): ${draftTopic.step1.body}
            - Step 2 (${draftTopic.step2.title}): ${draftTopic.step2.body}
            - Whiteboard Frames:
            $framesPreview
            - Recovery Analogy (if wrong): ${draftTopic.check.altBody}
            - Core Memory Anchor: ${draftTopic.check.simple}

            STEP A — SEMANTIC COMPLETENESS ANALYSIS (CRITICAL!):
            First list the 5 to 7 NON-NEGOTIABLE crucial prerequisites, preconditions, invariants, failure modes, and interview essentials that ANY authoritative lesson on "${draftTopic.title}" MUST teach explicitly (for example: for O(log n)/Binary Search -> "input must be sorted or monotonic"; for Dijkstra -> "non-negative edge weights"; for HashMap -> "equals/hashCode contract & O(n) worst-case collisions").
            Check whether the draft ACTUALLY explains EACH one explicitly — do NOT give credit if it's only implied!
            Put every missed or vague precondition/concept into `missingCrucialConcepts`, and compute `semanticConfidence` (0-100) = round(100 * covered / total).

            STEP B — TOPIC FOCUS & ANTI-DRIFT AUDIT (CRITICAL!):
            Check EVERY frame and section to ensure "${draftTopic.title}" remains the sole main subject.
            Supporting examples from another algorithm (e.g., mentioning halving / Binary Search inside Big-O) are allowed ONLY as a 1-sentence illustration + 1-sentence precondition (e.g. "requires sorted order"). If 2 or more frames drift into teaching a different algorithm's mechanics, flag them in `offTopicDriftIssues` and score `topicFocusScore` <= 70!

            STEP C — DUAL-PERSONA RUBRIC (0-100):
            Persona A (First-Time Struggling Beginner — beginnerScore 0-100):
            1) Does the intro build everyday story context BEFORE dropping jargon?
            2) Is every visible sentence 100% clean English (ZERO Hindi/Devanagari script)?
            3) If a student misses the cross-question, is the recovery analogy genuinely simpler and different?
            Persona B (Strict FAANG Java Interviewer — interviewerScore 0-100):
            4) DEPTH, COMPLETENESS & FOCUS GATE: Does this lesson meet its Adaptive Topic Depth Profile (>= 10 frames, concrete numerical traces, explicit preconditions in 1 crisp sentence for supporting examples WITHOUT derailing into teaching a separate topic like Binary Search inside Big-O, 2 complete Java solutions, rigorous Time/Space Big-O proofs)? If shallow (< 10 frames), off-topic/derailed (`offTopicDriftIssues` non-empty), OR any crucial precondition is missing (`missingCrucialConcepts` non-empty), cap `interviewerScore` <= 72 and `rewardScore` <= 76 so Stage 2b rewrites it cleanly!
            5) Does it proactively guard against the learner's recurring blind spots (if listed above)?

            Set `rewardScore` = min(average(beginnerScore, interviewerScore, semanticConfidence, topicFocusScore), 76 if missingCrucialConcepts or offTopicDriftIssues is non-empty else 100).
            If rewardScore < 85, missingCrucialConcepts is non-empty, or offTopicDriftIssues is non-empty, write a sharp `redraftDirective` telling Stage 2b every exact gap or tangent to fix.

            Return ONLY valid JSON:
            {
              "beginnerScore": 0-100 integer,
              "interviewerScore": 0-100 integer,
              "semanticConfidence": 0-100 integer,
              "topicFocusScore": 0-100 integer,
              "rewardScore": 0-100 integer,
              "missingCrucialConcepts": ["exact missing precondition, edge case, or concept (empty array if 100% covered)"],
              "offTopicDriftIssues": ["any frame/section that drifted into teaching a separate topic (empty array if 100% focused)"],
              "redraftDirective": "Specific rewrite instructions if rewardScore < 85, else empty string",
              "fixesApplied": ["1 to 3 concise improvements made after semantic + dual-persona audit"],
              "improvedUseCaseEn": "Tighter, warmer story-first everyday context in 100% English (or keep if already great)",
              "improvedAltBody": "Genuinely simpler everyday recovery analogy in 100% English if a student gets stuck",
              "improvedSimple": "1-sentence crystal-clear memory anchor in 100% English",
              "improvedTypedAltExample": "Concrete real-world example in 100% English for students who struggle to explain back"
            }
        """.trimIndent()
        val sys = "You are a dual-persona quality critic (beginner student + senior FAANG interviewer) and master CS educator. Return strictly valid JSON with 100% English text."
        sendPremierLessonChat(config, listOf(ChatMessage("user", prompt)), sys, maxOutputTokens = 8192, jsonMode = true).mapCatching { reply ->
            val cleaned = reply.text
                .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s*```$"), "")
                .trim()
            val slice = if (cleaned.startsWith("{")) cleaned else {
                val s = cleaned.indexOf('{')
                val e = cleaned.lastIndexOf('}')
                if (s >= 0 && e > s) cleaned.substring(s, e + 1) else cleaned
            }
            val obj = json.parseToJsonElement(slice).jsonObject
            val score = safeStr(obj["rewardScore"])?.toIntOrNull()?.coerceIn(40, 100) ?: 88
            val begScore = safeStr(obj["beginnerScore"])?.toIntOrNull()?.coerceIn(40, 100) ?: score
            val intScore = safeStr(obj["interviewerScore"])?.toIntOrNull()?.coerceIn(40, 100) ?: score
            val semConf = safeStr(obj["semanticConfidence"])?.toIntOrNull()?.coerceIn(40, 100) ?: score
            val focusScore = safeStr(obj["topicFocusScore"])?.toIntOrNull()?.coerceIn(40, 100) ?: score
            val missingConcepts = (obj["missingCrucialConcepts"] as? JsonArray).orEmpty()
                .mapNotNull { safeStr(it)?.trim()?.takeIf { s -> s.isNotBlank() } }
                .take(6)
            val driftIssues = (obj["offTopicDriftIssues"] as? JsonArray).orEmpty()
                .mapNotNull { safeStr(it)?.trim()?.takeIf { s -> s.isNotBlank() } }
                .take(5)
            val redraftDir = safeStr(obj["redraftDirective"])?.trim().orEmpty()
            val fixes = (obj["fixesApplied"] as? JsonArray).orEmpty()
                .mapNotNull { safeStr(it)?.takeIf { s -> s.isNotBlank() } }
                .take(3)
            val devRe = Regex("[\u0900-\u097F]")
            fun safeEn(key: String, fallback: String): String {
                val cand = safeStr(obj[key])?.trim().orEmpty()
                return if (cand.isNotBlank() && !devRe.containsMatchIn(cand)) cand else fallback
            }
            val patched = draftTopic.copy(
                useCaseEn = safeEn("improvedUseCaseEn", draftTopic.useCaseEn),
                useCaseHi = safeEn("improvedUseCaseEn", draftTopic.useCaseEn),
                check = draftTopic.check.copy(
                    altBody = safeEn("improvedAltBody", draftTopic.check.altBody),
                    altBodyHi = safeEn("improvedAltBody", draftTopic.check.altBody),
                    simple = safeEn("improvedSimple", draftTopic.check.simple),
                    simpleHi = safeEn("improvedSimple", draftTopic.check.simple),
                ),
                typed = draftTopic.typed.copy(
                    altExample = safeEn("improvedTypedAltExample", draftTopic.typed.altExample),
                ),
            )
            // Enforce hard semantic + topic-focus gate in code too: missing concepts or off-topic drift cap score <= 78
            val gatedScore = if (missingConcepts.isNotEmpty() || driftIssues.isNotEmpty()) score.coerceAtMost(78) else score
            SimulatedStudentAudit(
                rewardScore = gatedScore,
                patchedTopic = patched,
                fixesApplied = fixes.ifEmpty { listOf("Verified topic focus, preconditions & recovery analogies") },
                beginnerScore = begScore,
                interviewerScore = intScore,
                redraftDirective = redraftDir,
                semanticConfidence = semConf,
                missingCrucialConcepts = missingConcepts,
                topicFocusScore = focusScore,
                offTopicDriftIssues = driftIssues,
            )
        }
    }

    /**
     * Interprets raw spoken/typed student feedback (Hinglish or English) and refines it into
     * clean, actionable GitHub issue points under the `feedback` label.
     */
    suspend fun refineSpokenFeedback(
        config: AiKeyConfig,
        rawTranscript: String,
        screenContext: String,
    ): Result<RefinedFeedback> {
        val cleanRaw = rawTranscript.trim()
        if (cleanRaw.isBlank()) {
            return Result.failure(IllegalArgumentException("Speak or type your feedback first."))
        }
        val prompt = """
            The user spoke/typed this raw feedback for the PrepBoard Android app (Screen: $screenContext):
            "$cleanRaw"

            Interpret the user's intent (even if spoken in Hinglish/Hindi-English) and return clean structured feedback in this EXACT format:
            TITLE: <concise 6-10 word English title starting with [Feedback]>
            CATEGORY: <one of: UI/UX | Voice & Hindi | Whiteboard | AI Tutor | Bug | Feature Request>
            BODY:
            ### Summary
            <1-2 crisp English sentences explaining what the user wants>

            ### Refined Feedback Points
            - <bullet 1>
            - <bullet 2>
            - <bullet 3 if applicable>

            ### Suggested Acceptance Criteria
            - [ ] <clear testable check 1>
            - [ ] <clear testable check 2>
        """.trimIndent()
        val sys = "You are a sharp product manager turning raw spoken Hinglish/English student feedback into clear, structured GitHub issue tickets."
        return sendChat(config, listOf(ChatMessage("user", prompt)), sys).map { res ->
            val txt = res.text.trim()
            val title = Regex("^TITLE:\\s*(.+)$", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
                .find(txt)?.groupValues?.get(1)?.trim()
                ?: "[Feedback] ${cleanRaw.take(56)}"
            val category = Regex("^CATEGORY:\\s*(.+)$", setOf(RegexOption.MULTILINE, RegexOption.IGNORE_CASE))
                .find(txt)?.groupValues?.get(1)?.trim()
                ?: "Feature Request"
            val bodyStart = txt.indexOf("BODY:", ignoreCase = true)
            val body = if (bodyStart >= 0) txt.substring(bodyStart + 5).trim() else txt
            RefinedFeedback(
                title = title,
                category = category,
                markdownBody = "$body\n\n---\n*Submitted from PrepBoard Android · Context: $screenContext*",
            )
        }
    }

    /**
     * Uploads refined feedback directly to GitHub Issues under the `feedback` label
     * when the user has configured an optional GitHub token in Android Keystore.
     */
    suspend fun submitGithubFeedbackIssue(
        githubToken: String,
        feedback: RefinedFeedback,
        repoOwner: String = "kaushal349",
        repoName: String = "ankita_tutor",
    ): Result<String> = withContext(Dispatchers.IO) {
        if (githubToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Add a GitHub token in Keys for 1-tap direct upload, or use 'Open in GitHub' below."))
        }
        runCatching {
            val url = "https://api.github.com/repos/$repoOwner/$repoName/issues"
            val payload = buildJsonObject {
                put("title", JsonPrimitive(feedback.title))
                put("body", JsonPrimitive("**Category:** ${feedback.category}\n\n${feedback.markdownBody}"))
                put(
                    "labels",
                    buildJsonArray {
                        add(JsonPrimitive("feedback"))
                    },
                )
            }
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("Authorization", "Bearer $githubToken")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val bodyStr = resp.body?.string().orEmpty()
                val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
                if (!resp.isSuccessful) {
                    val msg = root?.get("message")?.jsonPrimitive?.contentOrNull ?: "HTTP ${resp.code}"
                    throw IllegalStateException("GitHub API error: $msg")
                }
                root?.get("html_url")?.jsonPrimitive?.contentOrNull
                    ?: "https://github.com/$repoOwner/$repoName/issues"
            }
        }
    }

    /**
     * Fetches & explains an external web article directly inside the app via Gemini `url_context`
     * so the learner never leaves PrepBoard (automatically falls back to Groq on errors).
     */
    suspend fun explainExternalUrl(
        config: AiKeyConfig,
        title: String,
        url: String,
        topicContext: String = "",
        hinglish: Boolean = true,
    ): Result<AiReplyResult> {
        val prompt = """
            Read this external article: $url (Title: "$title", Context: "$topicContext").
            ${languageAndToneInstruction(hinglish)}
            Summarize directly inside the app:
            1) 5 crisp interview-ready bullet takeaways
            2) 1 production gotcha interviewers love to probe
            3) 1 quick cross-question to test understanding.
        """.trimIndent()
        return sendChat(
            config = config,
            messages = listOf(ChatMessage(role = "user", text = prompt)),
            systemPrompt = buildSystemPrompt("Explaining external resource: $title ($url).", hinglish),
            enableUrlContext = true,
        )
    }

    private fun extractRetryAfterMs(resp: okhttp3.Response, errorMsg: String): Long? {
        val retryAfter = resp.header("Retry-After")?.trim()
        if (!retryAfter.isNullOrBlank()) {
            retryAfter.toDoubleOrNull()?.let { return (it * 1000.0).toLong().coerceAtLeast(1_000L) }
        }
        val headerVal = resp.header("x-ratelimit-reset-requests")?.trim()
            ?: resp.header("x-ratelimit-reset-tokens")?.trim()
        if (!headerVal.isNullOrBlank()) {
            parseDurationToMs(headerVal)?.let { return it }
        }
        val inMsg = Regex("""retry\s+in\s+([0-9]+(?:\.[0-9]+)?\s*(?:ms|s|sec|seconds|m|min|minutes|h|hours))""", RegexOption.IGNORE_CASE)
            .find(errorMsg)?.groupValues?.get(1)?.trim()
        return inMsg?.let { parseDurationToMs(it) }
    }

    private fun parseDurationToMs(raw: String): Long? {
        val m = Regex("""^([0-9]+(?:\.[0-9]+)?)\s*(ms|s|sec|seconds|m|min|minutes|h|hours)?$""", RegexOption.IGNORE_CASE)
            .find(raw.trim()) ?: return null
        val n = m.groupValues[1].toDoubleOrNull() ?: return null
        val unit = m.groupValues[2].lowercase()
        val ms = when {
            unit == "ms" -> n
            unit.startsWith("h") -> n * 3_600_000.0
            unit.startsWith("m") -> n * 60_000.0
            else -> n * 1_000.0
        }
        return ms.toLong().coerceAtLeast(1_000L)
    }

    private fun extractResetHint(resp: okhttp3.Response, errorMsg: String): String? {
        val retryAfter = resp.header("Retry-After")?.trim()
        if (!retryAfter.isNullOrBlank()) {
            val secs = retryAfter.toIntOrNull()
            return if (secs != null) formatDurationSeconds(secs) else retryAfter
        }
        val reqReset = resp.header("x-ratelimit-reset-requests")?.trim()
        if (!reqReset.isNullOrBlank()) return reqReset
        val tokReset = resp.header("x-ratelimit-reset-tokens")?.trim()
        if (!tokReset.isNullOrBlank()) return tokReset
        val inMsg = Regex("""retry\s+in\s+([0-9]+(?:\.[0-9]+)?\s*(?:s|sec|seconds|m|min|minutes|h|hours))""", RegexOption.IGNORE_CASE)
            .find(errorMsg)?.groupValues?.get(1)?.trim()
        return inMsg
    }

    private fun formatDurationSeconds(secs: Int): String = when {
        secs < 60 -> "${secs}s"
        secs < 3600 -> "${(secs + 59) / 60} min"
        else -> "${(secs + 3599) / 3600} hr"
    }

    /**
     * Adaptive Per-Topic Depth Profile so broad/foundational topics get deeper multi-part coverage
     * (14-16 frames + 6-8 mandatory preconditions/invariants) while focused atomic patterns get
     * razor-sharp 10-12 frame mastery focused on preconditions & boundary traps.
     */
    private fun topicDepthProfile(topic: TeacherTopic): String {
        val s = "${topic.id} ${topic.title} ${topic.pillar}".lowercase()
        val isBroad = Regex("big-o|bigo|complex|dp|dynamic|graph|dijkstra|mst|system|spring|mysql|sql|concurren|thread|k8s|payment|tree|recursion|divide").containsMatchIn(s)
        return if (isBroad) {
            "TIER 1 DEEP ARCHITECTURE / BROAD PILLAR -> Author 14 to 16 progressive whiteboard frames, 6-8 explicitly stated preconditions/invariants/failure modes, 2-3 complete Java/production examples, and full asymptotic + operational trade-off analysis."
        } else {
            "TIER 2 FOCUSED TECHNIQUE / DATA STRUCTURE -> Author 10 to 12 laser-sharp whiteboard frames, 5-6 explicitly stated preconditions (e.g. sorted/monotonic/collision/boundary requirements) & off-by-one edge cases, 2 complete Java solutions, and crisp Time/Space proofs."
        }
    }

    private fun safeStr(el: JsonElement?): String? = (el as? JsonPrimitive)?.contentOrNull

    private fun safePointers(el: JsonElement?): String = when (el) {
        is JsonPrimitive -> el.contentOrNull.orEmpty()
        is JsonObject -> el.entries.mapNotNull { (k, v) ->
            val vStr = (v as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (vStr.isNotBlank()) "$k:$vStr" else null
        }.joinToString(",")
        else -> ""
    }

    private fun extractGeminiText(root: JsonObject?): String {
        val candidates = root?.get("candidates") as? JsonArray ?: return ""
        val firstCand = candidates.firstOrNull() as? JsonObject ?: return ""
        val content = firstCand["content"] as? JsonObject ?: return ""
        val parts = content["parts"] as? JsonArray ?: JsonArray(emptyList())
        return parts.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            if ((obj["thought"] as? JsonPrimitive)?.booleanOrNull == true) return@mapNotNull null
            (obj["text"] as? JsonPrimitive)?.contentOrNull
        }.joinToString("").trim()
    }

    private fun isThinkingGeminiModel(model: String): Boolean {
        val m = model.lowercase()
        return m.contains("helium") || m.contains("hydrogen") || m.contains("neon") ||
            m.contains("carbon") || m.contains("gemini-4") || m.contains("gemini-3")
    }

    private fun callGemini(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
        enableUrlContext: Boolean = false,
        maxOutputTokens: Int = 4096,
        responseMimeType: String? = null,
    ): String {
        val encodedModel = URLEncoder.encode(config.geminiModel, "UTF-8")
        val url = "${geminiBaseUrl.trimEnd('/')}/v1beta/models/$encodedModel:generateContent"

        val payload = buildJsonObject {
            put(
                "systemInstruction",
                buildJsonObject {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", JsonPrimitive(systemPrompt)) }) })
                },
            )
            put(
                "contents",
                buildJsonArray {
                    messages.takeLast(12).forEach { msg ->
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive(if (msg.role == "user") "user" else "model"))
                                put("parts", buildJsonArray { add(buildJsonObject { put("text", JsonPrimitive(msg.text)) }) })
                            },
                        )
                    }
                },
            )
            if (enableUrlContext) {
                put(
                    "tools",
                    buildJsonArray {
                        add(buildJsonObject { put("url_context", buildJsonObject {}) })
                    },
                )
            }
            put(
                "generationConfig",
                buildJsonObject {
                    put("temperature", JsonPrimitive(0.6))
                    put("maxOutputTokens", JsonPrimitive(maxOutputTokens))
                    if (!responseMimeType.isNullOrBlank()) {
                        put("responseMimeType", JsonPrimitive(responseMimeType))
                    }
                    if (isThinkingGeminiModel(config.geminiModel)) {
                        put("thinkingConfig", buildJsonObject { put("thinkingLevel", JsonPrimitive("LOW")) })
                    }
                },
            )
        }

        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("x-goog-api-key", config.geminiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
            if (!resp.isSuccessful) {
                val msg = (root?.get("error")?.jsonObject?.get("message") as? JsonPrimitive)?.contentOrNull
                    ?: "HTTP ${resp.code}"
                if (resp.code == 429 || msg.contains("rate limit", ignoreCase = true) || msg.contains("quota", ignoreCase = true)) {
                    throw AiRateLimitException(msg, extractResetHint(resp, msg))
                }
                throw IllegalStateException(msg)
            }
            val text = extractGeminiText(root)
            if (text.isBlank()) throw IllegalStateException("Empty reply (possibly safety-filtered). Try rephrasing.")
            return text
        }
    }

    private fun callGroq(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
        maxOutputTokens: Int = 4096,
    ): String {
        val url = "${groqBaseUrl.trimEnd('/')}/openai/v1/chat/completions"

        val payload = buildJsonObject {
            put("model", JsonPrimitive(config.groqModel))
            put("temperature", JsonPrimitive(0.6))
            put("max_tokens", JsonPrimitive(maxOutputTokens))
            put(
                "messages",
                buildJsonArray {
                    add(
                        buildJsonObject {
                            put("role", JsonPrimitive("system"))
                            put("content", JsonPrimitive(systemPrompt))
                        },
                    )
                    messages.takeLast(12).forEach { msg ->
                        add(
                            buildJsonObject {
                                put("role", JsonPrimitive(if (msg.role == "user") "user" else "assistant"))
                                put("content", JsonPrimitive(msg.text))
                            },
                        )
                    }
                },
            )
        }

        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer ${config.groqKey}")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val bodyStr = resp.body?.string().orEmpty()
            val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
            if (!resp.isSuccessful) {
                val msg = (root?.get("error")?.jsonObject?.get("message") as? JsonPrimitive)?.contentOrNull
                    ?: "HTTP ${resp.code}"
                if (resp.code == 429 || msg.contains("rate limit", ignoreCase = true) || msg.contains("quota", ignoreCase = true)) {
                    throw AiRateLimitException(msg, extractResetHint(resp, msg))
                }
                throw IllegalStateException(msg)
            }
            val rawText = (root?.get("choices")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")?.jsonObject?.get("content") as? JsonPrimitive)?.contentOrNull
                ?.trim()
                .orEmpty()
            // Strip closed AND unclosed internal reasoning tags emitted by open-weight reasoning models (gpt-oss / qwen)
            val text = rawText
                .replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), "")
                .replace(Regex("<think>[\\s\\S]*$", RegexOption.IGNORE_CASE), "")
                .trim()
            if (text.isBlank()) throw IllegalStateException("Empty reply from Groq. Try again.")
            return text
        }
    }
}
