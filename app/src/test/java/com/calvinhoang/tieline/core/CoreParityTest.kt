package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreParityTest {
    @Test fun extractsExactlySixGoldenFields() {
        val state = createLabelingState(goldenPuzzle, goldenSolution, 1_000)
        assertEquals(6, state.cells.size)
        goldenPuzzle.expectedFields.forEach { expected ->
            assertEquals(1, state.cells.count { pointInPolygon(expected.witnessPoint, it.polygon) })
        }
    }

    @Test fun canonicalOrderingAndNoOpIdentityMatchWebReducer() {
        val state = createLabelingState(goldenPuzzle, goldenSolution)
        val cell = state.cells.first()
        val beta = addPhaseToCell(state, cell.id, "beta", listOf("L", "alpha", "beta"))
        val both = addPhaseToCell(beta, cell.id, "L", listOf("L", "alpha", "beta"))
        assertEquals(listOf("L", "beta"), both.cells.first { it.id == cell.id }.phaseOrder)
        assertSame(both, addPhaseToCell(both, cell.id, "L", listOf("L", "alpha", "beta")))
    }

    @Test fun semanticallySolvedGoldenBoardValidates() {
        var state = createLabelingState(goldenPuzzle, goldenSolution)
        state.cells.forEach { cell ->
            val expected = goldenSolution.expectedFields.single { pointInPolygon(it.witnessPoint, cell.polygon) }
            expected.expectedAssemblage.forEach { phase -> state = addPhaseToCell(state, cell.id, phase, goldenPuzzle.diagramLabels.map { it.id }) }
        }
        assertEquals("solved", validateSubmit(state, goldenPuzzle, goldenSolution).status)
    }

    @Test fun correctLabelsFitInsideEveryGoldenField() {
        val state = createLabelingState(goldenPuzzle, goldenSolution)
        state.cells.forEach { cell ->
            val expected = goldenSolution.expectedFields.single { pointInPolygon(it.witnessPoint, cell.polygon) }
            assertTrue(fieldLabelPlacement(cell.polygon, expected.expectedAssemblage.size).fits)
        }
    }
}

