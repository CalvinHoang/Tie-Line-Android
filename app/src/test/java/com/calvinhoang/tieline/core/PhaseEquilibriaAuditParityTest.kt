package com.calvinhoang.tieline.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseEquilibriaAuditParityTest {
    @Test
    fun eutectoidIncidenceIsDerivedFromReactionRoles() {
        val generated = generateSolidDecompositionSystem(7u, reactionType = "eutectoid")
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val index = adapted.solution.invariants.indexOfFirst { it.reactionType == "eutectoid" }
        assertTrue(index >= 0)
        val invariant = adapted.solution.invariants[index]
        val parent = invariant.reactantPhaseIds.orEmpty().single()
        val products = invariant.productPhaseIds.orEmpty()
        val invalidIncidence = InvariantIncidence(
            above = listOf(listOf(products[0], products[1])),
            below = listOf(listOf(products[0], parent), listOf(parent, products[1])),
        )
        val invariants = adapted.solution.invariants.toMutableList()
        invariants[index] = invariant.copy(incidence = invalidIncidence)

        val audit = auditPhaseEquilibria(adapted.puzzle, adapted.solution.copy(invariants = invariants))

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "eutectoid-parent-field-incidence" })
    }

    @Test
    fun eutectoidParentCanBeAnIntermediateSolidSolution() {
        val round = (0u..63u)
            .asSequence()
            .map { generateRound(it, "hard") }
            .first { candidate ->
                val phaseById = candidate.puzzle.phases.associateBy { it.id }
                candidate.solution.invariants.any { invariant ->
                    invariant.reactionType == "eutectoid" &&
                        invariant.reactantPhaseIds.orEmpty().singleOrNull()
                            ?.let { phaseById[it]?.kind == "intermediate-solid-solution" } == true
                }
            }

        val audit = auditPhaseEquilibria(round.puzzle, round.solution)

        assertTrue(audit.violations.joinToString { "${it.ruleId}: ${it.message}" }, audit.valid)
    }

    @Test
    fun phaseFamilyVariantRequiresItsOwnFiniteDomain() {
        val generated = generateSubsolidusPolymorph(4u)
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val family = adapted.puzzle.phases
            .filter { it.phaseFamilyId != null }
            .groupBy { it.phaseFamilyId }
            .values
            .first { it.size >= 2 }
        val replaced = family[0].id
        val replacement = family[1].id
        val solution = adapted.solution.copy(
            expectedFields = adapted.solution.expectedFields.map { field ->
                if (field.expectedAssemblage == listOf(replaced)) field.copy(expectedAssemblage = listOf(replacement)) else field
            },
        )

        val audit = auditPhaseEquilibria(adapted.puzzle, solution)

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "phase-variant-finite-domain" })
    }

    @Test
    fun monotecticLiquidParentAndProductSymbolsCannotBeReversed() {
        val generated = generateMonotecticRound(5u)
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val invariant = adapted.solution.invariants.first { it.reactionType == "monotectic" }
        val phaseById = adapted.puzzle.phases.associateBy { it.id }
        val parentId = invariant.reactantPhaseIds.orEmpty().first { phaseById[it]?.kind == "liquid" }
        val productId = invariant.productPhaseIds.orEmpty().first { phaseById[it]?.kind == "liquid" }
        val parentSymbol = phaseById.getValue(parentId).symbol
        val productSymbol = phaseById.getValue(productId).symbol
        val puzzle = adapted.puzzle.copy(
            phases = adapted.puzzle.phases.map { phase ->
                when (phase.id) {
                    parentId -> phase.copy(symbol = productSymbol)
                    productId -> phase.copy(symbol = parentSymbol)
                    else -> phase
                }
            },
        )

        val audit = auditPhaseEquilibria(puzzle, adapted.solution)

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "monotectic-liquid-identity" })
    }

    @Test
    fun catatecticProductFieldMustSpanTheInvariant() {
        val generated = generateCatatecticSystem(4u)
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val invariant = adapted.solution.invariants.first { it.reactionType == "catatectic" }
        val below = requireNotNull(invariant.incidence).below.first().sorted()
        val above = requireNotNull(invariant.incidence).above.first()
        val solution = adapted.solution.copy(
            expectedFields = adapted.solution.expectedFields.map { field ->
                if (field.expectedAssemblage.sorted() == below) field.copy(expectedAssemblage = above) else field
            },
        )

        val audit = auditPhaseEquilibria(adapted.puzzle, solution)

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "catatectic-decomposition-incidence" })
    }

    @Test
    fun liquidSpinodalMustRemainAPairedNonBoundaryGuide() {
        val generated = generateImmiscibleHard(9u, "liquid-spinodal")
        val adapted = adaptPhaseIdentities(generated.puzzle, generated.solution)
        val index = adapted.solution.curves.indexOfFirst { it.boundaryKind == "stability-guide" }
        assertTrue(index >= 0)
        val curves = adapted.solution.curves.toMutableList()
        curves[index] = curves[index].copy(fieldBoundary = true)

        val audit = auditPhaseEquilibria(adapted.puzzle, adapted.solution.copy(curves = curves))

        assertFalse(audit.valid)
        assertTrue(audit.violations.any { it.ruleId == "spinodal-is-stability-guide" })
    }
}
