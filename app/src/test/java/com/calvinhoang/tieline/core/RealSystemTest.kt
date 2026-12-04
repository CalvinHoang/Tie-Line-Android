package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class RealSystemTest {
    companion object {
        @JvmStatic @BeforeClass fun installAssets() {
            val directory = File("src/main/assets/real-systems")
            RealSystemCatalogue.install { name -> File(directory, name).readText() }
        }
    }

    private fun solve(round: GeneratedRound): ConstructionState {
        var board = createLabelingState(round.puzzle, round.solution)
        for (cell in board.cells) {
            val expected = round.solution.expectedFields.single { pointInPolygon(it.witnessPoint, cell.polygon) }
            for (phase in expected.expectedAssemblage) board = togglePhaseInCell(board, cell.id, phase)
        }
        return board
    }

    @Test fun everyBundledBoardIsAPlayableLabellingRound() {
        val index = RealSystemCatalogue.index()
        assertTrue("the catalogue ships boards", index.size >= 5)
        for (entry in index) {
            val system = RealSystemCatalogue.system(entry.id)
            val round = generateRound(7u, realDifficultyOf(entry.id))
            val board = createLabelingState(round.puzzle, round.solution)
            assertEquals("${entry.id} face count", system.fields.size, board.cells.size)
            assertEquals("${entry.id} index field count", entry.fieldCount, board.cells.size)
            // Every drawn face holds exactly one witness, so grading is unambiguous.
            for (cell in board.cells) {
                val witnesses = round.solution.expectedFields.count { pointInPolygon(it.witnessPoint, cell.polygon) }
                assertEquals("${entry.id} witnesses in ${cell.id}", 1, witnesses)
            }
            assertEquals("${entry.id} incomplete before labelling", "incomplete", validateSubmit(board, round.puzzle, round.solution).status)
            assertEquals("${entry.id} solved with the computed assemblages", "solved", validateSubmit(solve(round), round.puzzle, round.solution).status)
            // Knots join quadratic pieces; every boundary piece starts and ends on a node.
            val nodeIds = system.nodes.map { it.id }.toSet()
            system.boundaries.forEach { boundary ->
                assertEquals(boundary.nodeIds.size - 1, boundary.controls.size)
                assertTrue(boundary.nodeIds.all { it in nodeIds })
            }
            assertTrue("${entry.id} cites its source", system.source.citation.isNotBlank() && system.source.licence.isNotBlank())
        }
    }

    @Test fun leadTinMatchesTheAssessment() {
        val system = RealSystemCatalogue.system("pb-sn")
        val eutectic = system.invariants.single()
        assertEquals("eutectic", eutectic.type)
        assertEquals(listOf("alpha", "L", "beta"), eutectic.phases)
        assertEquals(listOf("L"), eutectic.reactants)
        assertEquals(181.4, eutectic.temperature, 1.0)
        assertEquals(61.7, eutectic.compositions[1], 0.5)
        assertEquals(327.5, system.meltingPoints.single { it.component == "Pb" }.temperature, 0.2)
        assertEquals(231.9, system.meltingPoints.single { it.component == "Sn" }.temperature, 0.2)
        // The axis now ends just above lead's melting point instead of at 1100 °C.
        assertTrue(system.temperatureMax < 400.0)

        val round = generateRound(1u, realDifficultyOf("pb-sn"))
        var board = createLabelingState(round.puzzle, round.solution)
        // Probe by physical location in °C and wt% Sn, independently of the answer key.
        val probes = mapOf(
            RealPoint(50.0, 300.0) to listOf("L"),
            RealPoint(25.0, 230.0) to listOf("alpha", "L"),
            RealPoint(85.0, 195.0) to listOf("beta", "L"),
            RealPoint(4.0, 200.0) to listOf("alpha"),
            RealPoint(98.5, 150.0) to listOf("beta"),
            RealPoint(50.0, 100.0) to listOf("alpha", "beta"),
        )
        fun cellId(p: RealPoint) = board.cells.single { pointInPolygon(system.logical(p), it.polygon) }.id
        assertEquals(6, probes.keys.map(::cellId).distinct().size)
        for ((probe, phases) in probes) for (phase in phases) board = togglePhaseInCell(board, cellId(probe), phase)
        assertEquals("solved", validateSubmit(board, round.puzzle, round.solution).status)
        board = togglePhaseInCell(board, cellId(RealPoint(50.0, 300.0)), "alpha")
        assertEquals("incorrect", validateSubmit(board, round.puzzle, round.solution).status)
    }

    @Test fun congruentCompoundSplitsItsLiquidFields() {
        val system = RealSystemCatalogue.system("mg-si")
        assertTrue(system.nodes.any { it.kind == "congruent-melting" && kotlin.math.abs(it.point.x - 36.6) < 0.5 })
        assertEquals(2, system.fields.count { it.phases == listOf("L", "mg2si") })
        assertEquals(listOf("eutectic", "eutectic"), system.invariants.map { it.type })
    }

    @Test fun miniJsonReadsEscapesAndNumbers() {
        val parsed = MiniJson.parse("""{"a":[1,-2.5e2,true,null],"b":"α\n\"x\""}""") as Map<*, *>
        assertEquals(listOf(1.0, -250.0, true, null), parsed["a"])
        assertEquals("α\n\"x\"", parsed["b"])
    }
}
