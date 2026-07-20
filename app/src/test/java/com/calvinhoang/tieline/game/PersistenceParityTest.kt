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

    @Test fun statisticsMatchTheSourceScoredSolvedRules() {
        fun record(id: String, outcome: String, scored: Boolean, noError: Boolean, elapsed: Long) =
            SolveRecord(id, 1u, "easy", "simple-eutectic", outcome, scored, noError, elapsed, 1, "2026-07-19T12:00:00Z")
        val history = listOf(
            record("one", "solved", true, true, 40_000),
            record("two", "solved", true, false, 55_000),
            record("three", "solved", false, true, 20_000),
            record("four", "failed", true, false, 10_000),
        )

        assertEquals(DifficultyStatistics(2, 50, 40_000), statisticsFor(history, "easy"))
        assertEquals(DifficultyStatistics(0, 0, null), statisticsFor(history, "normal"))
    }

    @Test fun recordsAreUniqueByPuzzleAndCappedAtTwoHundred() {
        val profile = (0..205).fold(defaultProfile()) { current, index ->
            current.withRecord(SolveRecord("p-$index", index.toUInt(), "normal", "family", "solved", true, true, 10, 1, "2026-07-19T12:00:00Z"))
        }
        assertEquals(200, profile.history.size)
        assertEquals("p-6", profile.history.first().puzzleId)
        assertEquals(profile, profile.withRecord(profile.history.last()))
    }
}
