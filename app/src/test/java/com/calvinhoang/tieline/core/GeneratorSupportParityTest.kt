package com.calvinhoang.tieline.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GeneratorSupportParityTest {
    @Test fun intermediateThermalScheduleHasExactEightSlotDistribution() {
        val modes = (0u..7u).map { intermediateScenario(it, 0).thermalMode }
        assertEquals(4, modes.count { it == "congruent" })
        assertEquals(2, modes.count { it == "incongruent" })
        assertEquals(1, modes.count { it == "eutectoid" })
        assertEquals(1, modes.count { it == "peritectoid" })
    }

    @Test fun intermediateFormulaIsReducedAndSupportsCompoundEndMembers() {
        assertEquals("AB", intermediateFormula("A", "B", 0, 1))
        assertEquals("A₂B", intermediateFormula("A", "B", 0, 2))
        assertEquals("AB₂", intermediateFormula("A", "B", 1, 2))
        assertEquals("ABC", intermediateFormula("AB", "C", 0, 1))
    }

    @Test fun mulberryRandomMatchesKnownJavascriptSequence() {
        val random = SeededRandom(1u)
        assertEquals(0.6270739405881613, random.next(), 0.0)
        assertEquals(0.002735721180215478, random.next(), 0.0)
        assertEquals(0.5274470399599522, random.next(), 0.0)
    }
}

