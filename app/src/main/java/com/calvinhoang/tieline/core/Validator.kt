package com.calvinhoang.tieline.core

private fun violation(ruleId: String, category: String, message: String, elementIds: List<String> = emptyList()) =
    RuleViolation(ruleId, category, "error", elementIds, message)

private fun <T> permutations(items: List<T>): List<List<T>> {
    if (items.size < 2) return listOf(items)
    return items.flatMapIndexed { index, item -> permutations(items.filterIndexed { candidate, _ -> candidate != index }).map { listOf(item) + it } }
}

private fun permittedPhaseMappings(puzzle: PuzzleDefinition): List<Map<PhaseId, PhaseId>> {
    val groups = puzzle.diagramLabels.filter { it.labelEquivalenceGroup != null }.groupBy { it.labelEquivalenceGroup!! }.values.map { group -> group.map { it.id } }
    var mappings: List<Map<PhaseId, PhaseId>> = listOf(emptyMap())
    groups.filter { it.size >= 2 }.forEach { ids ->
        mappings = mappings.flatMap { base ->
            permutations(ids).map { permutation -> base + ids.mapIndexed { index, id -> id to permutation[index] } }
        }
    }
    return mappings
}

fun expectedLabels(field: ExpectedFieldSpec): List<DiagramLabelId> = field.expectedLabelIds ?: field.expectedAssemblage

private fun fieldsMatchUnderOnePermittedMapping(cells: List<ExtractedCell>, puzzle: PuzzleDefinition, solution: HiddenSolution): Boolean {
    val comparisons = cells.map { cell -> cell to (solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
        ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }) }
    if (comparisons.any { it.second == null }) return false
    return permittedPhaseMappings(puzzle).any { mapping ->
        comparisons.all { (cell, expected) ->
            val mapped = cell.phaseOrder.map { mapping[it] ?: it }
            canonicalPhaseKey(mapped) == canonicalPhaseKey(expectedLabels(requireNotNull(expected)))
        }
    }
}

fun validateSubmit(state: ConstructionState, puzzle: PuzzleDefinition, solution: HiddenSolution): ValidationResult {
    val requiredRoles = puzzle.pointRoles.filter { it.required }
    if (requiredRoles.any { role -> state.points.none { it.roleId == role.id } }) {
        return ValidationResult("incomplete", listOf(violation("M-P1", "puzzle", "Place every required anchor before submitting.")))
    }
    solution.points.forEach { expected ->
        val actual = state.points.find { it.roleId == expected.roleId }
        if (actual != null && !sameLogicalPoint(actual.point, expected.point)) {
            return ValidationResult("incorrect", listOf(violation("M-P4", "instruction", "One or more anchors do not match the instructions.", listOf(actual.id))))
        }
    }
    val curves = state.geometry.filterIsInstance<QuadraticCurveGeometry>()
    val invariants = state.geometry.filterIsInstance<InvariantHorizontalGeometry>()
    if (curves.size < puzzle.requiredCurves.size || invariants.size < puzzle.requiredInvariants.size) {
        return ValidationResult("incomplete", listOf(violation("M-G1", "puzzle", "The construction is missing required geometry.")))
    }
    if (curves.size > puzzle.requiredCurves.size || invariants.size > puzzle.requiredInvariants.size) {
        return ValidationResult("incorrect", listOf(violation("M-G5", "puzzle", "The construction contains extra geometry.")))
    }
    fun roleForPointId(pointId: String) = state.points.find { it.id == pointId }?.roleId.orEmpty()
    val actualCurvePairs = curves.map { unorderedPairKey(roleForPointId(it.startPointId), roleForPointId(it.endPointId)) }.toSet()
    if (puzzle.requiredCurves.any { unorderedPairKey(it.startRoleId, it.endRoleId) !in actualCurvePairs }) {
        return ValidationResult("incorrect", listOf(violation("M-G2", "scientific", "The boundary incidence does not match the required topology.")))
    }
    puzzle.requiredInvariants.forEach { required ->
        val horizontal = invariants.find { unorderedPairKey(roleForPointId(it.startPointId), roleForPointId(it.endPointId)) == unorderedPairKey(required.startRoleId, required.endRoleId) }
        val horizontalRoles = horizontal?.interiorPointIds?.map(::roleForPointId).orEmpty()
        if (horizontal == null || !required.interiorRoleIds.all { it in horizontalRoles }) {
            return ValidationResult("incorrect", listOf(violation("M-G4", "scientific", "An invariant does not include the required anchors.", horizontal?.let { listOf(it.id) }.orEmpty())))
        }
    }
    if (state.cells.size < puzzle.expectedFieldCount) return ValidationResult("incomplete", listOf(violation("M-C1", "puzzle", "The diagram does not yet contain all required fields.")))
    if (state.cells.size > puzzle.expectedFieldCount) return ValidationResult("incorrect", listOf(violation("M-C1", "puzzle", "The diagram contains an unexpected field.")))
    if (state.cells.any { it.phaseOrder.isEmpty() }) return ValidationResult("incomplete", listOf(violation("M-C2", "puzzle", "Every field needs a phase assemblage.")))
    if (state.cells.any { it.phaseOrder.size > 2 }) return ValidationResult("incorrect", listOf(violation("M-C3", "scientific", "A two-dimensional field may contain at most two phases.")))
    if (!fieldsMatchUnderOnePermittedMapping(state.cells, puzzle, solution)) return ValidationResult("incorrect", listOf(violation("M-C5", "scientific", "One or more field assemblages are incorrect.")))
    return ValidationResult("solved", emptyList())
}

fun localPointViolations(state: ConstructionState, solution: HiddenSolution): Set<String> {
    if (!state.metrics.localInvalidityCheckingEnabled) return emptySet()
    return state.points.filter { point -> solution.points.find { it.roleId == point.roleId }?.let { !sameLogicalPoint(point.point, it.point) } == true }.map { it.id }.toSet()
}

