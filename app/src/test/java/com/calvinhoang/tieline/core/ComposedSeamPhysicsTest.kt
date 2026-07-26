package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposedSeamPhysicsTest {
    private val completeSolutionFeatures = setOf(
        "complete-solid-solution",
        "maximum-melting",
        "minimum-melting",
    )

    @Test
    fun hardMinimumMeltingSeedUsesATerminalSolutionSeam() {
        val round = generateRuleComposedRound(2214621214u, "hard")
        val seam = round.puzzle.phases.single { it.partialSolubility == true && it.compositionRole == "b-terminal" }

        assertEquals("minimum-melting", round.featuredFeature)
        assertEquals("terminal-solid", seam.kind)
        assertNull(seam.compositionSiteId)
        assertNull(seam.fixedCompositionBPercent)
        assertTrue(round.solution.curves.any { it.semanticRole?.endsWith("-terminal-solidus") == true })
        assertTrue(round.solution.curves.any { it.semanticRole?.endsWith("-terminal-solvus") == true })
        assertFalse(
            round.solution.curves.any { curve ->
                curve.semanticRole?.startsWith("alpha-composed-line-") == true
            },
        )
        assertTrue(auditPhaseEquilibria(round.puzzle, round.solution).valid)
    }

    @Test
    fun completeSolutionComposedSeedsKeepTerminalSeamMetadataAndCurves() {
        listOf("normal", "hard").forEach { difficulty ->
            repeat(96) { rawSeed ->
                val round = generateRuleComposedRound(rawSeed.toUInt(), difficulty)
                if (round.featuredFeature !in completeSolutionFeatures) return@repeat

                val seam = round.puzzle.phases.singleOrNull { phase ->
                    phase.partialSolubility == true &&
                        phase.compositionRole in setOf("a-terminal", "b-terminal")
                }
                assertTrue("$difficulty $rawSeed has no repaired terminal seam", seam != null)
                requireNotNull(seam)
                assertEquals("$difficulty $rawSeed", "terminal-solid", seam.kind)
                assertNull("$difficulty $rawSeed", seam.compositionSiteId)
                assertNull("$difficulty $rawSeed", seam.fixedCompositionBPercent)
                assertTrue(
                    "$difficulty $rawSeed has no terminal solidus",
                    round.solution.curves.any { it.semanticRole?.endsWith("-terminal-solidus") == true },
                )
                assertTrue(
                    "$difficulty $rawSeed has no terminal solvus",
                    round.solution.curves.any { it.semanticRole?.endsWith("-terminal-solvus") == true },
                )
                val audit = auditPhaseEquilibria(round.puzzle, round.solution)
                assertTrue(
                    "$difficulty $rawSeed: ${audit.violations.joinToString { it.message }}",
                    audit.valid,
                )
            }
        }
    }
}
