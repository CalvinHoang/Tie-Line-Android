package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LeadTinTest {
    @Test fun completeSixFieldGame() {
        val round = generateRound(1u, "pb-sn")
        val (puzzle, solution) = round.puzzle to round.solution
        val tie = solution.invariants.single()
        assertEquals(182.2, tie.temperatureCelsius, 0.0001)
        val points = solution.points.associate { it.roleId to it.point }
        val phaseCompositions = tie.phaseCompositionRoleIds!!.mapValues { points.getValue(it.value).compositionBPercent }
        assertEquals(mapOf("alpha" to 18.91, "L" to 62.13, "beta" to 96.59), phaseCompositions)
        var board = createLabelingState(puzzle, solution)
        fun status() = validateSubmit(board, puzzle, solution).status
        assertEquals("incomplete", status())
        // Probe by physical location, independently of the generated answer key.
        val probes = mapOf(point(50.0, 350.0) to listOf("L"),
            point(25.0, 230.0) to listOf("alpha", "L"),
            point(85.0, 195.0) to listOf("beta", "L"),
            point(2.0, 220.0) to listOf("alpha"),
            point(99.6, 200.0) to listOf("beta"),
            point(50.0, 150.0) to listOf("alpha", "beta"))
        fun cellId(p: LogicalPoint) = board.cells.single { pointInPolygon(p, it.polygon) }.id
        assertEquals(6, probes.keys.map(::cellId).distinct().size)
        for ((probe, phases) in probes) {
            for (phase in phases) board = togglePhaseInCell(board, cellId(probe), phase)
        }
        val liquid = cellId(point(50.0, 350.0))
        board = togglePhaseInCell(board, liquid, "alpha")
        assertEquals("incorrect", status())
        board = togglePhaseInCell(board, liquid, "alpha")
        assertEquals("solved", status())
    }
}
