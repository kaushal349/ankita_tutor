package com.ankitatutor.android.domain

import com.ankitatutor.android.data.model.AnimationFrame
import com.ankitatutor.android.data.model.AnimationSpec
import com.ankitatutor.android.data.model.CrossQuestionSpec
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.LessonStep
import com.ankitatutor.android.data.model.McqItem
import com.ankitatutor.android.data.model.RubricPoint
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.data.model.TopicMastery
import com.ankitatutor.android.data.model.TypedExplainSpec
import com.ankitatutor.android.data.model.UserProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AdaptiveEngineTest {

    private val fixedToday = LocalDate.of(2026, 12, 19)

    private fun sampleTopic(id: String, title: String) = TeacherTopic(
        id = id,
        title = title,
        pillar = "Java",
        day = 0,
        goal = "Master $title",
        step1 = LessonStep("Idea", "Core idea"),
        animation = AnimationSpec("Anim", "row", listOf(AnimationFrame("Step 1", listOf("A")))),
        check = CrossQuestionSpec(
            question = "Q1?",
            options = listOf("A", "B"),
            correctIndex = 0,
            explanation = "Why",
            altTitle = "Alt",
            altBody = "Alt body",
            altAnimation = AnimationSpec("Alt", "row", listOf(AnimationFrame("Alt 1", listOf("B")))),
            retry = McqItem("Retry?", listOf("A", "B"), 1, "Why"),
            simple = "Simple",
            harder = McqItem("Hard?", listOf("A", "B"), 0, "Why"),
        ),
        step2 = LessonStep("Deeper", "More nuance"),
        typed = TypedExplainSpec(
            prompt = "Explain back",
            rubric = listOf(
                RubricPoint("Key 1", listOf("hashcode", "bucket")),
                RubricPoint("Key 2", listOf("equals")),
                RubricPoint("Key 3", listOf("resize", "0.75")),
            ),
            modelAnswer = "Model",
            altExample = "Alt",
            retryPrompt = "Retry",
        ),
    )

    @Test
    fun `first-try mastery marks topic understood and schedules +7d`() {
        val updated = AdaptiveEngine.computeUpdatedMastery(
            current = TopicMastery(),
            check1Outcome = "first",
            typedOutcome = "first",
            harderCorrect = 1,
            today = fixedToday,
        )
        assertEquals(78, updated.score)
        assertEquals("understood", updated.status)
        assertEquals("2026-12-26", updated.due)
        assertEquals(1, updated.attempts)
        assertEquals(2, updated.correct)
    }

    @Test
    fun `weak outcome caps score and schedules revision tomorrow`() {
        val updated = AdaptiveEngine.computeUpdatedMastery(
            current = TopicMastery(score = 60, status = "learning"),
            check1Outcome = "weak",
            typedOutcome = "reteach",
            harderCorrect = 0,
            today = fixedToday,
        )
        assertEquals("weak", updated.status)
        assertEquals("2026-12-20", updated.due)
        assertTrue(updated.score <= 57)
    }

    @Test
    fun `nextTopicInfo prioritizes overdue revisions over new topics`() {
        val curriculum = CurriculumData(
            topics = listOf(
                sampleTopic("hash", "HashMap"),
                sampleTopic("payments", "Payments Idempotency"),
            ),
        )
        val progress = UserProgress(
            mastery = mapOf(
                "payments" to TopicMastery(score = 35, status = "weak", due = "2026-12-18", last = "2026-12-17"),
            ),
        )
        val next = AdaptiveEngine.nextTopicInfo(curriculum, progress, fixedToday)
        assertEquals("payments", next.topic.id)
        assertTrue(next.reason.contains("Revision is due"))
    }

    @Test
    fun `DSA spaced repetition advances +3d to +7d to +21d then graduates`() {
        val failed = AdaptiveEngine.updateRedoSchedule(null, "3Sum", "failed", fixedToday)
        assertEquals(0, failed.stage)
        assertEquals("2026-12-22", failed.nextDueDate)

        val review1 = AdaptiveEngine.updateRedoSchedule(failed, "3Sum", "alone", fixedToday.plusDays(3))
        assertEquals(1, review1.stage)
        assertEquals("2026-12-29", review1.nextDueDate)

        val review2 = AdaptiveEngine.updateRedoSchedule(review1, "3Sum", "alone", fixedToday.plusDays(10))
        assertEquals(2, review2.stage)
        assertEquals("2027-01-19", review2.nextDueDate)

        val review3 = AdaptiveEngine.updateRedoSchedule(review2, "3Sum", "alone", fixedToday.plusDays(31))
        assertEquals(3, review3.stage)
        assertEquals("", review3.nextDueDate)
    }

    @Test
    fun `Leitner flashcard scheduling promotes and resets cleanly`() {
        val b0 = AdaptiveEngine.updateFlashcardSrs(null, knewIt = true, today = fixedToday)
        assertEquals(0, b0.box)
        assertEquals("2026-12-20", b0.nextDueDate)

        val b1 = AdaptiveEngine.updateFlashcardSrs(b0, knewIt = true, today = fixedToday.plusDays(1))
        assertEquals(1, b1.box)
        assertEquals("2026-12-23", b1.nextDueDate)

        val reset = AdaptiveEngine.updateFlashcardSrs(b1, knewIt = false, today = fixedToday.plusDays(4))
        assertEquals(0, reset.box)
    }

    @Test
    fun `typed explanation evaluator passes at 2 of 3 rubric points`() {
        val rubric = sampleTopic("hash", "HashMap").typed.rubric
        val passEval = AdaptiveEngine.evaluateTypedExplanation(
            "HashMap uses hashCode to pick a bucket and equals to compare keys.",
            rubric,
        )
        assertTrue(passEval.passed)
        assertEquals(2, passEval.hits)

        val failEval = AdaptiveEngine.evaluateTypedExplanation("It stores stuff fast.", rubric)
        assertFalse(failEval.passed)
        assertEquals(0, failEval.hits)
    }

    @Test
    fun `mergeProgress preserves furthest local and remote progress without loss`() {
        val local = UserProgress(
            done = mapOf("0" to true),
            qstat = mapOf("Two Sum" to "alone", "3Sum" to "failed"),
            notes = mapOf("0" to "Short"),
            quizBest = 14,
            visits = listOf("2026-12-17", "2026-12-18"),
            mastery = mapOf("hash" to TopicMastery(score = 80, status = "understood", last = "2026-12-18")),
        )
        val remote = UserProgress(
            done = mapOf("1" to true),
            qstat = mapOf("Two Sum" to "hint", "3Sum" to "alone"),
            notes = mapOf("0" to "Much longer detailed HashMap notes"),
            quizBest = 19,
            visits = listOf("2026-12-18", "2026-12-19"),
            mastery = mapOf(
                "hash" to TopicMastery(score = 50, status = "learning", last = "2026-12-16"),
                "payments" to TopicMastery(score = 90, status = "understood", last = "2026-12-19"),
            ),
        )
        val merged = AdaptiveEngine.mergeProgress(local, remote)
        assertEquals(true, merged.done["0"])
        assertEquals(true, merged.done["1"])
        assertEquals("alone", merged.qstat["Two Sum"]) // local stronger
        assertEquals("alone", merged.qstat["3Sum"]) // remote stronger
        assertEquals("Much longer detailed HashMap notes", merged.notes["0"])
        assertEquals(19, merged.quizBest)
        assertEquals(80, merged.mastery["hash"]?.score)
        assertEquals(90, merged.mastery["payments"]?.score)
        assertEquals(3, merged.visits.size)
        assertEquals(3, AdaptiveEngine.calculateStreakDays(merged.visits, fixedToday))
    }
}
