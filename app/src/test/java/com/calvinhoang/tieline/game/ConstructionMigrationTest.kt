package com.calvinhoang.tieline.game

import com.calvinhoang.tieline.core.CONSTRUCTION_VERSION
import com.calvinhoang.tieline.core.goldenPuzzle
import com.calvinhoang.tieline.core.goldenSolution
import com.calvinhoang.tieline.core.createLabelingState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConstructionMigrationTest {
    @Test
    fun `rejects obsolete generated geometry but preserves current matching rounds`() {
        val current = createLabelingState(goldenPuzzle, goldenSolution)
        val obsolete = current.copy(version = CONSTRUCTION_VERSION - 1)

        assertTrue(constructionCompatible(current, goldenPuzzle.id))
        assertFalse(constructionCompatible(obsolete, goldenPuzzle.id))
        assertFalse(constructionCompatible(current, "another-puzzle"))
    }
}
