package com.ankitatutor.android.data.model

import com.ankitatutor.android.ui.theme.ThemeMode
import kotlinx.serialization.Serializable

/**
 * Full user progress model.
 * Field names match the starter web app's `ankita-tutor-progress.json` so users can
 * seamlessly export/import between the web app (`index.html`) and Android app.
 * Android-enhanced fields (`redoSchedule`, `flashcardDue`, `chatHistory`, etc.) carry defaults.
 */
@Serializable
data class UserProgress(
    val done: Map<String, Boolean> = emptyMap(),
    val checks: Map<String, Map<String, Boolean>> = emptyMap(),
    val qstat: Map<String, String> = emptyMap(), // "alone" | "hint" | "failed"
    val notes: Map<String, String> = emptyMap(),
    val known: Map<String, Boolean> = emptyMap(),
    val bank: Map<String, Boolean> = emptyMap(),
    val quizBest: Int = 0,
    val lastDay: Int = 0,
    val visits: List<String> = emptyList(),
    val mastery: Map<String, TopicMastery> = emptyMap(),
    val diag: DiagnosticResult? = null,
    val hinglish: Boolean = true,
    val activeTrack: String = "guided", // "guided" | "dsa" | "javacode" | "backend"
    val teacherSessions: Int = 0,
    // Android-native enhancements (safe defaults for web JSON import):
    val redoSchedule: Map<String, RedoScheduleItem> = emptyMap(),
    val flashcardSrs: Map<String, FlashcardSrsItem> = emptyMap(),
    val chatHistory: List<ChatMessage> = emptyList(),
    val themeMode: String = ThemeMode.SYSTEM.name,
    val reminderEnabled: Boolean = true,
    val reminderHour: Int = 19,
    val ttsEnabled: Boolean = true,
    val speechRate: Float = 1.0f,
    val competencyGraph: CompetencyGraph = CompetencyGraph(),
)

@Serializable
data class CompetencyGraph(
    val axes: Map<String, Int> = mapOf(
        "dsa" to 30,
        "complexity" to 25,
        "coding" to 30,
        "java" to 35,
        "data" to 35,
        "design" to 25,
    ),
    val strengths: Map<String, Int> = emptyMap(),
    val struggles: Map<String, Int> = emptyMap(),
    val scanHistory: List<GradedScanSummary> = emptyList(),
)

@Serializable
data class GradedScanSummary(
    val question: String,
    val date: String,
    val score: Int,
    val verdict: String,
    val struggles: List<String> = emptyList(),
)

@Serializable
data class PaperAnnotation(
    val yPercent: Int,
    val type: String, // "correct" | "warning" | "bug"
    val label: String,
    val fix: String = "",
)

@Serializable
data class AnnotatedPaperReview(
    val verdict: String,
    val score: Int,
    val timeComplexity: String,
    val spaceComplexity: String,
    val timeComplexityWritten: Boolean = true,
    val spaceComplexityWritten: Boolean = true,
    val complexityPrompt: String = "",
    val spokenFeedback: String,
    val annotations: List<PaperAnnotation> = emptyList(),
    val strengthTags: List<String> = emptyList(),
    val struggleTags: List<String> = emptyList(),
    val provider: String = "Gemini Vision",
)

@Serializable
data class TopicMastery(
    val score: Int = 0,
    val status: String = "new", // "new" | "learning" | "weak" | "understood"
    val attempts: Int = 0,
    val correct: Int = 0,
    val due: String = "",
    val last: String = "",
)

@Serializable
data class DiagnosticResult(
    val score: Int,
    val total: Int,
    val level: String, // "foundation" | "developing" | "strong"
    val date: String,
)

/**
 * Real spaced-repetition schedule for DSA redo items (+3d -> +7d -> +21d -> mastered).
 */
@Serializable
data class RedoScheduleItem(
    val question: String,
    val stage: Int = 0, // 0 = +3d, 1 = +7d, 2 = +21d, 3 = graduated
    val nextDueDate: String = "",
    val lastReviewedDate: String = "",
    val lastOutcome: String = "failed", // "failed" | "hint" | "alone"
)

/**
 * Leitner spaced repetition state for flashcards.
 */
@Serializable
data class FlashcardSrsItem(
    val box: Int = 0, // 0..4 -> intervals 1, 3, 7, 14, 30 days
    val nextDueDate: String = "",
    val lastReviewedDate: String = "",
)

@Serializable
data class ChatMessage(
    val role: String, // "user" | "assistant"
    val text: String,
    val provider: String = "",
    val timestampIso: String = "",
)

@Serializable
data class CloudKeyBackup(
    val geminiKey: String = "",
    val groqKey: String = "",
    val githubToken: String = "",
    val geminiModel: String = "",
    val groqModel: String = "",
    val tutorVoice: String = "",
)

@Serializable
data class ProgressExportEnvelope(
    val app: String = "ankita-interview-tutor",
    val exportedAt: String,
    val progress: UserProgress,
    val keyBackup: CloudKeyBackup? = null,
)

@Serializable
data class AiKeyConfig(
    val geminiKey: String = "",
    val groqKey: String = "",
    val githubToken: String = "",
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val groqModel: String = DEFAULT_GROQ_MODEL,
    val geminiTtsModel: String = DEFAULT_GEMINI_TTS_MODEL,
    val tutorVoice: String = DEFAULT_TUTOR_VOICE,
    val tutorStyle: String = DEFAULT_TUTOR_STYLE,
) {
    val hasAnyKey: Boolean
        get() = geminiKey.isNotBlank() || groqKey.isNotBlank()

    companion object {
        const val DEFAULT_GEMINI_MODEL = "gemini-helium"
        const val DEFAULT_GROQ_MODEL = "qwen/qwen3.8-27b"
        const val DEFAULT_GEMINI_TTS_MODEL = "gemini-3.8-flash-lite-tts"
        const val DEFAULT_TUTOR_VOICE = "Kore"
        const val DEFAULT_TUTOR_STYLE = "warm, calm, naturally conversational, structured mentor voice with unhurried pacing and engaging classroom storytelling"
    }
}
