package com.calvinhoang.tieline.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoundThermodynamicAuditParityTest {
    @Test
    fun generatedHardRoundsLocallyRealizeAllEightInvariantArchetypes() {
        val expected = setOf("eutectic", "eutectoid", "peritectic", "peritectoid", "monotectic", "monotectoid", "syntectic", "catatectic")
        val seen = mutableSetOf<String>()
        for (seed in 0u..29u) {
            val round = generateRound(seed, "hard")
            val audit = auditRoundThermodynamicRealizability(round.puzzle, round.solution)
            assertTrue("seed $seed, ${round.family}: ${audit.violations}", audit.valid)
            assertTrue(audit.certifiedInvariants.size == round.solution.invariants.size)
            seen += round.solution.invariants.map { it.reactionType }
            if (seen == expected) break
        }
        assertTrue("missing ${expected - seen}", seen == expected)
    }

    @Test
    fun invertedMonotecticCoolingReactionIsRejected() {
        val generated = generateMonotecticRound(5u)
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val targetIndex = adapted.solution.invariants.indexOfFirst { it.reactionType == "monotectic" }
        val target = adapted.solution.invariants[targetIndex]
        val invariants = adapted.solution.invariants.toMutableList()
        invariants[targetIndex] = target.copy(
            reactantPhaseIds = target.productPhaseIds,
            productPhaseIds = target.reactantPhaseIds,
        )

        val audit = auditRoundThermodynamicRealizability(adapted.puzzle, adapted.solution.copy(invariants = invariants))

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "local-gibbs-reaction-partition" })
        assertTrue(audit.violations.any { it.ruleId == "local-gibbs-equilibrium-mismatch" })
    }

    @Test
    fun duplicateInvariantCompositionIsRejectedBeforeCertification() {
        val round = generateSimpleRound(7u)
        val invariant = round.solution.invariants.first()
        val roleMap = requireNotNull(invariant.phaseCompositionRoleIds)
        val firstRole = roleMap.getValue(invariant.expectedAssemblage[0])
        val secondRole = roleMap.getValue(invariant.expectedAssemblage[1])
        val firstComposition = round.solution.points.first { it.roleId == firstRole }.point.compositionBPercent
        val points = round.solution.points.map { item ->
            if (item.roleId == secondRole) item.copy(point = item.point.copy(compositionBPercent = firstComposition)) else item
        }

        val audit = auditRoundThermodynamicRealizability(round.puzzle, round.solution.copy(points = points))

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "local-gibbs-composition-invalid" })
    }
}
