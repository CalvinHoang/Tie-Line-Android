package com.calvinhoang.tieline.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidationTest {
    @Test
    fun solvedLabelsAreOrderIndependent() {
        val labels = goldenEutecticPuzzle.fields.associate { field ->
            field.id to field.expectedAssemblage.reversed()
        }

        assertEquals(ValidationResult.Solved, validateLabels(goldenEutecticPuzzle, labels))
    }

    @Test
    fun missingLabelsAreIncomplete() {
        val result = validateLabels(goldenEutecticPuzzle, mapOf("liquid" to listOf("L")))

        assertTrue(result is ValidationResult.Incomplete)
        assertEquals(5, (result as ValidationResult.Incomplete).emptyFieldCount)
    }

    @Test
    fun wrongAssemblageIsIncorrect() {
        val labels = goldenEutecticPuzzle.fields.associate { field ->
            field.id to if (field.id == "liquid") listOf("alpha") else field.expectedAssemblage
        }

        assertEquals(ValidationResult.Incorrect, validateLabels(goldenEutecticPuzzle, labels))
    }
}

