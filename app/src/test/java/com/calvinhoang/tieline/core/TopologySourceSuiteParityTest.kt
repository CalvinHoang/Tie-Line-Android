package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Translation of src/domain/topology-assembler.test.ts cases not already covered by TopologyParityTest.
class TopologySourceSuiteParityTest {
    private val types = listOf("eutectic", "eutectoid", "peritectic", "peritectoid", "monotectic", "monotectoid", "syntectic", "metatectic")

    private fun requireType(type: String) = TopologyFeatureContract(listOf(WeightedInvariantTarget(type, 1.0, 1, 1)))

    private fun acceptedGraph(contract: TopologyFeatureContract, seed: UInt = 1u): PhaseTopologyGraph {
        val result = assemblePhaseTopology(contract, seed)
        assertTrue(result.rejections.joinToString { it.message }, result.accepted)
        return requireNotNull(result.graph)
    }

    @Test fun assemblesAndValidatesEveryArchetypeAcrossFortySeeds() {
        for (type in types) {
            for (seed in 0u until 40u) {
                val result = assemblePhaseTopology(requireType(type), seed)
                assertTrue("$type seed $seed", result.accepted)
                assertEquals(listOf(type), result.selectedInvariantTypes)
                assertEquals(TopologyValidation(true, emptyList()), validatePhaseTopology(requireNotNull(result.graph)))
            }
        }
    }

    @Test fun isDeterministicForASeedAndContract() {
        val contract = TopologyFeatureContract(
            listOf(
                WeightedInvariantTarget("eutectic", 1.0),
                WeightedInvariantTarget("peritectic", 3.0),
                WeightedInvariantTarget("syntectic", 2.0),
            ),
        )
        assertEquals(assemblePhaseTopology(contract, 94721u), assemblePhaseTopology(contract, 94721u))
    }

    @Test fun usesRelativeWeightsOverManyDeterministicSeeds() {
        val contract = TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 1.0), WeightedInvariantTarget("peritectic", 4.0)))
        var eutectic = 0
        var peritectic = 0
        for (seed in 0u until 2000u) {
            val result = assemblePhaseTopology(contract, seed)
            if (result.accepted) when (result.selectedInvariantTypes[0]) {
                "eutectic" -> eutectic += 1
                "peritectic" -> peritectic += 1
            }
        }
        val ratio = peritectic.toDouble() / eutectic
        assertTrue("ratio $ratio", ratio > 3.2)
        assertTrue("ratio $ratio", ratio < 4.8)
    }

    @Test fun filtersMotifsThroughPhysicalFeatureRequirements() {
        val result = assemblePhaseTopology(
            TopologyFeatureContract(types.map { WeightedInvariantTarget(it, 1.0) }, TopologyFeatureRequirements(liquidImmiscibility = true)),
            12u,
        )
        assertTrue(result.accepted)
        assertTrue(result.selectedInvariantTypes[0] in listOf("monotectic", "syntectic"))
    }

    @Test fun filtersByPhaseBudgetBeforeWeightedSelection() {
        for (seed in 0u until 50u) {
            val result = assemblePhaseTopology(
                TopologyFeatureContract(
                    listOf(WeightedInvariantTarget("monotectic", 1.0), WeightedInvariantTarget("syntectic", 100.0)),
                    TopologyFeatureRequirements(liquidImmiscibility = true, maxPhaseCount = 5),
                ),
                seed,
            )
            assertTrue("seed $seed", result.accepted)
            assertEquals("seed $seed", listOf("monotectic"), result.selectedInvariantTypes)
        }
    }

    @Test fun assemblesEveryCompatibleInvariantPairChain() {
        for ((first, second) in EMBEDDABLE_INVARIANT_PAIRS) {
            for (seed in 0u until 40u) {
                val result = assemblePhaseTopology(
                    TopologyFeatureContract(listOf(WeightedInvariantTarget(first, 1.0, 1), WeightedInvariantTarget(second, 1.0, 1))),
                    seed,
                )
                assertTrue("$first+$second seed $seed", result.accepted)
                assertEquals(setOf(first, second), result.selectedInvariantTypes.toSet())
                val graph = requireNotNull(result.graph)
                assertTrue(graph.invariants[0].temperatureRank > graph.invariants[1].temperatureRank)
                assertEquals(TopologyValidation(true, emptyList()), validatePhaseTopology(graph))
            }
        }
    }

    @Test fun connectsTheSyntecticLiquidsToOneTopLAndCarriesL2IntoTheLowerEutectic() {
        val graph = acceptedGraph(
            TopologyFeatureContract(listOf(WeightedInvariantTarget("syntectic", 1.0, 1), WeightedInvariantTarget("eutectic", 1.0, 1))),
            8842u,
        )
        val syntectic = graph.invariants.first { it.reactionType == "syntectic" }
        val eutectic = graph.invariants.first { it.reactionType == "eutectic" }
        assertEquals(listOf("L1", "L2"), syntectic.reactantPhaseIds)
        assertEquals(listOf("gamma"), syntectic.productPhaseIds)
        assertEquals(listOf("L2"), eutectic.reactantPhaseIds)
        assertEquals(listOf("gamma", "beta"), eutectic.productPhaseIds)
        assertTrue(syntectic.temperatureRank > eutectic.temperatureRank)
        assertEquals(listOf("L"), graph.phases.filter { it.state == "liquid" && it.reachesTop }.map { it.id })
        assertEquals(listOf("L1", "L2"), graph.adjacency.filter { it.kind == "miscibility-branch" }.map { it.phaseBId }.sorted())
    }

    @Test fun rejectsWrongReactionOwnership() {
        val graph = acceptedGraph(requireType("peritectic"))
        val invalid = graph.copy(invariants = graph.invariants.mapIndexed { index, invariant ->
            if (index == 0) invariant.copy(reactantPhaseIds = listOf("gamma"), productPhaseIds = listOf("alpha", "L")) else invariant
        })
        assertTrue(validatePhaseTopology(invalid).rejections.map { it.code }.contains("invalid-reaction-ownership"))
    }

    @Test fun rejectsUnorderedOrCoincidentInvariantTemperatures() {
        val graph = acceptedGraph(
            TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 1.0, 1), WeightedInvariantTarget("peritectoid", 1.0, 1))),
        )
        val invalid = graph.copy(invariants = graph.invariants.mapIndexed { index, invariant ->
            if (index == 1) invariant.copy(temperatureRank = graph.invariants[0].temperatureRank) else invariant
        })
        assertTrue(validatePhaseTopology(invalid).rejections.map { it.code }.contains("invalid-temperature-order"))
    }

    @Test fun rejectsOrphanPhasesSplitLiquidTopsAndIncompleteSolidBottoms() {
        val graph = acceptedGraph(requireType("syntectic"))
        val orphan = TopologyPhaseNode("orphan", "orphan", "solid", "intermediate", CompositionInterval(45.0, 55.0), reachesTop = false, reachesBottom = false)
        val invalid = graph.copy(phases = graph.phases.map {
            when (it.id) {
                "L1" -> it.copy(reachesTop = true)
                "alpha" -> it.copy(reachesBottom = false)
                else -> it
            }
        } + orphan)
        val codes = validatePhaseTopology(invalid).rejections.map { it.code }
        assertTrue(codes.contains("orphan-phase"))
        assertTrue(codes.contains("liquid-top-component"))
        assertTrue(codes.contains("solid-bottom-coverage"))
    }

    @Test fun rejectsDuplicateSemanticIdentitiesAndUndefinedAdjacencyEndpoints() {
        val graph = acceptedGraph(requireType("eutectoid"))
        val invalid = graph.copy(
            phases = graph.phases.map { if (it.id == "gamma") it.copy(identityKey = "alpha") else it },
            adjacency = graph.adjacency.mapIndexed { index, edge -> if (index == 0) edge.copy(phaseAId = "missing") else edge },
        )
        val codes = validatePhaseTopology(invalid).rejections.map { it.code }
        assertTrue(codes.contains("invalid-phase-identity"))
        assertTrue(codes.contains("invalid-adjacency"))
    }

    @Test fun rejectsAMonotectoidThatLosesItsParentSolutionFamily() {
        val graph = acceptedGraph(requireType("monotectoid"))
        val invalid = graph.copy(phases = graph.phases.map { if (it.id == "alpha") it.copy(phaseFamilyId = "unrelated") else it })
        assertTrue(validatePhaseTopology(invalid).rejections.map { it.code }.contains("invalid-phase-identity"))
    }

    @Test fun rejectsImpossibleOrMalformedFeatureContracts() {
        val impossible = assemblePhaseTopology(TopologyFeatureContract(required = TopologyFeatureRequirements(InvariantCount(2, 1))), 1u)
        assertFalse(impossible.accepted)
        assertEquals(listOf("invalid-contract"), impossible.rejections.map { it.code })
        val weightless = assemblePhaseTopology(TopologyFeatureContract(listOf(WeightedInvariantTarget("eutectic", 0.0))), 1u)
        assertFalse(weightless.accepted)
        assertEquals(listOf("no-eligible-motif"), weightless.rejections.map { it.code })
    }
}
