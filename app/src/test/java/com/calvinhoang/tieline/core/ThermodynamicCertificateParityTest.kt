package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ThermodynamicCertificateParityTest {
    private val options = ThermodynamicCertificateOptions(0.0, 100.0, 0.0, 100.0, 1.0, 50.0, 1e-9)

    @Test fun stableCompleteSolutionIsOnePhase() {
        val certificate = createThermodynamicCertificate(
            listOf(ThermodynamicPhaseModel("alpha", { composition, temperature -> (composition / 100).pow(2) + .001 * temperature })), options,
        )
        val equilibrium = certificate.equilibriumAt(37.0, 25.0)
        assertEquals("one-phase", equilibrium.kind)
        assertEquals(listOf("alpha"), equilibrium.states.map { it.phaseId })
        assertEquals(37.0, equilibrium.states.first().compositionBPercent, 0.0)
        assertEquals(303, certificate.equilibria.size)
        assertTrue(compareThermodynamicContract(certificate, ThermodynamicContract(fields = listOf(ThermodynamicFieldContract("solid", 37.0, 25.0, listOf("alpha"))))).accepted)
    }

    @Test fun miscibilityGapFindsTwoCompositionsOfOnePhase() {
        val certificate = createThermodynamicCertificate(
            listOf(ThermodynamicPhaseModel("alpha", { composition, _ -> val x = composition / 100; (x - .2).pow(2) * (x - .8).pow(2) }, 20.0, 80.0)),
            options.copy(compositionMinBPercent = 20.0, compositionMaxBPercent = 80.0),
        )
        val equilibrium = certificate.equilibriumAt(50.0, 50.0)
        assertEquals("two-phase", equilibrium.kind)
        assertEquals(listOf("alpha" to 20.0, "alpha" to 80.0), equilibrium.states.map { it.phaseId to it.compositionBPercent })
        assertTrue(compareThermodynamicContract(certificate, ThermodynamicContract(fields = listOf(ThermodynamicFieldContract("gap", 50.0, 50.0, listOf("alpha", "alpha"))))).accepted)
    }

    @Test fun collinearThirdPhaseAndMismatchReportingMatchWeb() {
        val certificate = createThermodynamicCertificate(
            listOf(
                ThermodynamicPhaseModel("alpha", { _, _ -> 0.0 }, fixedCompositionBPercent = 20.0),
                ThermodynamicPhaseModel("liquid", { _, temperature -> (temperature - 50) * .01 }, fixedCompositionBPercent = 50.0),
                ThermodynamicPhaseModel("beta", { _, _ -> 0.0 }, fixedCompositionBPercent = 80.0),
            ), options.copy(compositionMinBPercent = 20.0, compositionMaxBPercent = 80.0),
        )
        assertEquals(listOf("alpha", "liquid", "beta"), certificate.equilibriumAt(40.0, 50.0).states.map { it.phaseId })
        val invariant = ThermodynamicInvariantContract("eutectic", 50.0, 20.0, 80.0, listOf("alpha", "liquid", "beta"))
        assertTrue(compareThermodynamicContract(certificate, ThermodynamicContract(invariants = listOf(invariant))).accepted)
        val wrong = compareThermodynamicContract(certificate, ThermodynamicContract(invariants = listOf(invariant.copy(id = "wrong", temperatureCelsius = 75.0))))
        assertFalse(wrong.accepted)
        assertEquals(3, wrong.violations.size)
        assertEquals("invariant-assemblage-mismatch", wrong.violations.first().code)
    }
}

