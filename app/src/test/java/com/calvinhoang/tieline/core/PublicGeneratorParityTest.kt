package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicGeneratorParityTest {
    @Test fun publicGeneratorAnnotatesEveryDifficulty() {
        listOf("easy" to 14, "normal" to COMPOSABLE_BINARY_FEATURES.size, "hard" to COMPOSABLE_BINARY_FEATURES.size).forEach { (difficulty, count) ->
            repeat(count) { value ->
                val round = generateRound(value.toUInt(), difficulty)
                assertEquals(difficulty, round.difficulty)
                assertNotNull(round.generationContract)
                assertNotNull(round.featureCounts)
                assertNotNull(round.thermodynamicCertificate)
                assertTrue(round.layoutQualityScore!! > 0)
            }
        }
    }
}
