package com.ankitatutor.android.domain

import com.ankitatutor.android.data.model.CompetencyGraph
import com.ankitatutor.android.data.model.CurriculumData
import com.ankitatutor.android.data.model.DsaGuide
import com.ankitatutor.android.data.model.FlashcardSrsItem
import com.ankitatutor.android.data.model.RedoScheduleItem
import com.ankitatutor.android.data.model.RubricPoint
import com.ankitatutor.android.data.model.TeacherTopic
import com.ankitatutor.android.data.model.TopicMastery
import com.ankitatutor.android.data.model.UserProgress
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class NextTopicRecommendation(
    val topic: TeacherTopic,
    val reason: String,
    val difficulty: String,
)

data class RubricCheckResult(
    val label: String,
    val hit: Boolean,
)

data class TypedEvaluation(
    val checks: List<RubricCheckResult>,
    val hits: Int,
    val total: Int,
    val passed: Boolean,
    val aiFeedback: String? = null,
)

/**
 * Pure Kotlin adaptive teaching, mastery scoring, spaced-repetition (+3d/+7d/+21d),
 * and progress-merging engine. 100% unit-testable on the JVM.
 */
object AdaptiveEngine {

    private val REDO_INTERVAL_DAYS = listOf(3L, 7L, 21L)
    private val FLASHCARD_INTERVAL_DAYS = listOf(1L, 3L, 7L, 14L, 30L)

    fun todayIso(today: LocalDate = LocalDate.now()): String = today.toString()

    fun addDaysIso(days: Long, today: LocalDate = LocalDate.now()): String =
        today.plusDays(days).toString()

    fun masteryOf(progress: UserProgress, topicId: String): TopicMastery =
        progress.mastery[topicId] ?: TopicMastery()

    fun statusLabel(mastery: TopicMastery): String = when (mastery.status) {
        "understood" -> "Understood"
        "weak" -> "Weak · revise"
        "learning" -> "Learning"
        else -> "Not started"
    }

    fun weakTopics(curriculum: CurriculumData, progress: UserProgress): List<TeacherTopic> =
        curriculum.topics.filter { masteryOf(progress, it.id).status == "weak" }

    fun understoodTopics(curriculum: CurriculumData, progress: UserProgress): List<TeacherTopic> =
        curriculum.topics.filter { masteryOf(progress, it.id).status == "understood" }

    fun dueTopics(
        curriculum: CurriculumData,
        progress: UserProgress,
        today: LocalDate = LocalDate.now(),
    ): List<TeacherTopic> {
        val todayStr = todayIso(today)
        return curriculum.topics.filter { topic ->
            val m = masteryOf(progress, topic.id)
            m.due.isNotBlank() && m.due <= todayStr && m.status != "understood"
        }
    }

    fun nextTopicInfoOrNull(
        curriculum: CurriculumData,
        progress: UserProgress,
        today: LocalDate = LocalDate.now(),
    ): NextTopicRecommendation? {
        if (curriculum.topics.isEmpty()) return null
        return nextTopicInfo(curriculum, progress, today)
    }

    fun nextTopicInfo(
        curriculum: CurriculumData,
        progress: UserProgress,
        today: LocalDate = LocalDate.now(),
    ): NextTopicRecommendation {
        val due = dueTopics(curriculum, progress, today)
        if (due.isNotEmpty()) {
            val top = due.first()
            return NextTopicRecommendation(
                topic = top,
                reason = "Revision is due for ${top.title} — you found it tricky last time, so we repair it first while it is fresh.",
                difficulty = "Foundation — slower, more examples",
            )
        }
        val started = curriculum.topics
            .filter { masteryOf(progress, it.id).status == "learning" }
            .sortedBy { masteryOf(progress, it.id).score }
        if (started.isNotEmpty()) {
            val top = started.first()
            return NextTopicRecommendation(
                topic = top,
                reason = "You started ${top.title} and scored ${masteryOf(progress, top.id).score}% — let's finish understanding it before moving on.",
                difficulty = "Standard",
            )
        }
        val fresh = curriculum.topics.filter { masteryOf(progress, it.id).status == "new" }
        if (fresh.isNotEmpty()) {
            val top = fresh.first()
            val diff = if (progress.diag?.level == "strong") {
                "Stretch — harder follow-ups"
            } else {
                "Standard"
            }
            return NextTopicRecommendation(
                topic = top,
                reason = "Next new topic in your course order: ${top.title}.",
                difficulty = diff,
            )
        }
        val lowest = curriculum.topics.minByOrNull { masteryOf(progress, it.id).score }
            ?: curriculum.topics.first()
        return NextTopicRecommendation(
            topic = lowest,
            reason = "All topics understood once — now we strengthen your lowest score: ${lowest.title} (${masteryOf(progress, lowest.id).score}%).",
            difficulty = "Stretch — harder follow-ups",
        )
    }

    /**
     * Computes updated TopicMastery at the end of a Teacher session.
     * Mirrors the starter app's exact adaptive scoring curve.
     */
    fun computeUpdatedMastery(
        current: TopicMastery,
        check1Outcome: String, // "first" | "reteach" | "weak" | ""
        typedOutcome: String, // "first" | "reteach" | "weak" | ""
        harderCorrect: Int,
        today: LocalDate = LocalDate.now(),
    ): TopicMastery {
        var score = current.score
        when (check1Outcome) {
            "first" -> score += 35
            "reteach" -> score += 22
            "weak" -> score = min(score, 35)
        }
        when (typedOutcome) {
            "first" -> score += 35
            "reteach" -> score += 22
            "weak" -> score = min(score, 45)
        }
        score += harderCorrect * 8
        score = score.coerceIn(0, 100)

        val isWeak = check1Outcome == "weak" || typedOutcome == "weak"
        val isUnderstood = !isWeak && score >= 70 && check1Outcome.isNotBlank() && typedOutcome.isNotBlank()
        val newStatus = when {
            isWeak -> "weak"
            isUnderstood -> "understood"
            else -> "learning"
        }
        val nextDueDays = when {
            isWeak -> 1L
            isUnderstood -> 7L
            else -> 3L
        }
        val correctDelta =
            (if (check1Outcome == "first" || check1Outcome == "reteach") 1 else 0) +
                (if (typedOutcome == "first" || typedOutcome == "reteach") 1 else 0)

        return current.copy(
            score = score,
            status = newStatus,
            attempts = current.attempts + 1,
            correct = current.correct + correctDelta,
            due = addDaysIso(nextDueDays, today),
            last = todayIso(today),
        )
    }

    /**
     * Real spaced-repetition schedule for DSA questions (+3d -> +7d -> +21d -> graduated).
     */
    fun updateRedoSchedule(
        existing: RedoScheduleItem?,
        question: String,
        outcome: String, // "alone" | "hint" | "failed"
        today: LocalDate = LocalDate.now(),
    ): RedoScheduleItem {
        val todayStr = todayIso(today)
        return when (outcome) {
            "alone" -> {
                if (existing == null) {
                    RedoScheduleItem(
                        question = question,
                        stage = REDO_INTERVAL_DAYS.size,
                        nextDueDate = "",
                        lastReviewedDate = todayStr,
                        lastOutcome = "alone",
                    )
                } else {
                    val nextStage = existing.stage + 1
                    if (nextStage >= REDO_INTERVAL_DAYS.size) {
                        RedoScheduleItem(
                            question = question,
                            stage = REDO_INTERVAL_DAYS.size,
                            nextDueDate = "",
                            lastReviewedDate = todayStr,
                            lastOutcome = "alone",
                        )
                    } else {
                        RedoScheduleItem(
                            question = question,
                            stage = nextStage,
                            nextDueDate = addDaysIso(REDO_INTERVAL_DAYS[nextStage], today),
                            lastReviewedDate = todayStr,
                            lastOutcome = "alone",
                        )
                    }
                }
            }
            "hint" -> {
                val stage = (existing?.stage ?: 0).coerceAtMost(1)
                RedoScheduleItem(
                    question = question,
                    stage = stage,
                    nextDueDate = addDaysIso(REDO_INTERVAL_DAYS[stage], today),
                    lastReviewedDate = todayStr,
                    lastOutcome = "hint",
                )
            }
            else -> { // "failed" resets to stage 0 (+3 days)
                RedoScheduleItem(
                    question = question,
                    stage = 0,
                    nextDueDate = addDaysIso(REDO_INTERVAL_DAYS[0], today),
                    lastReviewedDate = todayStr,
                    lastOutcome = "failed",
                )
            }
        }
    }

    /**
     * Returns DSA questions currently in the redo queue, sorted with overdue items first.
     */
    fun dueRedoQuestions(
        progress: UserProgress,
        today: LocalDate = LocalDate.now(),
    ): List<RedoScheduleItem> {
        val todayStr = todayIso(today)
        val scheduled = progress.redoSchedule.values
            .filter { it.nextDueDate.isNotBlank() && it.stage < REDO_INTERVAL_DAYS.size }
            .toMutableList()

        // Ensure any web-imported hint/failed qstat without explicit schedule also appears
        val scheduledNames = scheduled.map { it.question }.toSet()
        progress.qstat.forEach { (q, stat) ->
            if ((stat == "hint" || stat == "failed") && q !in scheduledNames) {
                scheduled.add(
                    RedoScheduleItem(
                        question = q,
                        stage = 0,
                        nextDueDate = todayStr,
                        lastReviewedDate = "",
                        lastOutcome = stat,
                    ),
                )
            }
        }
        return scheduled.sortedWith(
            compareBy<RedoScheduleItem> { it.nextDueDate > todayStr }
                .thenBy { it.nextDueDate }
                .thenBy { it.question },
        )
    }

    /**
     * Leitner flashcard scheduling: known promotes box (+1d, +3d, +7d, +14d, +30d);
     * still learning resets to box 0 (+1d).
     */
    fun updateFlashcardSrs(
        existing: FlashcardSrsItem?,
        knewIt: Boolean,
        today: LocalDate = LocalDate.now(),
    ): FlashcardSrsItem {
        val nextBox = if (knewIt) {
            min((existing?.box ?: -1) + 1, FLASHCARD_INTERVAL_DAYS.lastIndex)
        } else {
            0
        }
        return FlashcardSrsItem(
            box = nextBox,
            nextDueDate = addDaysIso(FLASHCARD_INTERVAL_DAYS[nextBox], today),
            lastReviewedDate = todayIso(today),
        )
    }

    fun evaluateTypedExplanation(
        answer: String,
        rubric: List<RubricPoint>,
    ): TypedEvaluation {
        val normalized = " ${answer.lowercase()} "
        val checks = rubric.map { point ->
            val hit = point.keywords.any { kw -> normalized.contains(kw.lowercase()) }
            RubricCheckResult(label = point.label, hit = hit)
        }
        val hits = checks.count { it.hit }
        val threshold = ceil(rubric.size * 2.0 / 3.0).toInt()
        return TypedEvaluation(
            checks = checks,
            hits = hits,
            total = rubric.size,
            passed = hits >= threshold,
        )
    }

    fun calculateStreakDays(visits: List<String>, today: LocalDate = LocalDate.now()): Int {
        if (visits.isEmpty()) return 0
        val uniqueDates = visits.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
        var cursor = if (today in uniqueDates) today else today.minusDays(1)
        var streak = 0
        while (cursor in uniqueDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    fun nextUnfinishedDayId(progress: UserProgress, totalDays: Int = 56): Int {
        for (i in 0 until totalDays) {
            if (progress.done[i.toString()] != true) return i
        }
        return (totalDays - 1).coerceAtLeast(0)
    }

    fun guideFor(curriculum: CurriculumData, question: String): DsaGuide {
        curriculum.guides.firstOrNull { it.question.equals(question, ignoreCase = true) }?.let { return it }
        val s = question.lowercase()
        return when {
            Regex("palindrom|substring|window").containsMatchIn(s) -> DsaGuide(
                question,
                "Sliding window / two pointers",
                "Define what makes the window valid, expand right, shrink left when invalid. State the invariant aloud before coding.",
                "Usually O(n) time",
                "Expand right -> fix validity by moving left -> record best.",
            )
            Regex("tree|bst|ancestor").containsMatchIn(s) -> DsaGuide(
                question,
                "Tree DFS/BFS",
                "Decide what each recursive call returns to its parent; handle null first. BFS with a queue for level-order thinking.",
                "O(n) time, O(h) stack",
                "dfs(node): base case null; combine left/right results.",
            )
            Regex("list|node").containsMatchIn(s) -> DsaGuide(
                question,
                "Linked list",
                "Use a dummy head node and fast/slow pointers where distance matters. Draw pointers before coding.",
                "O(n) time, O(1) space",
                "ListNode dummy = new ListNode(0, head);",
            )
            Regex("graph|island|grid|water|region|orange|course").containsMatchIn(s) -> DsaGuide(
                question,
                "Graph BFS/DFS",
                "Model nodes/edges, mark visited before enqueueing, choose BFS for shortest steps and DFS for reachability.",
                "O(V+E)",
                "Queue + visited set; process level by level if counting steps.",
            )
            Regex("coin|stairs|robber|paths|subsequence|target|interleaving|decode|stock with|product subarray").containsMatchIn(s) -> DsaGuide(
                question,
                "Dynamic programming",
                "Say state, transition and base case aloud first. Start with a table, then compress space if only the last row matters.",
                "State count * transition cost",
                "dp[i] = best answer considering first i elements.",
            )
            Regex("stack|valid parentheses|reverse polish").containsMatchIn(s) -> DsaGuide(
                question,
                "Stack",
                "Push what you'll need to match or undo later; ArrayDeque, never legacy Stack.",
                "O(n) / O(n)",
                "ArrayDeque<Integer> st = new ArrayDeque<>();",
            )
            Regex("subset|permutation|combination|generate parentheses|word search").containsMatchIn(s) -> DsaGuide(
                question,
                "Backtracking",
                "Choose, explore, un-choose. Prune early; copy the current path when recording.",
                "Exponential — bound it aloud",
                "void bt(...) { if (done) record; for (choice) { add; bt; remove; } }",
            )
            Regex("interval|meeting").containsMatchIn(s) -> DsaGuide(
                question,
                "Intervals",
                "Sort by start, then sweep once maintaining the current merged/active interval.",
                "O(n log n)",
                "Sort, sweep, merge or count overlaps.",
            )
            Regex("search|rotated|matrix|koko|minimum in").containsMatchIn(s) -> DsaGuide(
                question,
                "Binary search",
                "Identify the monotonic predicate; overflow-safe mid; keep bounds consistent.",
                "O(log n)",
                "while (lo <= hi) { int mid = lo + (hi - lo) / 2; ... }",
            )
            Regex("kth|top k|closest|stone|stream").containsMatchIn(s) -> DsaGuide(
                question,
                "Heap",
                "A size-K heap keeps the current best K; the top is the weakest of them.",
                "O(n log k)",
                "PriorityQueue with explicit comparator; watch overflow.",
            )
            Regex("stack|parentheses|reverse polish").containsMatchIn(s) -> DsaGuide(
                question,
                "Stack",
                "Push what you'll need to match or undo later; ArrayDeque, never legacy Stack.",
                "O(n) / O(n)",
                "ArrayDeque<Integer> st = new ArrayDeque<>();",
            )
            Regex("timed|mixed|unseen|weakest|full loop|sql|queries").containsMatchIn(s) -> DsaGuide(
                question,
                "Timed simulation",
                "Real conditions: timer visible, speak throughout, clarify -> brute force -> pattern -> code -> test -> log. No pausing.",
                "25 min per question",
                "Afterwards: mark Alone / Hint / Failed and queue redos +3d, +7d, +21d.",
            )
            else -> DsaGuide(
                question,
                "Hashing / pattern first",
                "Clarify constraints, state brute force + complexity, then name the pattern that removes repeated work. Test empty, single, duplicates.",
                "State it before coding",
                "HashMap.merge(k, 1, Integer::sum) for counting;\ngetOrDefault for frequency.",
            )
        }
    }

    /**
     * Lossless merge compatible with the starter web app's `mergeProgress()`.
     * Keeps the furthest progress per topic, highest question outcome, longest notes,
     * and union of completed items and visits.
     */
    fun mergeProgress(local: UserProgress, remote: UserProgress): UserProgress {
        val mergedDone = local.done.toMutableMap().apply {
            remote.done.forEach { (k, v) -> if (v) put(k, true) }
        }
        val mergedKnown = local.known.toMutableMap().apply {
            remote.known.forEach { (k, v) -> if (v) put(k, true) }
        }
        val mergedBank = local.bank.toMutableMap().apply {
            remote.bank.forEach { (k, v) -> if (v) put(k, true) }
        }
        val mergedChecks = local.checks.mapValues { it.value.toMutableMap() }.toMutableMap()
        remote.checks.forEach { (dayKey, map) ->
            val target = mergedChecks.getOrPut(dayKey) { mutableMapOf() }
            map.forEach { (idx, v) -> if (v) target[idx] = true }
        }
        val rank = mapOf("failed" to 1, "hint" to 2, "alone" to 3)
        val mergedQstat = local.qstat.toMutableMap().apply {
            remote.qstat.forEach { (q, v) ->
                val curRank = rank[this[q]] ?: 0
                val remRank = rank[v] ?: 0
                if (remRank > curRank) put(q, v)
            }
        }
        val mergedNotes = local.notes.toMutableMap().apply {
            remote.notes.forEach { (k, v) ->
                if ((this[k]?.length ?: 0) < v.length) put(k, v)
            }
        }
        val mergedMastery = local.mastery.toMutableMap().apply {
            remote.mastery.forEach { (id, b) ->
                val a = this[id]
                if (a == null || b.last > a.last || (b.last == a.last && b.score > a.score)) {
                    put(id, b)
                }
            }
        }
        val mergedRedo = local.redoSchedule.toMutableMap().apply {
            remote.redoSchedule.forEach { (q, b) ->
                val a = this[q]
                if (a == null || b.lastReviewedDate > a.lastReviewedDate || b.stage > a.stage) {
                    put(q, b)
                }
            }
        }
        val mergedFlashSrs = local.flashcardSrs.toMutableMap().apply {
            remote.flashcardSrs.forEach { (id, b) ->
                val a = this[id]
                if (a == null || b.lastReviewedDate > a.lastReviewedDate || b.box > a.box) {
                    put(id, b)
                }
            }
        }
        val mergedVisits = (local.visits + remote.visits).distinct().sorted()
        val mergedDiag = when {
            remote.diag == null -> local.diag
            local.diag == null -> remote.diag
            remote.diag.date >= local.diag.date -> remote.diag
            else -> local.diag
        }

        val mergedAxes = local.competencyGraph.axes.toMutableMap().apply {
            remote.competencyGraph.axes.forEach { (k, v) ->
                val cur = this[k] ?: 30
                this[k] = max(cur, v)
            }
        }
        val mergedStrengths = local.competencyGraph.strengths.toMutableMap().apply {
            remote.competencyGraph.strengths.forEach { (k, v) ->
                this[k] = max(this[k] ?: 0, v)
            }
        }
        val mergedStruggles = local.competencyGraph.struggles.toMutableMap().apply {
            remote.competencyGraph.struggles.forEach { (k, v) ->
                this[k] = max(this[k] ?: 0, v)
            }
        }
        val mergedScans = (local.competencyGraph.scanHistory + remote.competencyGraph.scanHistory)
            .distinctBy { "${it.question}|${it.date}|${it.score}|${it.verdict}" }
            .sortedByDescending { it.date }
            .take(15)
        val mergedCompetency = CompetencyGraph(
            axes = mergedAxes,
            strengths = mergedStrengths,
            struggles = mergedStruggles,
            scanHistory = mergedScans,
        )

        return local.copy(
            done = mergedDone,
            checks = mergedChecks,
            qstat = mergedQstat,
            notes = mergedNotes,
            known = mergedKnown,
            bank = mergedBank,
            quizBest = max(local.quizBest, remote.quizBest),
            lastDay = max(local.lastDay, remote.lastDay),
            visits = mergedVisits,
            mastery = mergedMastery,
            diag = mergedDiag,
            teacherSessions = max(local.teacherSessions, remote.teacherSessions),
            redoSchedule = mergedRedo,
            flashcardSrs = mergedFlashSrs,
            chatHistory = if (remote.chatHistory.size > local.chatHistory.size) remote.chatHistory else local.chatHistory,
            competencyGraph = mergedCompetency,
        )
    }
}
