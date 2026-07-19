package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeGeneratorParityTest {
    @Test fun simpleGeneratorIsDeterministicAndVariesBySeed() {
        assertEquals(generateSimpleRound(11u), generateSimpleRound(11u))
        assertNotEquals(generateSimpleRound(11u).solution.points, generateSimpleRound(12u).solution.points)
    }

    @Test fun simpleRoundsProduceFourSolvableFieldsAcrossSeeds() {
        (0u..50u).forEach { seed ->
            val round = generateSimpleRound(seed)
            assertEquals(4, round.puzzle.expectedFieldCount)
            assertEquals(4, createLabelingState(round.puzzle, round.solution).cells.size)
            val thermodynamic = auditRoundThermodynamicRealizability(round.puzzle, round.solution)
            assertTrue("seed $seed: ${thermodynamic.violations}", thermodynamic.valid)
        }
    }

    @Test fun limitedRoundsProduceSixFieldsAndPassDiagramAudit() {
        (0u..20u).forEach { seed ->
            val round = generateLimitedRound(seed)
            assertEquals(6, round.puzzle.expectedFieldCount)
            val audit = auditPhaseEquilibria(round.puzzle, round.solution)
            assertTrue("seed $seed: ${audit.violations.joinToString { it.ruleId }}", audit.valid)
            assertTrue(auditRoundThermodynamicRealizability(round.puzzle, round.solution).valid)
        }
    }

    @Test fun completeSolutionFamiliesAreDeterministicAndSolvable() {
        listOf("complete-solid-solution", "maximum-melting", "minimum-melting").forEach { variant ->
            (0u..10u).forEach { seed ->
                val round = generateCompleteSolutionRound(seed, variant = variant)
                assertEquals(round.puzzle.expectedFieldCount, createLabelingState(round.puzzle, round.solution).cells.size)
                assertTrue("$variant $seed", auditPhaseEquilibria(round.puzzle, round.solution).valid)
            }
        }
    }

    @Test fun solidMiscibilityAndSpinodalUseOneEquilibriumFieldPartition() {
        listOf(false, true).forEach { spinodal ->
            (0u..10u).forEach { seed ->
                val round = generateSolidMiscibilityRound(seed, includeSpinodal = spinodal)
                assertEquals(4, round.puzzle.expectedFieldCount)
                assertEquals(4, createLabelingState(round.puzzle, round.solution).cells.size)
                val audit = auditPhaseEquilibria(round.puzzle, round.solution)
                assertTrue("spinodal=$spinodal seed=$seed ${audit.violations}", audit.valid)
            }
        }
    }

    @Test fun fixedCompositionCompoundFamiliesOwnTheirFormulaSiteAndPassAudits() {
        listOf<(UInt) -> GeneratedRound>(
            { generateCompoundRound(it) },
            { generateIncongruentCompoundRound(it) },
        ).forEach { generator ->
            (0u..10u).forEach { seed ->
                val round = generator(seed)
                assertEquals(1, round.puzzle.intermediateCompositions.size)
                assertEquals("AB", round.puzzle.intermediateCompositions.first().label)
                val diagramAudit = auditPhaseEquilibria(round.puzzle, round.solution)
                assertTrue("${round.family} $seed ${diagramAudit.violations}", diagramAudit.valid)
                val thermo = auditRoundThermodynamicRealizability(round.puzzle, round.solution)
                assertTrue("${round.family} $seed ${thermo.violations}", thermo.valid)
            }
        }
    }

    @Test fun polymorphAndOrderingFamiliesGenerateAcrossSeeds() {
        (0u..20u).forEach { seed ->
            listOf(
                generateSubsolidusPolymorph(seed),
                generateSuperlatticeSolution(seed, variant = "superlattice"),
            ).forEach { round ->
                val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
                val audit = auditPhaseEquilibria(adapted.puzzle, adapted.solution)
                assertTrue("${round.puzzle.id}: ${audit.violations.joinToString { it.message }}", audit.valid)
            }
            assertTrue(generateSuperlatticeSolution(seed, variant = "secondary-solution").solution.expectedFields.isNotEmpty())
        }
    }

    @Test fun coupledAndSolidStateReactionFamiliesGenerateAcrossSeeds() {
        (0u..20u).forEach { seed ->
            listOf(
                generateCoupledEutecticPeritectic(seed),
                generatePeritectoidSystem(seed),
                generateMonotecticRound(seed),
                generateSolidDecompositionSystem(seed, reactionType = "eutectoid"),
                generateSolidDecompositionSystem(seed, reactionType = "monotectoid"),
                generateCatatecticSystem(seed),
            ).forEach { round ->
                val adapted = if (round.family == "rule-composed") round.puzzle to round.solution
                    else adaptPhaseIdentities(round.puzzle, round.solution).let { it.puzzle to it.solution }
                val phaseAudit = auditPhaseEquilibria(adapted.first, adapted.second)
                assertTrue("${round.puzzle.id}: ${phaseAudit.violations.joinToString { it.message }}", phaseAudit.valid)
                val thermoAudit = auditRoundThermodynamicRealizability(adapted.first, adapted.second)
                assertTrue("${round.puzzle.id}: ${thermoAudit.violations.joinToString { it.message }}", thermoAudit.valid)
            }
        }
    }

    @Test fun immiscibilityAndSpinodalKernelsGenerateAcrossSeeds() {
        (0u..20u).forEach { seed ->
            listOf(
                generateImmiscibleHard(seed, "syntectic"),
                generateImmiscibleHard(seed, "liquid-spinodal"),
                generateImmiscibleHard(seed, "liquid-spinodal", metastable = true),
            ).forEach { round ->
                val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
                val phaseAudit = auditPhaseEquilibria(adapted.puzzle, adapted.solution)
                assertTrue("${round.puzzle.id}: ${phaseAudit.violations.joinToString { it.message }}", phaseAudit.valid)
                assertEquals(8, adapted.puzzle.expectedFieldCount)
            }
        }
    }
}
