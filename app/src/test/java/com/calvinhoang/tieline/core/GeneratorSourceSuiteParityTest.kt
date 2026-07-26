package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Translation of src/domain/generator.test.ts from the pinned web source.
class GeneratorSourceSuiteParityTest {
    private fun solvedCopy(state: ConstructionState, solution: HiddenSolution): ConstructionState = state.copy(
        cells = state.cells.map { cell ->
            val field = solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
            cell.copy(phaseOrder = field?.let(::expectedLabels) ?: emptyList())
        },
    )

    @Test fun isDeterministicForASeedAndVariesBetweenSeeds() {
        assertEquals(generateEutecticRound(12345u), generateEutecticRound(12345u))
        assertNotEquals(generateEutecticRound(12345u).solution.points, generateEutecticRound(12346u).solution.points)
        assertEquals(generateRound(42u, "hard"), generateRound(42u, "hard"))
        assertNotEquals(generateRound(42u, "hard").solution.points, generateRound(43u, "hard").solution.points)
    }

    @Test fun selectsIntermediateThermalModesWithIndependentPartialSolubilityRoll() {
        val counts = mutableMapOf<String, Int>()
        for (seed in 0u until 400u) {
            val scenario = intermediateScenario(seed, 0)
            val key = "${scenario.thermalMode}:${if (scenario.partialSolubility) "partial" else "fixed"}"
            counts[key] = (counts[key] ?: 0) + 1
        }
        assertEquals(
            mapOf(
                "congruent:partial" to 60, "congruent:fixed" to 140,
                "incongruent:partial" to 30, "incongruent:fixed" to 70,
                "eutectoid:partial" to 15, "eutectoid:fixed" to 35,
                "peritectoid:partial" to 15, "peritectoid:fixed" to 35,
            ),
            counts,
        )
    }

    @Test fun realizesSelectedFillerModesAsValidatedTopologyWithTerminalNotes() {
        val observedModes = mutableSetOf<String>()
        val modeCounts = mutableMapOf<String, Int>()
        var partial = 0
        var total = 0
        for (seed in 0u until 64u) {
            val round = generateRound(seed, "hard")
            round.puzzle.phases.filter { it.intermediateThermalMode != null }.forEach { phase ->
                val mode = phase.intermediateThermalMode!!
                observedModes += mode
                modeCounts[mode] = (modeCounts[mode] ?: 0) + 1
                total += 1
                if (phase.partialSolubility == true) {
                    partial += 1
                    assertTrue("$seed ${phase.id}", round.solution.expectedFields.any {
                        it.texture == "partial-solubility" && it.expectedAssemblage == listOf(phase.id)
                    })
                }
            }
            assertTrue("seed $seed", round.puzzle.phases.any { it.name == "A-rich" })
            assertTrue("seed $seed", round.puzzle.phases.any { it.name == "B-rich" })
            assertTrue("seed $seed", auditPhaseEquilibria(round.puzzle, round.solution).valid)
        }
        assertEquals(setOf("congruent", "incongruent", "eutectoid", "peritectoid"), observedModes)
        val share = { mode: String -> (modeCounts[mode] ?: 0).toDouble() / total }
        assertTrue(share("congruent") > .4); assertTrue(share("congruent") < .6)
        assertTrue(share("incongruent") > .15); assertTrue(share("incongruent") < .35)
        assertTrue(share("eutectoid") > .075); assertTrue(share("eutectoid") < .175)
        assertTrue(share("peritectoid") > .075); assertTrue(share("peritectoid") < .175)
        assertTrue(partial.toDouble() / total > .2)
        assertTrue(partial.toDouble() / total < .4)
    }

    @Test fun producesAValidSixFieldLabelPuzzleAcrossManySeeds() {
        for (seed in 0u until 500u) {
            val (_, _, _, puzzle, solution) = generateEutecticRound(seed)
            val state = createLabelingState(puzzle, solution)
            assertEquals("seed $seed", 7, state.points.size)
            assertEquals("seed $seed", 7, state.geometry.size)
            assertEquals("seed $seed", 6, state.cells.size)
            assertEquals("label", state.activeTool)
            assertTrue(state.cells.all { it.phaseOrder.isEmpty() })
            assertEquals("incomplete", validateSubmit(state, puzzle, solution).status)

            val solved = state.copy(cells = state.cells.map { cell ->
                val field = solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
                cell.copy(phaseOrder = field?.let(::expectedLabels) ?: emptyList())
            })
            assertTrue(solved.geometry.filterIsInstance<InvariantHorizontalGeometry>().all { it.phaseOrder.isEmpty() })
            assertEquals("seed $seed", ValidationResult("solved", emptyList()), validateSubmit(solved, puzzle, solution))
        }
    }

    @Test fun producesSolvableLabelFirstPuzzlesForEveryDifficulty() {
        for (difficulty in listOf("easy", "normal", "hard")) {
            for (seed in 0u until 150u) {
                val round = generateRound(seed, difficulty)
                val puzzle = round.puzzle; val solution = round.solution
                val state = createLabelingState(puzzle, solution)
                assertEquals("$difficulty seed $seed", puzzle.expectedFieldCount, state.cells.size)
                assertEquals(solution.invariants.size, state.geometry.filterIsInstance<InvariantHorizontalGeometry>().size)
                val solved = solvedCopy(state, solution)
                assertFalse("$difficulty seed $seed", puzzle.instructions.any { Regex("invariant line", RegexOption.IGNORE_CASE).containsMatchIn(it.compactText) })
                assertEquals("$difficulty seed $seed", ValidationResult("solved", emptyList()), validateSubmit(solved, puzzle, solution))
            }
        }
    }

    @Test fun usesOneSharedReactionGrammarWithDifficultySizedComplexityBudgets() {
        val easy = (0u until 7u).map { generateRound(it, "easy") }
        val normal = (0u until 16u).map { generateRound(it, "normal") }
        val hard = (0u until 16u).map { generateRound(it, "hard") }
        assertEquals(
            setOf("compound-double-eutectic", "peritectic", "limited-eutectic", "simple-eutectic", "peritectoid", "subsolidus-polymorph", "eutectoid"),
            easy.map { it.family }.toSet(),
        )
        assertEquals(setOf("rule-composed"), normal.map { it.family }.toSet())
        assertEquals(setOf("rule-composed"), hard.map { it.family }.toSet())
        assertTrue(easy.all { (it.intermediatePhaseCount ?: 0) <= 1 && (it.reactionTypes?.size ?: 0) >= 1 })
        assertEquals(emptyList<UInt>(), normal.filterNot {
            (it.intermediatePhaseCount ?: 0) in 1..3 && it.solution.invariants.size in 2..5
        }.map { it.seed })
        assertEquals(emptyList<UInt>(), hard.filterNot {
            (it.intermediatePhaseCount ?: 0) in 3..7 && it.solution.invariants.size in 3..10 && it.puzzle.expectedFieldCount >= 12
        }.map { it.seed })
        assertTrue(COMPOSABLE_INVARIANT_TYPES.all { type -> hard.any { it.reactionTypes?.contains(type) == true } })
        assertTrue(COMPOSABLE_INVARIANT_TYPES.all { type -> normal.any { it.reactionTypes?.contains(type) == true } })
        assertTrue(hard.any { round -> (round.reactionTypes ?: emptyList()).count { it != "eutectic" } >= 2 })
        assertTrue(hard.map { round -> round.solution.invariants.joinToString("|") { it.reactionType } }.toSet().size > 8)
        assertTrue(hard.take(normal.size).withIndex().all { (index, round) -> round.puzzle.expectedFieldCount > normal[index].puzzle.expectedFieldCount })
        assertTrue((easy + normal + hard).all { (it.layoutQualityScore ?: 0.0) > 0 })
    }

    @Test fun canFeatureEveryCondensedPhaseConceptWithExplicitZeroCounts() {
        assertEquals(BINARY_PUZZLE_FEATURES.size, COMPOSABLE_BINARY_FEATURES.size)
        for (difficulty in listOf("normal", "hard")) {
            COMPOSABLE_BINARY_FEATURES.forEachIndexed { seed, featuredFeature ->
                val round = generateRound(seed.toUInt(), difficulty)
                assertEquals("$difficulty seed $seed", featuredFeature, round.featuredFeature)
                assertEquals(round.featureCounts, detectBinaryFeatures(round.puzzle, round.solution))
                assertEquals("$difficulty $featuredFeature", BINARY_PUZZLE_FEATURES, round.featureCounts!!.keys.toList())
                val featureCountKey = if (featuredFeature in round.featureCounts!!) featuredFeature else "$featuredFeature-point"
                assertTrue("$difficulty $featuredFeature", (round.featureCounts!![featureCountKey] ?: 0) > 0)
                assertTrue(round.featureCounts!!.values.all { it >= 0 })
                assertTrue(round.featureCounts!!.values.any { it == 0 })
                assertFalse(round.puzzle.phases.any { Regex("\\bgas\\b", RegexOption.IGNORE_CASE).containsMatchIn("${it.id} ${it.name} ${it.symbol}") })
                if (difficulty == "hard") {
                    val minimumIntermediateCount = if (
                        featuredFeature in setOf("complete-solid-solution", "maximum-melting", "minimum-melting")
                    ) 2 else 3
                    assertTrue(round.intermediatePhaseCount!! >= minimumIntermediateCount)
                    assertTrue(round.intermediatePhaseCount!! <= 7)
                    assertTrue(round.puzzle.expectedFieldCount >= 12)
                }
            }
        }
    }

    @Test fun keepsPrimarySelectionBalancedAndObservesEveryFeatureAcrossTenCycles() {
        for (difficulty in listOf("normal", "hard")) {
            val primaryCounts = COMPOSABLE_BINARY_FEATURES.associateWith { 0 }.toMutableMap()
            val appearanceCounts = BINARY_PUZZLE_FEATURES.associateWith { 0 }.toMutableMap()
            for (seed in 0u until (COMPOSABLE_BINARY_FEATURES.size * 10).toUInt()) {
                val round = generateRound(seed, difficulty)
                primaryCounts[round.featuredFeature!!] = primaryCounts.getValue(round.featuredFeature!!) + 1
                val detected = detectBinaryFeatures(round.puzzle, round.solution)
                for (feature in BINARY_PUZZLE_FEATURES) if ((detected[feature] ?: 0) > 0) appearanceCounts[feature] = appearanceCounts.getValue(feature) + 1
            }
            assertEquals("$difficulty primary selection", COMPOSABLE_BINARY_FEATURES.map { 10 }, primaryCounts.values.toList())
            assertEquals("$difficulty missing appearances", emptyList<String>(), appearanceCounts.filterValues { it == 0 }.keys.toList())
        }
    }

    @Test fun keepsBothTerminalSolutionsVisiblyWideWhenHardFeaturesPartialMiscibility() {
        val partialFeatureSeed = COMPOSABLE_BINARY_FEATURES.indexOf("partial-miscibility")
        val round = generateRound(partialFeatureSeed.toUInt(), "hard")
        val pointByRole = round.solution.points.associate { it.roleId to it.point }
        val solvusSpans = round.solution.curves
            .filter { it.semanticRole == "solvus-left" || it.semanticRole == "solvus-right" }
            .map { kotlin.math.abs(pointByRole.getValue(it.endRoleId).compositionBPercent - pointByRole.getValue(it.startRoleId).compositionBPercent) }
        assertEquals("partial-miscibility", round.featuredFeature)
        assertTrue(round.intermediatePhaseCount!! >= 3)
        assertEquals(2, solvusSpans.size)
        assertTrue(solvusSpans.min() >= 6)
        assertEquals(2, round.solution.expectedFields.count { field ->
            field.texture == "partial-solubility" && field.expectedAssemblage.size == 1
                && round.puzzle.phases.find { it.id == field.expectedAssemblage[0] }?.intermediateThermalMode == null
        })
        assertTrue(round.puzzle.expectedFieldCount >= 16)
    }

    @Test fun generatesLargeAbstractHardSystemsFeaturingAdvancedInvariants() {
        val catatectic = generateRound(4u, "hard")
        assertEquals("rule-composed", catatectic.family)
        assertTrue(catatectic.intermediatePhaseCount!! >= 4)
        assertTrue(catatectic.solution.invariants.size >= 5)
        assertTrue(catatectic.solution.invariants.map { it.reactionType }.contains("catatectic"))
        assertTrue(catatectic.reactionTypes!!.contains("catatectic"))
        assertTrue(catatectic.puzzle.expectedFieldCount >= 16)
        assertEquals(EndMemberLabels("A", "B"), catatectic.puzzle.endMemberLabels)

        val syntectic = generateRound(7u, "hard")
        assertTrue(syntectic.reactionTypes!!.containsAll(listOf("eutectic", "syntectic")))
        assertEquals(3, syntectic.puzzle.phases.count { it.kind == "liquid" })
    }

    @Test fun selectsWeightedFeatureContractsBeforeAcceptingEachGeneratedRound() {
        val easyRuleWeights = mapOf(
            "compound-double-eutectic" to 1, "peritectic" to 1, "limited-eutectic" to 1, "simple-eutectic" to 1,
            "peritectoid" to 1, "subsolidus-polymorph" to 1, "eutectoid" to 1,
        )
        val ruleWeights = mapOf(
            "easy" to easyRuleWeights,
            "normal" to mapOf("rule-composed-normal" to 1),
            "hard" to mapOf("large-binary-hard" to 1),
        )
        for (difficulty in listOf("easy", "normal", "hard")) {
            val rules = ruleWeights.getValue(difficulty)
            val totalWeight = rules.values.sum()
            val observed = mutableMapOf<String, Int>()
            for (seed in 0u until totalWeight.toUInt()) {
                val round = generateRound(seed, difficulty)
                val contract = round.generationContract!!
                observed[contract.ruleId] = (observed[contract.ruleId] ?: 0) + 1
                assertEquals(contract.weight / totalWeight * 100, contract.targetPercent, 1e-9)
                assertEquals(contract.requiredInvariantTypes.toSet(), round.solution.invariants.map { it.reactionType }.toSet())
                for (type in contract.requiredInvariantTypes) {
                    assertEquals(contract.requiredInvariantCounts[type] ?: 0, round.solution.invariants.count { it.reactionType == type })
                }
                assertEquals(round.solution.invariants.size, round.thermodynamicCertificate?.certifiedInvariantCount)
                if (round.solution.invariants.isNotEmpty()) {
                    assertEquals(round.solution.invariants.size, round.topologyCertificate?.certifiedInvariantCount)
                    assertEquals("generated-diagram", round.topologyCertificate?.scope)
                } else {
                    assertNull(round.topologyCertificate)
                }
                assertTrue((round.topologyCertificate?.certifiedInvariantTypes ?: emptyList()).containsAll(contract.requiredInvariantTypes))
            }
            for ((ruleId, weight) in rules) assertEquals("$difficulty $ruleId", weight, observed[ruleId])
        }
    }

    @Test fun keepsBothCompoundEutecticsTiedToInvariantHorizontals() {
        val round = generateRound(0u, "easy")
        val eutectics = round.solution.invariants.filter { it.reactionType == "eutectic" }
        assertEquals(round.family, 2, eutectics.size)
        assertTrue(eutectics.flatMap { it.interiorRoleIds }.containsAll(listOf("e1", "e2")))
    }

    @Test fun ordersInvariantCompositionsLeftInteriorRightForANonzeroLeverRule() {
        val cases = listOf(
            generateRound(1u, "normal") to "peritectic",
            generateRound(5u, "hard") to "monotectic",
            generateRound(3u, "normal") to "peritectoid",
        )
        for ((round, reactionType) in cases) {
            val invariant = round.solution.invariants.first { it.reactionType == reactionType }
            val byRole = { roleId: String -> round.solution.points.first { it.roleId == roleId }.point.compositionBPercent }
            val left = byRole(invariant.startRoleId)
            val parent = byRole(invariant.interiorRoleIds[0])
            val right = byRole(invariant.endRoleId)
            assertTrue(round.family, left < parent)
            assertTrue(round.family, parent < right)
        }
        val monotectic = cases.first { it.second == "monotectic" }.first
        assertTrue(monotectic.reactionTypes!!.contains("monotectic"))
    }

    @Test fun embedsThePeritectoidInACompleteMeltingSystem() {
        val peritectoid = generateRound(3u, "normal")
        assertEquals("rule-composed", peritectoid.family)
        assertTrue(peritectoid.reactionTypes!!.containsAll(listOf("eutectic", "peritectoid")))
        val reaction = peritectoid.solution.invariants.first { it.reactionType == "peritectoid" }
        assertTrue(reaction.expectedAssemblage.all { phaseId -> peritectoid.puzzle.phases.any { it.id == phaseId } })
        assertTrue(peritectoid.puzzle.expectedFieldCount >= 6)
    }

    @Test fun modelsLiquidImmiscibilityWithARealSyntecticInvariant() {
        val immiscible = generateRound(7u, "hard")
        assertFalse(immiscible.solution.invariants.any { it.reactionType == "spinodal-decomposition" })
        assertTrue(immiscible.solution.invariants.any { it.reactionType == "syntectic" })
        assertTrue(immiscible.solution.expectedFields.any { it.expectedAssemblage.joinToString("+") == "L1+L2" })
    }

    @Test fun usesHomogeneousLAcrossTheCompleteTopOfMonotecticSystems() {
        for (difficulty in listOf("normal", "hard")) {
            val monotectic = generateRound(COMPOSABLE_INVARIANT_TYPES.indexOf("monotectic").toUInt(), difficulty)
            val state = createLabelingState(monotectic.puzzle, monotectic.solution)
            val topCell = state.cells.first { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
            val topField = monotectic.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, topCell.labelPoint) }
            assertEquals("monotectic", monotectic.featuredFeature)
            assertEquals(listOf("L"), topField?.expectedAssemblage)
            val liquid = monotectic.puzzle.phases.first { it.id == "L" }
            assertEquals("L", liquid.symbol)
            assertEquals("liquid", liquid.kind)
            assertTrue(monotectic.solution.expectedFields.any { it.expectedAssemblage.joinToString("+") == "L1+L2" })
            val reaction = monotectic.solution.invariants.first { it.reactionType == "monotectic" }
            assertEquals(listOf("L2", "L1"), reaction.expectedAssemblage.take(2))
            assertNotEquals("liquid", monotectic.puzzle.phases.find { it.id == reaction.expectedAssemblage[2] }?.kind)
        }
    }

    @Test fun generatesFiniteTerminalSolidSolutionFieldsForPartialSolubility() {
        val limited = generateRound(2u, "easy")
        assertEquals("limited-eutectic", limited.family)
        val partialFields = limited.solution.expectedFields.filter { it.texture == "partial-solubility" }
        assertTrue(partialFields.any { it.expectedAssemblage == listOf("alpha") })
        assertTrue(partialFields.any { it.expectedAssemblage == listOf("beta") })
        assertEquals(6, limited.puzzle.expectedFieldCount)
    }

    @Test fun canFeatureEverySupportedInvariantArchetype() {
        for (difficulty in listOf("normal", "hard")) {
            COMPOSABLE_INVARIANT_TYPES.forEachIndexed { seed, reactionType ->
                val round = generateRound(seed.toUInt(), difficulty)
                assertTrue("$difficulty seed $seed", round.reactionTypes!!.contains(reactionType))
                assertNotNull("$difficulty $reactionType", round.solution.invariants.find { it.reactionType == reactionType })
            }
        }
    }

    @Test fun keepsEveryGeneratedDomeTangentHorizontalAtItsApex() {
        val domes = listOf(generateRound(5u, "hard"), generateRound(7u, "hard"))
        for (round in domes) {
            val peak = round.solution.points.first { it.roleId == "dome-peak" }.point
            val joined = round.solution.curves.filter { it.startRoleId == "dome-peak" || it.endRoleId == "dome-peak" }
            assertTrue("${round.family} joined curves", joined.size >= 2)
            for (curve in joined) {
                assertEquals("${round.family} ${curve.semanticRole}", peak.temperatureCelsius, curve.recommendedControl.temperatureCelsius, 0.0)
            }
        }
    }

    @Test fun passesEveryGeneratedRoundThroughTheIndependentEquilibriumAudit() {
        for (difficulty in listOf("easy", "normal", "hard")) {
            for (seed in 0u until 250u) {
                val round = generateRound(seed, difficulty)
                val audit = auditPhaseEquilibria(round.puzzle, round.solution)
                assertTrue("$difficulty seed $seed ${round.family}: ${audit.violations.joinToString { it.ruleId }}", audit.valid && audit.violations.isEmpty())
            }
        }
    }

    @Test fun rejectsDegenerateInvariantCompositionsAndAllPhasesAtOnceBoundaries() {
        val round = generateRound(4u, "easy")
        val productRole = round.solution.invariants.first { it.reactionType == "peritectoid" }.interiorRoleIds[0]
        val degenerate = round.solution.copy(points = round.solution.points.map {
            if (it.roleId == productRole) it.copy(point = it.point.copy(compositionBPercent = 100.0)) else it
        })
        val audit = auditPhaseEquilibria(round.puzzle, degenerate)
        assertFalse(audit.valid)
        assertTrue(audit.violations.map { it.ruleId }.contains("invariant-composition-order"))

        val adjacency = generateRound(2u, "easy")
        val adjacencySolution = adjacency.solution.copy(expectedFields = adjacency.solution.expectedFields.map {
            if (it.role == "alpha") it.copy(expectedAssemblage = listOf("beta")) else it
        })
        val adjacencyAudit = auditPhaseEquilibria(adjacency.puzzle, adjacencySolution)
        assertFalse(adjacencyAudit.valid)
        assertTrue(adjacencyAudit.violations.map { it.ruleId }.contains("curve-field-adjacency"))

        val orderingFamily = generateSuperlatticeSolution(6u, "normal")
        val orderingIdentity = adaptPhaseIdentities(orderingFamily.puzzle, orderingFamily.solution)
        val collapsedSolution = orderingIdentity.solution.copy(expectedFields = orderingIdentity.solution.expectedFields.map {
            if (it.expectedAssemblage.firstOrNull() == "delta") it.copy(expectedAssemblage = listOf("gamma")) else it
        })
        val orderingAudit = auditPhaseEquilibria(orderingIdentity.puzzle, collapsedSolution)
        assertFalse(orderingAudit.valid)
        assertTrue(orderingAudit.violations.map { it.ruleId }.contains("phase-variant-finite-domain"))

        val wrongReaction = generateRound(12u, "hard")
        val wrongSolution = wrongReaction.solution.copy(invariants = wrongReaction.solution.invariants.mapIndexed { index, invariant ->
            if (index == 0) invariant.copy(reactantPhaseIds = listOf("alpha"), productPhaseIds = listOf("gamma", "beta")) else invariant
        })
        val reactionAudit = auditPhaseEquilibria(wrongReaction.puzzle, wrongSolution)
        assertFalse(reactionAudit.valid)
        assertTrue(reactionAudit.violations.map { it.ruleId }.containsAll(listOf("reaction-participants-explicit", "invariant-contract-meaning")))

        val unownedCompound = generateRound(0u, "hard")
        val compoundIndex = unownedCompound.solution.curves.indexOfFirst { it.boundaryKind == "line-compound" }
        assertTrue(compoundIndex >= 0)
        val unownedSolution = unownedCompound.solution.copy(curves = unownedCompound.solution.curves.mapIndexed { index, curve ->
            if (index == compoundIndex) curve.copy(compositionSiteId = null) else curve
        })
        val ownershipAudit = auditPhaseEquilibria(unownedCompound.puzzle, unownedSolution)
        assertFalse(ownershipAudit.valid)
        assertTrue(ownershipAudit.violations.map { it.ruleId }.contains("line-boundary-composition-ownership"))
    }

    @Test fun rejectsALiquidCompositionSubscriptOnTheCompleteTopField() {
        val malformed = generateRound(COMPOSABLE_INVARIANT_TYPES.indexOf("monotectic").toUInt(), "hard")
        val state = createLabelingState(malformed.puzzle, malformed.solution)
        val topCell = state.cells.first { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
        val solution = malformed.solution.copy(expectedFields = malformed.solution.expectedFields.map {
            if (sameLogicalPoint(it.witnessPoint, topCell.labelPoint)) it.copy(expectedAssemblage = listOf("L1")) else it
        })
        val audit = auditPhaseEquilibria(malformed.puzzle, solution)
        assertFalse(audit.valid)
        assertTrue(audit.violations.map { it.ruleId }.contains("homogeneous-liquid-notation"))
    }

    @Test fun rejectsACatatecticWhoseProductFieldDoesNotSpanTheInvariant() {
        val malformed = generateRound(4u, "hard")
        val catatectic = malformed.solution.invariants.first { it.reactionType == "catatectic" }
        val productKey = catatectic.incidence!!.below[0].sorted().joinToString("+")
        val solution = malformed.solution.copy(expectedFields = malformed.solution.expectedFields.map {
            if (it.expectedAssemblage.sorted().joinToString("+") == productKey) it.copy(expectedAssemblage = catatectic.incidence!!.above[0]) else it
        })
        val audit = auditPhaseEquilibria(malformed.puzzle, solution)
        assertFalse(audit.valid)
        assertTrue(audit.violations.map { it.ruleId }.contains("catatectic-decomposition-incidence"))
    }

    @Test fun acceptsOnlyGloballyConsistentRelabelingsOfUnanchoredCompleteRangePolymorphs() {
        val polymorphFamily = generateSubsolidusPolymorph(4u, "normal")
        val adapted = adaptPhaseIdentities(polymorphFamily.puzzle, polymorphFamily.solution)
        val puzzle = adapted.puzzle; val solution = adapted.solution
        assertEquals("Subsolidus polymorphism in a complete solid solution", puzzle.title)
        val state = createLabelingState(puzzle, solution)
        val expectedForCell = { cell: ExtractedCell ->
            (solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                ?: solution.expectedFields.first { pointInPolygon(it.witnessPoint, cell.polygon) }).expectedAssemblage
        }
        val swap = { phaseId: String -> when (phaseId) { "gamma" -> "delta"; "delta" -> "gamma"; else -> phaseId } }
        val globallySwapped = state.copy(cells = state.cells.map { it.copy(phaseOrder = expectedForCell(it).map(swap)) })
        assertEquals(ValidationResult("solved", emptyList()), validateSubmit(globallySwapped, puzzle, solution))

        var changedOneSinglePhaseField = false
        val inconsistentlySwapped = state.copy(cells = state.cells.map { cell ->
            val expected = expectedForCell(cell)
            if (!changedOneSinglePhaseField && expected.size == 1 && expected[0] in listOf("gamma", "delta")) {
                changedOneSinglePhaseField = true
                cell.copy(phaseOrder = expected.map(swap))
            } else cell.copy(phaseOrder = expected)
        })
        assertEquals("incorrect", validateSubmit(inconsistentlySwapped, puzzle, solution).status)
    }

    @Test fun definesEveryPhaseReferencedByGeneratedFieldsAndInvariants() {
        for (difficulty in listOf("easy", "normal", "hard")) {
            for (seed in 0u until 50u) {
                val round = generateRound(seed, difficulty)
                val defined = round.puzzle.phases.map { it.id }.toSet()
                assertEquals("$difficulty seed $seed ${round.family} duplicate phase ids", round.puzzle.phases.size, defined.size)
                val intermediateSymbols = round.puzzle.phases
                    .filter { it.kind == "line-compound" || it.kind == "intermediate-solid-solution" }
                    .map { it.symbol }
                assertEquals("$difficulty seed $seed ${round.family} duplicate intermediate symbols", intermediateSymbols.size, intermediateSymbols.toSet().size)
                val referenced = round.solution.expectedFields.flatMap { it.expectedAssemblage } + round.solution.invariants.flatMap { it.expectedAssemblage }
                assertTrue("$difficulty seed $seed ${round.family}", referenced.all { it in defined })
            }
        }

        val peritectic = generateRound(1u, "easy")
        assertEquals("peritectic", peritectic.family)
        val gamma = peritectic.puzzle.phases.first { it.id == "gamma" }
        assertEquals("AB compound", gamma.name)
        assertEquals("line-compound", gamma.kind)
        assertEquals("gamma", gamma.compositionSiteId)

        val eutectoid = generateRound(6u, "easy")
        assertEquals("γ", eutectoid.puzzle.phases.find { it.id == "gamma" }?.symbol)
        assertEquals(listOf("L", "α", "γ", "β"), eutectoid.puzzle.phases.map { it.symbol })
    }

    @Test fun derivesIntermediateFormulasAndKeepsEveryVariantAlignedToItsCompositionRule() {
        assertEquals("AB", intermediateFormula("A", "B", 0, 1))
        assertEquals("ABC", intermediateFormula("AB", "C", 0, 1))
        assertEquals("A₂B", intermediateFormula("A", "B", 0, 2))
        assertEquals("AB₂", intermediateFormula("A", "B", 1, 2))

        val rounds = listOf(generateRound(0u, "hard"), generateRound(2u, "normal"), generateRound(5u, "normal"))
        for (round in rounds) {
            val baseSymbols = mutableSetOf<String>()
            for (composition in round.puzzle.intermediateCompositions) {
                val groupPhases = composition.phaseIds.map { phaseId -> round.puzzle.phases.first { it.id == phaseId } }
                assertTrue(round.family, groupPhases.all {
                    it.kind in listOf("line-compound", "intermediate-solid-solution") && it.compositionSiteId == composition.id
                })
                val unprimedSymbols = groupPhases.map { it.symbol.replace("′", "") }.toSet()
                assertEquals("${round.family} ${composition.label}", 1, unprimedSymbols.size)
                val baseSymbol = unprimedSymbols.first()
                assertFalse("${round.family} duplicate Greek assignment", baseSymbol in baseSymbols)
                baseSymbols += baseSymbol
                val alignedPoints = round.solution.points.filter { it.roleId == composition.id || it.roleId.startsWith("${composition.id}-") }
                assertTrue("${round.family} ${composition.label}", alignedPoints.any { it.point.compositionBPercent == composition.compositionBPercent })
            }
        }
    }

    @Test fun generatesAllEightBinaryInvariantArchetypesWithExplicitReactionOwnership() {
        val rounds = (0u until 15u).map { generateRound(it, "hard") }
        val reactions = rounds.flatMap { round -> round.solution.invariants.map { it.reactionType } }.toSet()
        assertEquals(setOf("eutectic", "peritectic", "peritectoid", "monotectic", "syntectic", "eutectoid", "monotectoid", "catatectic"), reactions)
        for (round in rounds) {
            for (invariant in round.solution.invariants) {
                assertTrue(invariant.reactantPhaseIds!!.isNotEmpty())
                assertTrue(invariant.productPhaseIds!!.isNotEmpty())
                assertEquals(3, invariant.phaseCompositionRoleIds!!.size)
            }
        }
        assertNotNull(rounds.find { round -> round.solution.invariants.any { it.reactionType == "catatectic" } })
    }

    @Test fun startsEveryCompletePlayableDiagramWithOneConnectedLiquidField() {
        for (difficulty in listOf("easy", "normal", "hard")) {
            for (seed in 0u until 50u) {
                val round = generateRound(seed, difficulty)
                val state = createLabelingState(round.puzzle, round.solution)
                val topCells = state.cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
                assertEquals("$difficulty seed $seed ${round.family}", 1, topCells.size)
                val topField = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, topCells[0].labelPoint) }
                assertEquals("$difficulty seed $seed ${round.family}", listOf("L"), topField?.expectedAssemblage)
                val topPhase = round.puzzle.phases.find { it.id == topField?.expectedAssemblage?.get(0) }
                assertEquals("$difficulty seed $seed ${round.family}", "L", topPhase?.symbol)
                assertEquals("$difficulty seed $seed ${round.family}", "liquid", topPhase?.kind)
                val bottomCells = state.cells.filter { cell -> cell.boundary.any { it.geometryId == "frame-bottom" } }
                assertTrue("$difficulty seed $seed ${round.family} bottom fields", bottomCells.isNotEmpty())
                for (cell in bottomCells) {
                    val field = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                    assertFalse("$difficulty seed $seed ${round.family} liquid at bottom", field!!.expectedAssemblage.any { phaseId ->
                        round.puzzle.phases.find { it.id == phaseId }?.kind == "liquid"
                    })
                }
            }
        }
    }
}
