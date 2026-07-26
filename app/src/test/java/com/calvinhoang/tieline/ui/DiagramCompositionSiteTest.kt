package com.calvinhoang.tieline.ui

import com.calvinhoang.tieline.core.IntermediateCompositionDefinition
import com.calvinhoang.tieline.core.PhaseDefinition
import com.calvinhoang.tieline.core.goldenPuzzle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DiagramCompositionSiteTest {
    @Test
    fun `recovers a fixed composition omitted from puzzle sites`() {
        val puzzle = goldenPuzzle.copy(
            phases = goldenPuzzle.phases + PhaseDefinition(
                id = "seam",
                symbol = "γ",
                name = "Intermediate solid solution",
                kind = "intermediate-solid-solution",
                required = true,
                fixedCompositionBPercent = 75.0,
            ),
        )

        val sites = boardCompositionSites(puzzle)

        assertEquals(1, sites.size)
        assertEquals(75.0, sites.single().compositionBPercent, 0.0)
        assertEquals(listOf("seam"), sites.single().phaseIds)
        assertNull(sites.single().label)
    }

    @Test
    fun `merges a dangling phase into an explicit site at the same composition`() {
        val puzzle = goldenPuzzle.copy(
            intermediateCompositions = listOf(
                IntermediateCompositionDefinition("compound", "AB", 50.0, listOf("compound")),
            ),
            phases = goldenPuzzle.phases + listOf(
                PhaseDefinition("compound", "γ", "Compound", "line-compound", true, fixedCompositionBPercent = 50.0),
                PhaseDefinition("solution", "δ", "Solution", "intermediate-solid-solution", true, fixedCompositionBPercent = 50.0),
            ),
        )

        val site = boardCompositionSites(puzzle).single()

        assertEquals("AB", site.label)
        assertEquals(listOf("compound", "solution"), site.phaseIds)
    }
}
