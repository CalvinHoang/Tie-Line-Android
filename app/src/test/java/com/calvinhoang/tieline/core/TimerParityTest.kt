package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerParityTest {
    @Test fun pauseAccumulatesOnlyForegroundActiveTime() {
        val round = generateSimpleRound(1u)
        val started = createLabelingState(round.puzzle, round.solution, now = 1_000)
        val paused = pauseTimer(started, now = 4_500)

        assertEquals(3_500, paused.metrics.activeMilliseconds)
        assertNull(paused.metrics.timerStartedAt)
        assertEquals(3_500, activeMilliseconds(paused, now = 20_000))
    }

    @Test fun resumeStartsANewActiveIntervalWithoutCountingThePause() {
        val round = generateSimpleRound(1u)
        val paused = pauseTimer(createLabelingState(round.puzzle, round.solution, 1_000), 4_000)
        val resumed = resumeTimer(paused, 10_000)

        assertEquals(5_500, activeMilliseconds(resumed, 12_500))
        assertEquals(10_000L, resumed.metrics.timerStartedAt)
    }

    @Test fun solvedAndEndedScoredAttemptsNeverResume() {
        val round = generateSimpleRound(1u)
        val paused = pauseTimer(createLabelingState(round.puzzle, round.solution, 1_000), 2_000)
        val solved = paused.copy(solved = true)
        val failed = paused.copy(metrics = paused.metrics.copy(scoredAttemptEnded = true))

        assertSame(solved, resumeTimer(solved, 8_000))
        assertSame(failed, resumeTimer(failed, 8_000))
        assertTrue(solved.metrics.timerStartedAt == null && failed.metrics.timerStartedAt == null)
    }
}
