package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TopologyParityTest {
    @Test fun assemblyIsDeterministic() {
        val contract = TopologyFeatureContract(listOf(WeightedInvariantTarget("peritectic", 1.0, 1, 1)))
        assertEquals(assemblePhaseTopology(contract, 42u), assemblePhaseTopology(contract, 42u))
    }

    @Test fun everyInvariantArchetypeCanBeSelectedAndValidated() {
        listOf("eutectic", "eutectoid", "peritectic", "peritectoid", "monotectic", "monotectoid", "syntectic", "metatectic").forEach { type ->
            val result = assemblePhaseTopology(TopologyFeatureContract(listOf(WeightedInvariantTarget(type, 1.0, 1, 1))), 7u)
            assertTrue("$type accepted: ${result.rejections}", result.accepted)
            assertEquals(listOf(type), result.selectedInvariantTypes)
            assertTrue(validatePhaseTopology(requireNotNull(result.graph)).valid)
        }
    }

    @Test fun incompatibleRequiredCombinationIsExplicitlyRejected() {
        val result = assemblePhaseTopology(
            TopologyFeatureContract(
                listOf(WeightedInvariantTarget("syntectic", 1.0, 1, 1), WeightedInvariantTarget("peritectoid", 1.0, 1, 1)),
                TopologyFeatureRequirements(InvariantCount(2, 2)),
            ),
            4u,
        )
        assertFalse(result.accepted)
        assertTrue(result.rejections.any { it.code == "combination-not-embeddable" })
    }

    @Test fun zeroWidthPhaseDomainIsRejected() {
        val accepted = assemblePhaseTopology(TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 1.0, 1, 1))), 3u)
        val graph = requireNotNull(accepted.graph)
        val invalid = graph.copy(phases = graph.phases.map { if (it.id == "alpha") it.copy(compositionInterval = CompositionInterval(10.0, 10.0)) else it })
        val result = validatePhaseTopology(invalid)
        assertFalse(result.valid)
        assertTrue(result.rejections.any { it.code == "invalid-composition-interval" })
    }

    @Test fun reversedLeverOrderIsRejected() {
        val accepted = assemblePhaseTopology(TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 1.0, 1, 1))), 3u)
        val graph = requireNotNull(accepted.graph)
        val original = graph.invariants.first()
        val invalid = graph.copy(invariants = listOf(original.copy(compositionByPhaseId = original.compositionByPhaseId + (original.compositionOrder[0] to 90.0))))
        assertTrue(validatePhaseTopology(invalid).rejections.any { it.code == "invalid-lever-order" })
    }

    @Test fun duplicateIdentityAndOrphanPhaseAreRejected() {
        val accepted = assemblePhaseTopology(TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 1.0, 1, 1))), 3u)
        val graph = requireNotNull(accepted.graph)
        val orphan = TopologyPhaseNode("orphan", graph.phases.first().identityKey, "solid", "intermediate", CompositionInterval(45.0, 55.0), reachesTop = false, reachesBottom = false)
        val result = validatePhaseTopology(graph.copy(phases = graph.phases + orphan))
        assertTrue(result.rejections.any { it.code == "invalid-phase-identity" })
        assertTrue(result.rejections.any { it.code == "orphan-phase" })
    }
}

