package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

// Translations of src/editor/state.test.ts, src/game/validator.test.ts, src/canvas/face-extraction.test.ts,
// src/canvas/label-placement.test.ts, src/domain/diagram-notation.test.ts, src/domain/concepts.test.ts,
// src/domain/fixtures.test.ts, and src/domain/generated-diagram-integration.test.ts cases not already
// covered by CoreParityTest.
class ProductModulesSourceSuiteParityTest {

    // --- editor/state.test.ts ---

    @Test fun storesCellPhasesInCanonicalOrderRegardlessOfClickOrder() {
        val round = generateRound(0u, "easy")
        val order = round.puzzle.phases.map { it.id }
        var state = createLabelingState(round.puzzle, round.solution)
        val cellId = state.cells[0].id
        state = addPhaseToCell(state, cellId, "beta", order)
        state = addPhaseToCell(state, cellId, "L", order)
        assertEquals(listOf("L", "beta"), state.cells.first { it.id == cellId }.phaseOrder)
    }

    @Test fun returnsTheSameStateForDuplicateAdditions() {
        val round = generateRound(0u, "easy")
        val state = createLabelingState(round.puzzle, round.solution)
        val cellId = state.cells[0].id
        val once = addPhaseToCell(state, cellId, "L")
        assertSame(once, addPhaseToCell(once, cellId, "L"))
    }

    @Test fun togglesTheActivePhaseDirectlyOnFields() {
        val round = generateRound(0u, "easy")
        val order = round.puzzle.phases.map { it.id }
        var state = createLabelingState(round.puzzle, round.solution)
        val cellId = state.cells[0].id
        state = togglePhaseInCell(state, cellId, "L", order)
        assertEquals(listOf("L"), state.cells.first { it.id == cellId }.phaseOrder)
        state = togglePhaseInCell(state, cellId, "L", order)
        assertEquals(emptyList<String>(), state.cells.first { it.id == cellId }.phaseOrder)
    }

    @Test fun clearsEveryFieldLabelWithoutChangingThePuzzleOrCurrentPhase() {
        val round = generateRound(0u, "normal")
        var state = createLabelingState(round.puzzle, round.solution)
        state = addPhaseToCell(state, state.cells[0].id, "L")
        state = addPhaseToCell(state, state.cells[1].id, round.puzzle.phases.last().id)
        val cleared = clearPhaseLabels(state)
        assertTrue(cleared.cells.all { it.phaseOrder.isEmpty() })
        assertEquals(state.puzzleId, cleared.puzzleId)
        assertEquals(state.activePhaseId, cleared.activePhaseId)
        assertEquals(state.metrics.phaseDeleteCount + 2, cleared.metrics.phaseDeleteCount)
        assertSame(cleared, clearPhaseLabels(cleared))
    }

    // --- game/validator.test.ts ---

    private fun goldenConstruction(): Pair<List<PlayerPoint>, List<PlayerGeometry>> {
        val points = goldenSolution.points.mapIndexed { index, item -> PlayerPoint("point:${item.roleId}", item.roleId, item.point, index) }
        val geometry: List<PlayerGeometry> = goldenSolution.curves.mapIndexed { index, curve ->
            QuadraticCurveGeometry(
                id = "curve:$index",
                startPointId = "point:${curve.startRoleId}",
                endPointId = "point:${curve.endRoleId}",
                control = curve.recommendedControl,
                createdBy = "player",
            )
        } + InvariantHorizontalGeometry(
            id = "horizontal:0",
            startPointId = "point:alpha-eut",
            endPointId = "point:beta-eut",
            interiorPointIds = listOf("point:eutectic"),
            temperatureCelsius = 700.0,
            phaseOrder = emptyList(),
            createdBy = "player",
        )
        return points to geometry
    }

    private fun solvedGoldenState(): ConstructionState {
        val (points, geometry) = goldenConstruction()
        val cells = extractFaces(points, geometry).map { cell ->
            val expected = goldenSolution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
            cell.copy(phaseOrder = expected?.expectedAssemblage?.reversed() ?: emptyList())
        }
        return createInitialState(goldenPuzzle).copy(points = points, geometry = geometry, cells = cells)
    }

    @Test fun reportsAnEmptyBoardAsIncomplete() {
        assertEquals("incomplete", validateSubmit(createInitialState(goldenPuzzle), goldenPuzzle, goldenSolution).status)
    }

    @Test fun acceptsFieldLabelsRegardlessOfInsertionOrderWithoutInvariantLabels() {
        assertEquals(ValidationResult("solved", emptyList()), validateSubmit(solvedGoldenState(), goldenPuzzle, goldenSolution))
    }

    @Test fun ignoresCosmeticCurveControlChanges() {
        var state = solvedGoldenState()
        val geometry = state.geometry.mapIndexed { index, item ->
            if (index == 0 && item is QuadraticCurveGeometry) item.copy(control = point(15.0, 875.0)) else item
        }
        state = state.copy(geometry = geometry, cells = extractFaces(state.points, geometry, state.cells))
        assertEquals("solved", validateSubmit(state, goldenPuzzle, goldenSolution).status)
    }

    @Test fun rejectsAWrongInstructionCoordinate() {
        var state = solvedGoldenState()
        state = state.copy(points = state.points.map {
            if (it.roleId == "eutectic") it.copy(point = it.point.copy(compositionBPercent = 50.0)) else it
        })
        assertEquals("incorrect", validateSubmit(state, goldenPuzzle, goldenSolution).status)
    }

    // --- canvas/face-extraction.test.ts ---

    @Test fun preservesLabelsWhenOnlyCosmeticControlPointsChange() {
        val (points, geometry) = goldenConstruction()
        val cells = extractFaces(points, geometry).mapIndexed { index, cell -> cell.copy(phaseOrder = listOf("phase-$index")) }
        val changed = geometry.mapIndexed { index, item ->
            if (index == 0 && item is QuadraticCurveGeometry) item.copy(control = item.control.copy(compositionBPercent = item.control.compositionBPercent + 1)) else item
        }
        val next = extractFaces(points, changed, cells)
        assertEquals(6, next.map { it.phaseOrder }.count { it.isNotEmpty() })
    }

    // --- canvas/label-placement.test.ts ---

    @Test fun fitsEveryCorrectGeneratedAssemblageInsideItsActualExtractedField() {
        val pools = listOf("easy" to 5, "normal" to 8, "hard" to 14)
        for ((difficulty, count) in pools) {
            for (seed in 0u until (count * 3).toUInt()) {
                val round = generateRound(seed, difficulty)
                val state = createLabelingState(round.puzzle, round.solution)
                for (cell in state.cells) {
                    val expected = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                        ?: round.solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
                        ?: error("Missing expected field for $difficulty seed $seed")
                    val placement = fieldLabelPlacement(cell.polygon, maxOf(2, expected.expectedAssemblage.size))
                    assertTrue("$difficulty seed $seed field ${expected.role}", placement.fits)
                }
            }
        }
    }

    // --- domain/diagram-notation.test.ts ---

    @Test fun keepsMonotectoidGlobalAlphaSeparateFromAlphaBranchNotation() {
        val family = generateCompleteSolidDecompositionRound(8u, "normal", "monotectoid")
        assertEquals("monotectoid", family.family)
        val adapted = adaptPhaseIdentities(family.puzzle, family.solution)
        val puzzle = adapted.puzzle; val solution = adapted.solution
        val invariant = solution.invariants.first { it.reactionType == "monotectoid" }
        val parent = invariant.reactantPhaseIds!![0]
        val familyProduct = invariant.productPhaseIds!!.first { id ->
            puzzle.phases.find { it.id == id }?.phaseFamilyId == puzzle.phases.find { it.id == parent }?.phaseFamilyId
        }
        assertEquals("α₁", invariant.participantNotation?.get(parent))
        assertEquals("α₂", invariant.participantNotation?.get(familyProduct))
        val singletonFamilyFields = solution.expectedFields.filter {
            it.expectedAssemblage.size == 1 && it.expectedAssemblage[0] in listOf(parent, familyProduct)
        }
        assertEquals(2, singletonFamilyFields.size)
        assertTrue(singletonFamilyFields.all { it.expectedLabelIds?.get(0)?.startsWith("family:") == true })
        assertEquals(1, singletonFamilyFields.map { it.expectedLabelIds?.get(0) }.toSet().size)
        val global = puzzle.diagramLabels.first { it.id == singletonFamilyFields[0].expectedLabelIds?.get(0) }
        assertEquals("α", global.symbol)
        assertEquals("global-phase", global.scope)
        assertTrue(puzzle.title.contains("α₁ → α₂ + β"))
    }

    @Test fun usesGlobalLAboveAMonotecticButBranchNumbersForItsInvariant() {
        val round = generateRound(5u, "hard")
        assertEquals("rule-composed", round.family)
        val invariant = round.solution.invariants.first { it.reactionType == "monotectic" }
        val top = round.solution.expectedFields.first { it.expectedAssemblage == listOf("L") }
        assertEquals(listOf("L"), top.expectedLabelIds)
        assertEquals("L", round.puzzle.diagramLabels.first { it.id == "L" }.symbol)
        assertTrue((invariant.participantNotation ?: emptyMap()).values.containsAll(listOf("L₁", "L₂")))
    }

    // --- domain/concepts.test.ts ---

    @Test fun definesEveryCriticalPointByAVisiblePhaseTransition() {
        val criticalPoints = RULE_CONCEPTS.filter { it.category == "Critical points" }
        assertEquals(11, criticalPoints.size)
        for (concept in criticalPoints) {
            assertFalse(concept.title, concept.reaction.isNullOrEmpty())
            assertFalse(concept.title, concept.direction.isNullOrEmpty())
            assertTrue(concept.title, Regex("consum|becomes unstable|separates", RegexOption.IGNORE_CASE).containsMatchIn(concept.transitionNote ?: ""))
        }
    }

    @Test fun drawsAndDescribesEveryPlayableInvariantFromTheSharedReactionRegistry() {
        val coolingEquations = REACTION_RULES.values.map { it.coolingEquation }.toSet()
        val invariantConcepts = RULE_CONCEPTS.filter { it.reaction in coolingEquations }
        assertEquals(coolingEquations, invariantConcepts.mapNotNull { it.reaction }.toSet())
        assertFalse(RULE_CONCEPTS.any { it.id == "inverse-peritectic" })
        assertEquals("metatectic", RULE_CONCEPTS.first { it.id == "metatectic-point" }.diagram)
    }

    // --- domain/fixtures.test.ts ---

    @Test fun loadsCompatiblePublicAndHiddenFixtures() {
        assertEquals(goldenPuzzle.id, goldenSolution.puzzleId)
        val roles = goldenPuzzle.pointRoles.map { it.id }.toSet()
        assertTrue(goldenSolution.points.all { it.roleId in roles })
        assertEquals(goldenPuzzle.expectedFieldCount, goldenSolution.expectedFields.size)
        assertEquals(7, goldenPuzzle.pointRoles.size)
        assertEquals(7, goldenSolution.points.size)
    }

    @Test fun keepsTheScientificAnchorsAndInvariantExact() {
        val byRole = { roleId: String -> goldenSolution.points.first { it.roleId == roleId }.point }
        assertEquals(point(0.0, 1000.0), byRole("a-melt"))
        assertEquals(point(100.0, 850.0), byRole("b-melt"))
        assertEquals(point(40.0, 700.0), byRole("eutectic"))
        val invariant = goldenSolution.invariants[0]
        assertEquals(700.0, invariant.temperatureCelsius, 0.0)
        assertEquals("alpha-eut", invariant.startRoleId)
        assertEquals("beta-eut", invariant.endRoleId)
        assertEquals(listOf("eutectic"), invariant.interiorRoleIds)
    }

    // --- domain/generated-diagram-integration.test.ts ---

    @Test fun exercisesTheWeightedGenerationSystemAndIndependentlyAcceptsEveryOutput() {
        val cycles = 3
        val ruleWeights = mapOf(
            "easy" to mapOf(
                "compound-double-eutectic" to 1, "peritectic" to 1, "limited-eutectic" to 1, "simple-eutectic" to 1,
                "peritectoid" to 1, "subsolidus-polymorph" to 1, "eutectoid" to 1,
            ),
            "normal" to mapOf("rule-composed-normal" to 1),
            "hard" to mapOf("large-binary-hard" to 1),
        )
        for ((difficulty, rules) in ruleWeights) {
            val totalWeight = rules.values.sum()
            val selections = mutableMapOf<String, Int>()
            val geometrySignatures = mutableMapOf<String, MutableSet<String>>()
            for (seed in 0u until (totalWeight * cycles).toUInt()) {
                val round = generateRound(seed, difficulty)
                val contract = round.generationContract!!
                val geometryAudit = auditPhaseEquilibria(round.puzzle, round.solution)
                val signature = round.solution.points.joinToString("|") { "${it.roleId}:${it.point.compositionBPercent},${it.point.temperatureCelsius}" }
                val state = createLabelingState(round.puzzle, round.solution)
                val solvedState = state.copy(cells = state.cells.map { cell ->
                    val field = round.solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
                        ?: round.solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
                    cell.copy(phaseOrder = field?.let(::expectedLabels) ?: emptyList())
                })

                selections[contract.ruleId] = (selections[contract.ruleId] ?: 0) + 1
                geometrySignatures.getOrPut(contract.ruleId) { mutableSetOf() } += signature

                assertTrue("$difficulty seed $seed ${round.family}", geometryAudit.valid && geometryAudit.violations.isEmpty())
                assertEquals("$difficulty seed $seed answer key", ValidationResult("solved", emptyList()), validateSubmit(solvedState, round.puzzle, round.solution))
                val definedPhaseIds = round.puzzle.phases.map { it.id }.toSet()
                val definedLabelIds = round.puzzle.diagramLabels.map { it.id }.toSet()
                assertTrue(round.solution.expectedFields.all { field -> field.expectedAssemblage.all { it in definedPhaseIds } })
                assertTrue(round.solution.expectedFields.all { field -> field.expectedLabelIds?.all { it in definedLabelIds } != false })
                if ("liquid-immiscibility" in contract.requiredFeatures) {
                    assertTrue(round.puzzle.phases.map { it.symbol }.containsAll(listOf("L", "L₁", "L₂")))
                    assertTrue(round.solution.expectedFields.any { it.expectedAssemblage.joinToString("+") == "L1+L2" })
                    assertTrue(round.solution.expectedFields.any { it.expectedAssemblage == listOf("L") })
                }
                assertEquals(round.solution.invariants.size, round.thermodynamicCertificate?.certifiedInvariantCount)
                if (round.solution.invariants.isNotEmpty()) {
                    assertEquals("generated-diagram", round.topologyCertificate?.scope)
                    assertEquals(round.solution.invariants.size, round.topologyCertificate?.certifiedInvariantCount)
                }
                for ((reactionType, expectedCount) in contract.requiredInvariantCounts) {
                    assertEquals("$difficulty seed $seed $reactionType", expectedCount, round.solution.invariants.count { it.reactionType == reactionType })
                }
            }
            for ((ruleId, weight) in rules) {
                assertEquals("$difficulty $ruleId selection count", weight * cycles, selections[ruleId])
                assertTrue("$difficulty $ruleId geometry variation", (geometrySignatures[ruleId]?.size ?: 0) > 1)
            }
        }
    }

    @Test fun generatesAndCertifiesACoupledEutecticPeritecticDiagram() {
        val family = generateCoupledEutecticPeritectic(5u, "normal")
        assertEquals("coupled-eutectic-peritectic", family.family)
        val adapted = adaptPhaseIdentities(family.puzzle, family.solution)
        val puzzle = adapted.puzzle; val solution = adapted.solution
        val geometryAudit = auditPhaseEquilibria(puzzle, solution)
        val thermodynamicAudit = auditRoundThermodynamicRealizability(puzzle, solution)

        assertEquals(listOf("eutectic", "peritectic"), solution.invariants.map { it.reactionType })
        val roles = puzzle.phases.map { it.symbol to it.compositionRole }
        assertTrue(roles.contains("α" to "a-terminal"))
        assertTrue(roles.contains("γ" to "intermediate"))
        assertTrue(roles.contains("β" to "b-terminal"))
        assertEquals(3, solution.expectedFields.count { it.texture == "partial-solubility" })
        assertTrue(geometryAudit.violations.joinToString { it.ruleId }, geometryAudit.valid && geometryAudit.violations.isEmpty())
        assertEquals(9, geometryAudit.cellCount)
        assertTrue(thermodynamicAudit.valid && thermodynamicAudit.violations.isEmpty())
    }

    @Test fun generatesAndCertifiesALiquidSpinodalDiagramWithoutTreatingTheSpinodalAsAnInvariant() {
        val round = generateRound(8u, "hard")
        val geometryAudit = auditPhaseEquilibria(round.puzzle, round.solution)
        val thermodynamicAudit = auditRoundThermodynamicRealizability(round.puzzle, round.solution)
        val invariantCounts = round.solution.invariants.groupingBy { it.reactionType }.eachCount()

        assertEquals("rule-composed", round.family)
        assertEquals("liquid-spinodal", round.featuredFeature)
        assertTrue((invariantCounts["syntectic"] ?: 0) >= 1)
        assertEquals(2, round.solution.curves.count { it.boundaryKind == "stability-guide" })
        assertFalse(round.solution.invariants.any { it.reactionType.contains("spinodal") })
        assertTrue(round.solution.expectedFields.count { it.expectedAssemblage.joinToString("+") == "L1+L2" } >= 1)
        assertTrue(geometryAudit.valid && geometryAudit.violations.isEmpty())
        assertTrue(thermodynamicAudit.valid && thermodynamicAudit.violations.isEmpty())
        assertEquals(round.solution.invariants.size, round.topologyCertificate?.certifiedInvariantCount)
        assertEquals(round.solution.invariants.size, round.thermodynamicCertificate?.certifiedInvariantCount)
    }

    @Test fun derivesAndEnforcesMonotecticParentAndProductLiquidIdentities() {
        val round = generateRound(5u, "hard")
        val invariant = round.solution.invariants.first { it.reactionType == "monotectic" }
        val phaseById = round.puzzle.phases.associateBy { it.id }
        val parentId = invariant.reactantPhaseIds!!.first { phaseById[it]?.kind == "liquid" }
        val productId = invariant.productPhaseIds!!.first { phaseById[it]?.kind == "liquid" }

        assertEquals("rule-composed", round.family)
        assertEquals("monotectic", round.featuredFeature)
        val parent = phaseById.getValue(parentId)
        assertEquals("L1", parent.id); assertEquals("L₁", parent.symbol); assertEquals("Parent liquid", parent.name)
        val product = phaseById.getValue(productId)
        assertEquals("L2", product.id); assertEquals("L₂", product.symbol); assertEquals("Second liquid", product.name)
        val homogeneous = phaseById.getValue("L")
        assertEquals("L", homogeneous.symbol); assertEquals("Homogeneous liquid", homogeneous.name)
        assertTrue(round.solution.expectedFields.any { it.expectedAssemblage == listOf("L") })
        val audit = auditPhaseEquilibria(round.puzzle, round.solution)
        assertTrue(audit.valid && audit.violations.isEmpty())

        val reversedPuzzle = round.puzzle.copy(phases = round.puzzle.phases.map {
            when (it.id) {
                "L1" -> it.copy(symbol = "L₂")
                "L2" -> it.copy(symbol = "L₁")
                else -> it
            }
        })
        val reversedAudit = auditPhaseEquilibria(reversedPuzzle, round.solution)
        assertFalse(reversedAudit.valid)
        assertTrue(reversedAudit.violations.map { it.ruleId }.contains("monotectic-liquid-identity"))
    }
}
