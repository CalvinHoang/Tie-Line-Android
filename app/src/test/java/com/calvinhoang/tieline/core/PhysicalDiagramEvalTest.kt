package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhysicalDiagramEvalTest {
    @Test
    fun `fixed pressure binary phase rule has the expected dimensionality`() {
        assertEquals(2, condensedBinaryDegreesOfFreedom(1))
        assertEquals(1, condensedBinaryDegreesOfFreedom(2))
        assertEquals(0, condensedBinaryDegreesOfFreedom(3))
        assertEquals(-1, condensedBinaryDegreesOfFreedom(4))
    }

    @Test
    fun `generated diagram passes render gate but is honest about global Gibbs scope`() {
        val round = generateSimpleRound(7u)

        val evaluation = evaluatePhysicalDiagram(round.puzzle, round.solution)

        assertTrue(evaluation.acceptedForRendering)
        assertNull(evaluation.globallyThermodynamic)
        assertEquals(
            PhysicalEvalStatus.NotEvaluated,
            evaluation.layers.single { it.id == "global-gibbs-lower-envelope" }.status,
        )
    }

    @Test
    fun `interior dangling equilibrium boundary is rejected by graph degree`() {
        val round = generateSimpleRound(7u)
        val dangling = HiddenPointSolution("dangling", LogicalPoint(44.0, 760.0))
        val curves = round.solution.curves.mapIndexed { index, curve ->
            if (index == 0) curve.copy(endRoleId = dangling.roleId) else curve
        }

        val evaluation = evaluatePhysicalDiagram(
            round.puzzle,
            round.solution.copy(points = round.solution.points + dangling, curves = curves),
        )

        assertFalse(evaluation.acceptedForRendering)
        assertTrue(
            evaluation.phaseEquilibriaAudit.violations.any {
                it.ruleId == "interior-boundary-not-dangling" && "point:dangling" in it.elementIds
            },
        )
    }

    @Test
    fun `optional global Gibbs layer rejects a skeleton not on the lower envelope`() {
        val round = generateSimpleRound(7u)
        val alwaysLiquid = listOf(
            ThermodynamicPhaseModel("L", { _, _ -> 0.0 }),
            ThermodynamicPhaseModel("alpha", { _, _ -> 100.0 }, fixedCompositionBPercent = 0.0),
            ThermodynamicPhaseModel("beta", { _, _ -> 100.0 }, fixedCompositionBPercent = 100.0),
        )

        val evaluation = evaluatePhysicalDiagram(
            round.puzzle,
            round.solution,
            globalPhaseModels = alwaysLiquid,
        )

        assertFalse(evaluation.acceptedForRendering)
        assertEquals(false, evaluation.globallyThermodynamic)
        assertEquals(
            PhysicalEvalStatus.Fail,
            evaluation.layers.single { it.id == "global-gibbs-lower-envelope" }.status,
        )
        assertTrue(evaluation.globalThermodynamicResult?.violations?.isNotEmpty() == true)
    }
}
