package com.ankitatutor.android.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class InterviewTimerEngineTest {

    @Test
    fun `90-second pitch transitions cleanly across all 4 phases`() {
        val preset = InterviewTimerPresets.pitch90
        assertEquals(90, preset.totalSeconds)

        val p0 = InterviewTimerPresets.activePhaseForElapsed(preset, 0)
        assertEquals("Role & Stack", p0.phase.name)
        assertEquals(20, p0.phaseRemainingSeconds)
        assertEquals(90, p0.totalRemainingSeconds)

        val p1 = InterviewTimerPresets.activePhaseForElapsed(preset, 25)
        assertEquals("Flagship Project", p1.phase.name)
        assertEquals(35, p1.phaseRemainingSeconds)

        val p3 = InterviewTimerPresets.activePhaseForElapsed(preset, 85)
        assertEquals("Why Here / Now", p3.phase.name)
        assertEquals(5, p3.phaseRemainingSeconds)
        assertEquals("00:05", InterviewTimerPresets.formatMmSs(p3.totalRemainingSeconds))
    }

    @Test
    fun `DSA 25-minute solve loop totals 1500 seconds and clamps past completion`() {
        val preset = InterviewTimerPresets.dsaSolveLoop
        assertEquals(1500, preset.totalSeconds)
        val end = InterviewTimerPresets.activePhaseForElapsed(preset, 9999)
        assertEquals(4, end.phaseIndex)
        assertEquals(0, end.totalRemainingSeconds)
        assertEquals("00:00", InterviewTimerPresets.formatMmSs(end.totalRemainingSeconds))
    }
}
