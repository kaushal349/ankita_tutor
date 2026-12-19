package com.ankitatutor.android.domain

data class TimerPhase(
    val name: String,
    val durationSeconds: Int,
    val cue: String,
)

data class TimerPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val phases: List<TimerPhase>,
) {
    val totalSeconds: Int
        get() = phases.sumOf { it.durationSeconds }
}

data class ActivePhaseInfo(
    val phaseIndex: Int,
    val phase: TimerPhase,
    val phaseRemainingSeconds: Int,
    val totalRemainingSeconds: Int,
)

/**
 * Guided interview timer presets mapped directly to PrepBoard's curriculum protocols.
 */
object InterviewTimerPresets {

    val dsaSolveLoop = TimerPreset(
        id = "dsa_25",
        title = "DSA 25-Min Solve Loop",
        subtitle = "Clarify -> Brute force -> Pattern -> Java code -> Test",
        phases = listOf(
            TimerPhase("1. Clarify", 2 * 60, "Restate input, output, constraints & edge cases aloud."),
            TimerPhase("2. Brute force", 3 * 60, "State naive approach and complexity before optimizing."),
            TimerPhase("3. Name pattern", 5 * 60, "Identify hashing, sliding window, heap, BFS/DFS, or DP."),
            TimerPhase("4. Code in Java", 10 * 60, "Write clean Java aloud. Use ArrayDeque / HashMap.merge."),
            TimerPhase("5. Test & log", 5 * 60, "Dry-run empty, single, duplicates, overflow. State O(time/space)."),
        ),
    )

    val starStory = TimerPreset(
        id = "star_150",
        title = "STAR Story (2.5 min)",
        subtitle = "Keep every behavioral story crisp & follow-up proofed",
        phases = listOf(
            TimerPhase("Situation", 20, "2 sentences max — set context fast."),
            TimerPhase("Task", 20, "State YOUR exact responsibility."),
            TimerPhase("Action ('I')", 80, "Step by step what YOU built/fixed. Say 'I', not 'we'."),
            TimerPhase("Result + Lesson", 30, "Share a concrete metric/impact + what changed after."),
        ),
    )

    val pitch90 = TimerPreset(
        id = "pitch_90",
        title = "90-Second Pitch",
        subtitle = "Tell me about yourself — present, proof, fit",
        phases = listOf(
            TimerPhase("Role & Stack", 20, "Your current role, years of experience, and core stack (Java, Spring Boot)."),
            TimerPhase("Flagship Project", 40, "Your strongest backend/payments project — architecture, reliability, and ownership."),
            TimerPhase("Result", 15, "One measurable outcome or engineering lesson."),
            TimerPhase("Why Here / Now", 15, "Why this company/role, then stop cleanly."),
        ),
    )

    val backend2Min = TimerPreset(
        id = "backend_120",
        title = "2-Min Spoken Answer",
        subtitle = "Definition -> Internals -> Production Usage -> Trade-off",
        phases = listOf(
            TimerPhase("Definition & Internals", 60, "Explain clearly how it works under the hood."),
            TimerPhase("Where You Used It", 35, "Tie back to Spring Boot, MySQL, Stripe, or AKS."),
            TimerPhase("One Trade-Off", 25, "Name a failure mode, cost, or alternative."),
        ),
    )

    val systemDesign45 = TimerPreset(
        id = "design_45",
        title = "System Design (45 min)",
        subtitle = "6-step structured design round",
        phases = listOf(
            TimerPhase("1. Clarify", 5 * 60, "Scope in/out, users, read/write ratio, consistency, latency."),
            TimerPhase("2. Estimate", 3 * 60, "Order-of-magnitude QPS and storage/year."),
            TimerPhase("3. API & Data Model", 7 * 60, "Endpoints, payload fields, tables & indexes."),
            TimerPhase("4. High-Level Design", 10 * 60, "LB, stateless services, DB, cache, queue. Walk 1 request."),
            TimerPhase("5. Deep Dive", 15 * 60, "Idempotency, webhooks, reconciliation, retries, bottlenecks."),
            TimerPhase("6. Wrap Up", 5 * 60, "Summarize trade-offs and what breaks first at 10x scale."),
        ),
    )

    val all: List<TimerPreset> = listOf(
        dsaSolveLoop,
        starStory,
        pitch90,
        backend2Min,
        systemDesign45,
    )

    fun activePhaseForElapsed(preset: TimerPreset, elapsedSeconds: Int): ActivePhaseInfo {
        val clampedElapsed = elapsedSeconds.coerceIn(0, preset.totalSeconds)
        var acc = 0
        preset.phases.forEachIndexed { idx, phase ->
            val phaseEnd = acc + phase.durationSeconds
            if (clampedElapsed < phaseEnd || idx == preset.phases.lastIndex) {
                val remInPhase = (phaseEnd - clampedElapsed).coerceAtLeast(0)
                return ActivePhaseInfo(
                    phaseIndex = idx,
                    phase = phase,
                    phaseRemainingSeconds = remInPhase,
                    totalRemainingSeconds = (preset.totalSeconds - clampedElapsed).coerceAtLeast(0),
                )
            }
            acc = phaseEnd
        }
        val last = preset.phases.last()
        return ActivePhaseInfo(preset.phases.lastIndex, last, 0, 0)
    }

    fun formatMmSs(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(0)
        val mins = safe / 60
        val secs = safe % 60
        return "%02d:%02d".format(mins, secs)
    }
}
