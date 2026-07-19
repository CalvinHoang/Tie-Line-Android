package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhaseIdentityParityTest {
    private fun facts(
        key: String,
        composition: Double,
        touchesA: Boolean = false,
        touchesB: Boolean = false,
        site: String? = null,
        fixed: Double? = null,
        temperature: String? = null,
        derivativeOf: String? = null,
        liquidRole: String? = null,
        anchored: Boolean? = null,
    ) = InferredPhaseFacts(key, touchesA, touchesB, composition, site, fixed, temperature, derivativeOf, liquidRole, anchored)

    private fun phase(
        key: String,
        contract: String,
        state: String = "solid-solution",
        family: String? = null,
        temperature: String? = null,
        relationship: PhaseRelationship? = null,
    ) = SemanticPhaseRecord(key, state, contract, temperature, family, relationship = relationship)

    @Test fun liquidsUseReactionRoleRatherThanCompositionOrder() {
        val plan = derivePhaseIdentity(
            listOf(SemanticPhaseRecord("parent", "liquid"), SemanticPhaseRecord("separated", "liquid")),
            listOf(facts("parent", 72.0, liquidRole = "homogeneous-parent"), facts("separated", 8.0, liquidRole = "immiscible-branch")),
        )
        assertEquals("L₁", plan.phases.single { it.sourceKey == "parent" }.symbol)
        assertEquals("L₂", plan.phases.single { it.sourceKey == "separated" }.symbol)
    }

    @Test fun missingMultiLiquidParentIsRejected() {
        assertThrows(PhaseIdentityError::class.java) {
            derivePhaseIdentity(
                listOf(SemanticPhaseRecord("left", "liquid"), SemanticPhaseRecord("right", "liquid")),
                listOf(facts("left", 20.0), facts("right", 80.0)),
            )
        }
    }

    @Test fun terminalAndIntermediateSymbolsFollowComposition() {
        val plan = derivePhaseIdentity(
            listOf(phase("left terminal", "a-terminal"), phase("middle", "intermediate"), phase("right terminal", "b-terminal")),
            listOf(facts("left terminal", 4.0, touchesA = true), facts("middle", 54.0), facts("right terminal", 94.0, touchesB = true)),
        )
        assertEquals(listOf("α", "γ", "β"), plan.phases.map { it.symbol })
    }

    @Test fun unanchoredCompleteRangePolymorphsAllowOneGlobalSwap() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("high", "complete-range", family = "p", temperature = "high-temperature"),
                phase("low", "complete-range", family = "p", temperature = "low-temperature"),
            ),
            listOf(
                facts("high", 50.0, touchesA = true, touchesB = true, temperature = "high-temperature"),
                facts("low", 50.0, touchesA = true, touchesB = true, temperature = "low-temperature"),
            ),
        )
        assertEquals(2, plan.answerAutomorphisms.size)
        assertEquals("β", plan.phases.single { it.sourceKey == "high" }.symbol)
        assertEquals("α", plan.phases.single { it.sourceKey == "low" }.symbol)
    }

    @Test fun visibleAnchorDisablesPolymorphSwap() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("low", "complete-range", family = "p", temperature = "low-temperature"),
                phase("high", "complete-range", family = "p", temperature = "high-temperature"),
            ),
            listOf(
                facts("low", 50.0, touchesA = true, touchesB = true, temperature = "low-temperature", anchored = true),
                facts("high", 50.0, touchesA = true, touchesB = true, temperature = "high-temperature"),
            ),
        )
        assertEquals(1, plan.answerAutomorphisms.size)
        assertTrue(plan.phases.all { it.labelEquivalenceGroup == null })
    }

    @Test fun orderedDerivativeSharesFamilyAndAddsPrime() {
        val plan = derivePhaseIdentity(
            listOf(
                phase("base", "complete-range", family = "ordered"),
                phase("ordered", "complete-range", family = "ordered", relationship = PhaseRelationship("ordered-derivative", "base")),
            ),
            listOf(
                facts("base", 50.0, touchesA = true, touchesB = true),
                facts("ordered", 50.0, touchesA = true, touchesB = true, derivativeOf = "base"),
            ),
        )
        val base = plan.phases.single { it.sourceKey == "base" }
        val ordered = plan.phases.single { it.sourceKey == "ordered" }
        assertEquals("α", base.symbol)
        assertEquals("α′", ordered.symbol)
        assertEquals(base.phaseFamilyId, ordered.phaseFamilyId)
    }

    @Test fun stableIdCollisionIsRejected() {
        assertThrows(PhaseIdentityError::class.java) {
            derivePhaseIdentity(
                listOf(phase("A phase", "a-terminal"), phase("a--phase", "b-terminal")),
                listOf(facts("A phase", 5.0, touchesA = true), facts("a--phase", 95.0, touchesB = true)),
            )
        }
    }
}

