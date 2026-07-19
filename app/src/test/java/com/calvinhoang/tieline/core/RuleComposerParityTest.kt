package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleComposerParityTest {
    @Test fun normalAndHardGrammarCoversEveryFeaturedFeature() {
        listOf("normal", "hard").forEach { difficulty ->
            COMPOSABLE_BINARY_FEATURES.indices.forEach { index ->
                val round = generateRuleComposedRound(index.toUInt(), difficulty)
                assertEquals(COMPOSABLE_BINARY_FEATURES[index], round.featuredFeature)
                assertEquals(difficulty, round.difficulty)
                assertTrue("$difficulty $index", round.puzzle.expectedFieldCount > 1)
                val audit = auditPhaseEquilibria(round.puzzle, round.solution)
                assertTrue("$difficulty $index: ${audit.violations.joinToString { it.message }}", audit.valid)
            }
        }
    }
}
