package com.calvinhoang.tieline.domain

sealed interface ValidationResult {
    data object Solved : ValidationResult
    data class Incomplete(val emptyFieldCount: Int) : ValidationResult
    data object Incorrect : ValidationResult
}

fun validateLabels(
    puzzle: PuzzleDefinition,
    labels: Map<String, List<PhaseId>>,
): ValidationResult {
    val emptyFields = puzzle.fields.count { labels[it.id].isNullOrEmpty() }
    if (emptyFields > 0) return ValidationResult.Incomplete(emptyFields)
    val matches = puzzle.fields.all { field ->
        canonicalPhaseKey(labels[field.id].orEmpty()) == canonicalPhaseKey(field.expectedAssemblage)
    }
    return if (matches) ValidationResult.Solved else ValidationResult.Incorrect
}

