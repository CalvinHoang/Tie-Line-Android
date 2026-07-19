package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseIdentityAdapterParityTest {
    @Test fun infersLowAlphaAndHighBetaForCompleteRangePolymorph() {
        val round = generateSubsolidusPolymorph(4u)
        val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
        val low = adapted.puzzle.phases.first { it.temperatureRole == "low-temperature" }
        val high = adapted.puzzle.phases.first { it.temperatureRole == "high-temperature" }
        assertEquals("delta", low.id); assertEquals("α", low.symbol); assertEquals("complete-range", low.compositionRole)
        assertEquals("gamma", high.id); assertEquals("β", high.symbol); assertEquals("complete-range", high.compositionRole)
        assertEquals(2, adapted.identityPlan.answerAutomorphisms.size)
        assertTrue(auditPhaseEquilibria(adapted.puzzle, adapted.solution).valid)
    }

    @Test fun infersTerminalAndIntermediateRolesInCoupledSystem() {
        val round = generateCoupledEutecticPeritectic(5u)
        val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
        assertEquals("α", adapted.puzzle.phases.first { it.compositionRole == "a-terminal" }.symbol)
        assertEquals("γ", adapted.puzzle.phases.first { it.compositionRole == "intermediate" }.symbol)
        assertEquals("β", adapted.puzzle.phases.first { it.compositionRole == "b-terminal" }.symbol)
        assertEquals(1, adapted.identityPlan.answerAutomorphisms.size)
        assertTrue(auditPhaseEquilibria(adapted.puzzle, adapted.solution).valid)
    }

    @Test fun infersOrderedAlphaPrimeDerivative() {
        val round = generateSuperlatticeSolution(6u)
        val inferred = inferPhaseIdentityInputs(round.puzzle, round.solution)
        val orderedFacts = inferred.inferredFacts.first { it.sourceKey == "delta" }
        assertEquals("gamma", orderedFacts.derivativeOf)
        assertTrue(orderedFacts.touchesA); assertTrue(orderedFacts.touchesB)
        val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
        assertEquals(listOf("α", "α′"), listOf(adapted.puzzle.phases.first { it.id == "gamma" }.symbol, adapted.puzzle.phases.first { it.id == "delta" }.symbol))
        assertTrue(auditPhaseEquilibria(adapted.puzzle, adapted.solution).valid)
    }

    @Test fun remapsEveryPhaseReference() {
        val round = generateCompoundRound(0u, "normal")
        val adapted = adaptPhaseIdentities(round.puzzle, round.solution)
        val defined = adapted.puzzle.phases.map { it.id }.toSet()
        val references = buildList {
            adapted.solution.expectedFields.forEach { addAll(it.expectedAssemblage) }
            adapted.solution.invariants.forEach { invariant ->
                addAll(invariant.expectedAssemblage); addAll(invariant.reactantPhaseIds ?: emptyList()); addAll(invariant.productPhaseIds ?: emptyList()); addAll(invariant.phaseCompositionRoleIds?.keys ?: emptySet())
            }
            adapted.puzzle.requiredInvariants.forEach { invariant ->
                addAll(invariant.expectedAssemblage); addAll(invariant.reactantPhaseIds ?: emptyList()); addAll(invariant.productPhaseIds ?: emptyList()); addAll(invariant.phaseCompositionRoleIds?.keys ?: emptySet())
            }
            adapted.puzzle.intermediateCompositions.forEach { addAll(it.phaseIds) }
        }
        assertTrue(references.all { it in defined })
    }
}
