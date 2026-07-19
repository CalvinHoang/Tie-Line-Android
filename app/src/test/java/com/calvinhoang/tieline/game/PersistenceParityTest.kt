package com.calvinhoang.tieline.game

import com.calvinhoang.tieline.core.createInitialState
import com.calvinhoang.tieline.core.generateSimpleRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PersistenceParityTest {
    @Test fun untouchedSolvedAndRevealedStatesAreNotResumable() {
        val round = generateSimpleRound(1u)
        val untouched = createInitialState(round.puzzle, 1_000)
        assertFalse(constructionHasProgress(untouched))
        assertTrue(constructionHasProgress(untouched.copy(metrics = untouched.metrics.copy(submitCount = 1))))
        assertFalse(constructionHasProgress(untouched.copy(solved = true, metrics = untouched.metrics.copy(submitCount = 1))))
        assertFalse(constructionHasProgress(untouched.copy(revealed = true, metrics = untouched.metrics.copy(submitCount = 1))))
    }

    @Test fun streakCountsConsecutiveLocalCalendarDays() {
        fun record(date: String, outcome: String = "solved", scored: Boolean = true) = SolveRecord("p-$date", 1u, "normal", "simple-eutectic", outcome, scored, true, 10, 1, "${date}T12:00:00Z")
        val history = listOf(record("2026-07-19"), record("2026-07-18"), record("2026-07-17"), record("2026-07-16", scored = false), record("2026-07-15"))
        assertEquals(3, currentStreak(history, LocalDate.of(2026, 7, 19)))
    }
}
