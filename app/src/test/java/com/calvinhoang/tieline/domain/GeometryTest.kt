package com.calvinhoang.tieline.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {
    @Test
    fun quadraticSamplingPreservesEndpoints() {
        val start = LogicalPoint(0.0, 1000.0)
        val control = LogicalPoint(20.0, 800.0)
        val end = LogicalPoint(40.0, 700.0)
        val sampled = sampleQuadratic(start, control, end)

        assertEquals(start, sampled.first())
        assertEquals(end, sampled.last())
        assertEquals(25, sampled.size)
    }

    @Test
    fun everyGoldenWitnessFallsInsideItsExpectedField() {
        val witnesses = mapOf(
            "liquid" to LogicalPoint(50.0, 900.0),
            "alpha" to LogicalPoint(2.0, 500.0),
            "beta" to LogicalPoint(96.0, 425.0),
            "liquid-alpha" to LogicalPoint(12.0, 850.0),
            "liquid-beta" to LogicalPoint(78.0, 775.0),
            "alpha-beta" to LogicalPoint(50.0, 350.0),
        )

        goldenEutecticPuzzle.fields.forEach { field ->
            assertTrue("${field.id} witness", pointInPolygon(witnesses.getValue(field.id), field.polygon))
        }
        assertFalse(pointInPolygon(LogicalPoint(50.0, 900.0), goldenEutecticPuzzle.fields.first { it.id == "alpha-beta" }.polygon))
    }
}

