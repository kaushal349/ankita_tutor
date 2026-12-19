package com.ankitatutor.android.data.model

import kotlinx.serialization.Serializable

@Serializable
data class CurriculumData(
    val version: Int = 1,
    val links: List<ResourceLink> = emptyList(),
    val weeks: List<CourseWeek> = emptyList(),
    val routine: List<RoutineBlock> = emptyList(),
    val solveLoop: List<String> = emptyList(),
    val guides: List<DsaGuide> = emptyList(),
    val patterns: List<DsaPattern> = emptyList(),
    val flashcards: List<FlashcardItem> = emptyList(),
    val quiz: List<QuizQuestion> = emptyList(),
    val questionBank: List<BankCategory> = emptyList(),
    val topics: List<TeacherTopic> = emptyList(),
    val diagnostic: List<DiagnosticMapping> = emptyList(),
    val designFramework: List<DesignStep> = emptyList(),
    val emergency14Day: List<EmergencyDayPlan> = emptyList(),
    val bigOCheatSheet: List<BigOConstraintRow> = emptyList(),
    val dsaStatements: Map<String, DsaStatementItem> = emptyMap(),
) {
    val allDays: List<CourseDay>
        get() = weeks.flatMap { it.days }

    fun linkById(id: String): ResourceLink? = links.firstOrNull { it.id == id }
    fun topicById(id: String): TeacherTopic? = topics.firstOrNull { it.id == id } ?: topics.firstOrNull()
}

@Serializable
data class ResourceLink(
    val id: String,
    val title: String,
    val url: String,
)

@Serializable
data class CourseWeek(
    val weekNumber: Int,
    val title: String,
    val days: List<CourseDay>,
)

@Serializable
data class CourseDay(
    val id: Int,
    val week: Int,
    val day: Int,
    val weekTitle: String,
    val dsa: List<String>,
    val backend: String,
    val output: String,
    val concept: String,
    val linkKey: String,
)

@Serializable
data class RoutineBlock(
    val title: String,
    val duration: String,
    val description: String,
)

@Serializable
data class DsaGuide(
    val question: String,
    val pattern: String,
    val approach: String,
    val complexity: String,
    val code: String,
)

@Serializable
data class DsaPattern(
    val name: String,
    val signal: String,
    val template: String,
    val mustRedo: String,
)

@Serializable
data class FlashcardItem(
    val id: Int,
    val category: String,
    val question: String,
    val answer: String,
)

@Serializable
data class QuizQuestion(
    val id: Int,
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
)

@Serializable
data class BankCategory(
    val id: Int,
    val category: String,
    val questions: List<BankQuestion>,
)

@Serializable
data class BankQuestion(
    val key: String,
    val text: String,
)

@Serializable
data class ComplexityInfo(
    val time: String,
    val space: String,
    val why: String = "",
)

@Serializable
data class BigOConstraintRow(
    val constraint: String,
    val complexity: String,
    val pattern: String,
)

@Serializable
data class TeacherTopic(
    val id: String,
    val title: String,
    val pillar: String,
    val day: Int,
    val goal: String,
    val complexity: ComplexityInfo? = null,
    val step1: LessonStep,
    val animation: AnimationSpec,
    val check: CrossQuestionSpec,
    val step2: LessonStep,
    val typed: TypedExplainSpec,
    val useCaseEn: String = "",
    val useCaseHi: String = "",
    val linkedDsa: List<String> = emptyList(),
    val useCaseSpeechHi: String = "",
)

@Serializable
data class LessonStep(
    val title: String,
    val body: String,
    val hinglish: String = "",
)

@Serializable
data class AnimationSpec(
    val title: String,
    val kind: String = "row",
    val frames: List<AnimationFrame>,
)

@Serializable
data class AnimationFrame(
    val caption: String,
    val items: List<String>,
    val highlighted: List<Int> = emptyList(),
    val done: List<Int> = emptyList(),
    val dimmed: List<Int> = emptyList(),
    val pointers: String = "",
    val note: String = "",
    val captionHi: String = "",
    val noteHi: String = "",
    val speechHi: String = "",
) {
    fun pointerMap(): Map<Int, String> {
        if (pointers.isBlank()) return emptyMap()
        // Split only before a new "<index>:" token so labels containing commas like "0:L,R" or "0:(−∞,+∞)" stay intact!
        return pointers.split(Regex(",(?=\\s*\\d+\\s*:)"))
            .mapNotNull { entry ->
                val parts = entry.split(":", limit = 2)
                val idx = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: return@mapNotNull null
                val label = parts.getOrNull(1)?.trim() ?: ""
                idx to label
            }
            .toMap()
    }
}

@Serializable
data class CrossQuestionSpec(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
    val altTitle: String,
    val altBody: String,
    val altAnimation: AnimationSpec,
    val retry: McqItem,
    val simple: String,
    val harder: McqItem,
    val altBodyHi: String = "",
    val simpleHi: String = "",
)

@Serializable
data class McqItem(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String,
)

@Serializable
data class TypedExplainSpec(
    val prompt: String,
    val rubric: List<RubricPoint>,
    val modelAnswer: String,
    val altExample: String,
    val retryPrompt: String,
)

@Serializable
data class RubricPoint(
    val label: String,
    val keywords: List<String>,
)

@Serializable
data class DiagnosticMapping(
    val quizIndex: Int,
    val topicId: String,
)

@Serializable
data class DesignStep(
    val step: String,
    val minutes: Int,
    val detail: String,
)

@Serializable
data class EmergencyDayPlan(
    val days: String,
    val plan: String,
)

@Serializable
data class DsaStatementItem(
    val statement: String,
    val example: String,
    val constraints: String = "",
)
