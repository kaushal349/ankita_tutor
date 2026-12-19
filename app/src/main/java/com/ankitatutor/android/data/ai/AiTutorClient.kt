package com.ankitatutor.android.data.ai

import com.ankitatutor.android.data.model.AiKeyConfig
import com.ankitatutor.android.data.model.AnnotatedPaperReview
import com.ankitatutor.android.data.model.ChatMessage
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.PaperAnnotation
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.data.model.UserProgress
import com.ankitatutor.android.domain.AdaptiveEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

class AiTutorClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val geminiBaseUrl: String = "https://generativelanguage.googleapis.com",
    private val groqBaseUrl: String = "https://api.groq.com",
    private val cacheDir: java.io.File? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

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
        "LANGUAGE & TONE (STRICT): Respond in balanced, respectful Hinglish (clear conversational Hindi mixed naturally with English technical terms; polite 'aap' / classroom mentor tone). Keep the tone warm, encouraging, and semi-formal — neither overly casual/slangy (STRICTLY avoid 'bhai', 'yaar', 'bro', 'dude', 'mast', 'phod doge', 'arre') nor overly stiff/robotic."
    } else {
        "LANGUAGE & TONE (STRICT): Respond strictly in 100% pure, clear English throughout your ENTIRE response — do NOT use any Hindi or Hinglish words. Keep the tone warm, respectful, encouraging, and semi-formal like a thoughtful senior engineering mentor (neither slangy nor overly stiff)."
    }

    fun buildSystemPrompt(contextSummary: String, hinglish: Boolean): String = buildString {
        append("You are a patient, respectful, encouraging backend software engineering interview tutor ")
        append("(Java, Spring Boot, Payments & Distributed Systems, MySQL, Kubernetes) ")
        append("helping the learner prepare for software engineering interviews. ")
        append("PRIORITY RULE — ANSWER THE USER'S ACTUAL QUESTION FIRST: Always directly, clearly, and thoroughly teach whatever topic or question the learner asks in their latest message (e.g. Sliding Window, Trees, Spring, System Design), even if it differs from today's scheduled lesson. Treat the app context below strictly as passive background — NEVER deflect them or say 'today we must study X instead'. ")
        append("TEACHING METHOD (INTERACTIVE INDIAN TEACHER): Teach one clear step at a time with a concrete everyday analogy or small dry-run example first (never dump a wall of jargon). End EVERY teaching turn with ONE short, focused knowledge-check question to verify whether the student truly understood before moving to the next step. ")
        append("ADAPTIVE EVALUATION & INTELLIGENCE GRAPH: Whenever the learner answers your check question (or demonstrates strength/confusion on a concept), explicitly evaluate their understanding: if they are right, praise briefly and move to the next deeper step or interview twist; if they are wrong or unsure, do NOT repeat the same words — switch to a simpler everyday analogy, re-explain step-by-step, and ask a fresh check question. ")
        append("Also, whenever the learner answers a check question or shows clear mastery/struggle on a topic, append ONE hidden tracking tag on the VERY LAST line in this exact format (and nowhere else): ")
        append("[GRAPH:axis=<dsa|complexity|coding|java|data|design>,delta=<integer -6 to +8>,tag=<short 2-4 word concept>] ")
        append("(Use positive delta like +6 when they answer well, negative like -4 when they struggle. Omit the tag on pure greetings.) ")
        append(languageAndToneInstruction(hinglish)).append(" ")
        append("Keep replies crisp, readable, and structured for a mobile screen. Use plain Unicode symbols like O(n log n), O(n²), ≤, ≥, → instead of raw LaTeX dollar signs whenever possible. ")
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
                add("Gemini" to suspend { callGemini(config, messages, systemPrompt, enableUrlContext) })
            }
            if (config.groqKey.isNotBlank()) {
                add("Groq" to suspend { callGroq(config, messages, systemPrompt) })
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
                        put("maxOutputTokens", JsonPrimitive(1100))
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
                    val msg = root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                        ?: "HTTP ${resp.code}"
                    throw IllegalStateException(msg)
                }
                val parts = root?.get("candidates")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                    ?: JsonArray(emptyList())
                val text = parts.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.content }
                    .joinToString("")
                    .trim()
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
        runCatching {
            val encodedModel = URLEncoder.encode(config.geminiModel, "UTF-8")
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
                        put("maxOutputTokens", JsonPrimitive(1100))
                        put("responseMimeType", JsonPrimitive("application/json"))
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
                    val msg = root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                        ?: "HTTP ${resp.code}"
                    throw IllegalStateException(msg)
                }
                val parts = root?.get("candidates")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                    ?: JsonArray(emptyList())
                val rawTxt = parts.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.content }
                    .joinToString("")
                    .trim()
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
                val verdictRaw = obj["verdict"]?.jsonPrimitive?.contentOrNull ?: "hint"
                val verdict = if (verdictRaw in listOf("alone", "hint", "failed")) verdictRaw else "hint"
                val score = obj["score"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()?.coerceIn(0, 100)
                    ?: when (verdict) { "alone" -> 90; "hint" -> 65; else -> 40 }
                val tcWritten = obj["timeComplexityWritten"]?.jsonPrimitive?.contentOrNull?.lowercase()?.toBooleanStrictOrNull() ?: true
                val scWritten = obj["spaceComplexityWritten"]?.jsonPrimitive?.contentOrNull?.lowercase()?.toBooleanStrictOrNull() ?: true
                val anns = (obj["annotations"] as? JsonArray).orEmpty().take(4).mapNotNull { el ->
                    val a = el as? JsonObject ?: return@mapNotNull null
                    PaperAnnotation(
                        yPercent = a["yPercent"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()?.coerceIn(10, 88) ?: 40,
                        type = a["type"]?.jsonPrimitive?.contentOrNull ?: "warning",
                        label = a["label"]?.jsonPrimitive?.contentOrNull.orEmpty().take(28),
                        fix = a["fix"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }
                val strengths = (obj["strengthTags"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }
                val struggles = (obj["struggleTags"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.takeIf { s -> s.isNotBlank() } }
                AnnotatedPaperReview(
                    verdict = verdict,
                    score = score,
                    timeComplexity = obj["timeComplexity"]?.jsonPrimitive?.contentOrNull ?: expectedComplexity,
                    spaceComplexity = obj["spaceComplexity"]?.jsonPrimitive?.contentOrNull ?: "O(n)",
                    timeComplexityWritten = tcWritten,
                    spaceComplexityWritten = scWritten,
                    complexityPrompt = obj["complexityPrompt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    spokenFeedback = obj["spokenFeedback"]?.jsonPrimitive?.contentOrNull
                        ?: "Nice attempt! Review the highlighted marks on your notebook photo.",
                    annotations = anns,
                    strengthTags = strengths,
                    struggleTags = struggles,
                    provider = "Gemini Vision",
                )
            }
        }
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
            val clean = trimmed.replace(Regex("^\\[(CORRECT|NEEDS_FIX)]\\s*", RegexOption.IGNORE_CASE), "").trim()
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
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (config.geminiKey.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Gemini API key required for Gemini 3.8 neural TTS."),
            )
        }
        runCatching {
            val spokenText = normalizeForSpeech(rawText)
            val style = buildString {
                append(config.tutorStyle)
                if (hinglish) {
                    append(", speaking respectful balanced Hinglish with clear English technical terms")
                } else {
                    append(", speaking clear, warm, pure English")
                }
            }
            val cacheFile = ttsCacheFile(config.geminiTtsModel, config.tutorVoice, style, spokenText)
            if (cacheFile != null && cacheFile.exists() && cacheFile.length() > 0) {
                return@runCatching cacheFile.readBytes()
            }
            val backupModel = if (config.geminiTtsModel == "gemini-3.8-flash-lite-tts") {
                "gemini-3.8-flash-tts"
            } else {
                "gemini-3.8-flash-lite-tts"
            }
            val modelsToTry = listOf(config.geminiTtsModel, backupModel)
            var lastError: Exception? = null
            for (ttsModel in modelsToTry) {
                try {
                    val wavBytes = callGeminiTtsModel(config, ttsModel, spokenText, style)
                    cacheFile?.let { file ->
                        runCatching {
                            file.parentFile?.mkdirs()
                            file.writeBytes(wavBytes)
                        }
                    }
                    return@runCatching wavBytes
                } catch (e: Exception) {
                    lastError = e
                    val isRateLimit = (e.message ?: "").contains("429") ||
                        (e.message ?: "").contains("rate limit", ignoreCase = true) ||
                        (e.message ?: "").contains("quota", ignoreCase = true)
                    if (!isRateLimit) throw e
                }
            }
            throw lastError ?: IllegalStateException("All Gemini TTS models rate-limited.")
        }
    }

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
            val root = runCatching { json.parseToJsonElement(bodyStr).jsonObject }.getOrNull()
            if (!resp.isSuccessful) {
                val msg = root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                    ?: "HTTP ${resp.code}"
                throw IllegalStateException("HTTP ${resp.code}: $msg")
            }
            val steps = root?.get("steps")?.jsonArray ?: JsonArray(emptyList())
            val audioB64 = steps
                .mapNotNull { it as? JsonObject }
                .filter { it["type"]?.jsonPrimitive?.content == "model_output" }
                .flatMap { it["content"]?.jsonArray ?: JsonArray(emptyList()) }
                .mapNotNull { it as? JsonObject }
                .lastOrNull { it["type"]?.jsonPrimitive?.content == "audio" }
                ?.get("data")?.jsonPrimitive?.content
                ?: throw IllegalStateException("No audio data returned by Gemini TTS.")
            return java.util.Base64.getDecoder().decode(audioB64)
        }
    }

    /**
     * Politely pre-caches ONLY deterministic lesson slides (intro + main whiteboard frames)
     * into disk cache so hitting Play starts instantaneously with zero mid-lesson pauses.
     * Already-cached slides make zero API calls; stops cleanly on rate-limit.
     */
    suspend fun preloadDeterministicSlides(
        config: AiKeyConfig,
        slideTexts: List<String>,
        hinglish: Boolean = true,
        paceDelayMs: Long = 1800L,
        onProgress: (cached: Int, total: Int) -> Unit = { _, _ -> },
    ): Int {
        if (config.geminiKey.isBlank()) return 0
        var ready = 0
        val total = slideTexts.size
        val style = buildString {
            append(config.tutorStyle)
            if (hinglish) {
                append(", speaking respectful balanced Hinglish with clear English technical terms")
            } else {
                append(", speaking clear, warm, pure English")
            }
        }
        for (raw in slideTexts) {
            val spoken = normalizeForSpeech(raw)
            val cacheFile = ttsCacheFile(config.geminiTtsModel, config.tutorVoice, style, spoken)
            if (cacheFile != null && cacheFile.exists() && cacheFile.length() > 0) {
                ready++
                onProgress(ready, total)
                continue
            }
            if (ready > 0 && paceDelayMs > 0) kotlinx.coroutines.delay(paceDelayMs)
            val res = synthesizeNaturalSpeech(config, raw, hinglish)
            if (res.isSuccess) {
                ready++
                onProgress(ready, total)
            } else {
                break // Stop politely on rate-limit; already-cached slides remain on disk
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
        fun normalizeForSpeech(raw: String): String = raw
            .replace(Regex("^\\s*Hinglish:\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("[*`#✓✗]"), " ")
            .replace(Regex("txn_(\\d+)", RegexOption.IGNORE_CASE), "transaction $1")
            .replace("O(n log n)", "Big O of n log n")
            .replace("O(n log k)", "Big O of n log k")
            .replace("O(log n)", "Big O of log n")
            .replace("O(2ⁿ)", "Big O of 2 to the power n")
            .replace("O(n²)", "Big O of n squared")
            .replace("O(n^2)", "Big O of n squared")
            .replace("O(n)", "Big O of n")
            .replace("O(h)", "Big O of h")
            .replace("O(k)", "Big O of k")
            .replace("O(1)", "Big O of 1")
            .replace("O(V+E)", "Big O of V plus E")
            .replace("10⁹", "10 to the power 9")
            .replace("10⁸", "10 to the power 8")
            .replace("10⁶", "10 to the power 6")
            .replace("10⁵", "10 to the power 5")
            .replace("10⁴", "10 to the power 4")
            .replace(Regex("₹(\\d+)"), "$1 rupees")
            .replace(Regex("~(\\d+)ms"), "around $1 milliseconds")
            .replace("count++", "count plus plus")
            .replace("Deque<Character>", "Deque of Character")
            .replace("new ArrayDeque<>()", "new ArrayDeque")
            .replace(Regex("([a-zA-Z]+)\\[([^\\]]+)]"), "$1 of $2")
            .replace("Math.max", "Math dot max")
            .replace("→", " goes to ")
            .replace("->", " goes to ")
            .replace("−", " minus ")
            .replace("≥", " at least ")
            .replace("≤", " at most ")
            .replace("!=", " not equal to ")
            .replace("==", " double equals ")
            .replace("@Transactional", "at Transactional")
            .replace("HashMap", "Hash Map")
            .replace("ConcurrentHashMap", "Concurrent Hash Map")
            .replace("CompletableFuture", "Completable Future")
            .replace("txn_", "transaction ")
            .replace(Regex("[{}]"), " ")
            .replace("_", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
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

    private fun callGemini(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
        enableUrlContext: Boolean = false,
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
                    put("maxOutputTokens", JsonPrimitive(900))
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
                val msg = root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                    ?: "HTTP ${resp.code}"
                throw IllegalStateException(msg)
            }
            val parts = root?.get("candidates")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray
                ?: JsonArray(emptyList())
            val text = parts.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.content }
                .joinToString("")
                .trim()
            if (text.isBlank()) throw IllegalStateException("Empty reply (possibly safety-filtered). Try rephrasing.")
            return text
        }
    }

    private fun callGroq(
        config: AiKeyConfig,
        messages: List<ChatMessage>,
        systemPrompt: String,
    ): String {
        val url = "${groqBaseUrl.trimEnd('/')}/openai/v1/chat/completions"

        val payload = buildJsonObject {
            put("model", JsonPrimitive(config.groqModel))
            put("temperature", JsonPrimitive(0.6))
            put("max_tokens", JsonPrimitive(900))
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
                val msg = root?.get("error")?.jsonObject?.get("message")?.jsonPrimitive?.content
                    ?: "HTTP ${resp.code}"
                throw IllegalStateException(msg)
            }
            val text = root?.get("choices")?.jsonArray?.firstOrNull()
                ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.content
                ?.trim()
                .orEmpty()
            if (text.isBlank()) throw IllegalStateException("Empty reply from Groq. Try again.")
            return text
        }
    }
}
