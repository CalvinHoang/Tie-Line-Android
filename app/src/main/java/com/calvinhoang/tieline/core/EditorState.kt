package com.calvinhoang.tieline.core

import java.time.Instant

fun createInitialState(puzzle: PuzzleDefinition, now: Long = System.currentTimeMillis()): ConstructionState = ConstructionState(
    puzzleId = puzzle.id,
    points = emptyList(),
    geometry = emptyList(),
    cells = emptyList(),
    activeTool = "point",
    activePointRoleId = puzzle.pointRoles.firstOrNull()?.id,
    instructionsCollapsed = false,
    viewport = ViewportState(1.0, 0.0, 0.0),
    metrics = PuzzleMetrics(
        activeMilliseconds = 0,
        timerStartedAt = now,
        submitCount = 0,
        submissionsRemaining = 3,
        scoredAttemptEnded = false,
        continuingUnscored = false,
        localInvalidityCheckingEnabled = false,
        pointMoveCount = 0,
        geometryDeleteCount = 0,
        phaseDeleteCount = 0,
        undoCount = 0,
    ),
    solved = false,
    revealed = false,
)

fun createLabelingState(puzzle: PuzzleDefinition, solution: HiddenSolution, now: Long = System.currentTimeMillis()): ConstructionState {
    val points = solution.points.mapIndexed { index, item -> PlayerPoint("point:${item.roleId}", item.roleId, item.point, index) }
    val geometry: List<PlayerGeometry> = solution.curves.mapIndexed { index, curve ->
        QuadraticCurveGeometry(
            id = "generated-curve:$index",
            startPointId = "point:${curve.startRoleId}",
            endPointId = "point:${curve.endRoleId}",
            control = curve.recommendedControl,
            createdBy = "generated",
            semanticRole = curve.semanticRole,
            boundaryKind = curve.boundaryKind,
            compositionSiteId = curve.compositionSiteId,
            fieldBoundary = curve.fieldBoundary,
        )
    } + solution.invariants.mapIndexed { index, invariant ->
        InvariantHorizontalGeometry(
            id = "generated-horizontal:$index",
            startPointId = "point:${invariant.startRoleId}",
            endPointId = "point:${invariant.endRoleId}",
            interiorPointIds = invariant.interiorRoleIds.map { "point:$it" },
            temperatureCelsius = invariant.temperatureCelsius,
            phaseOrder = emptyList(),
            createdBy = "generated",
        )
    }
    return createInitialState(puzzle, now).copy(
        points = points,
        geometry = geometry,
        cells = extractFaces(points, geometry),
        activeTool = "label",
        activePointRoleId = null,
        activePhaseId = puzzle.diagramLabels.firstOrNull()?.id,
    )
}

fun activeMilliseconds(state: ConstructionState, now: Long = System.currentTimeMillis()): Long {
    if (state.solved || (state.metrics.scoredAttemptEnded && !state.metrics.continuingUnscored) || state.metrics.timerStartedAt == null) {
        return state.metrics.activeMilliseconds
    }
    return state.metrics.activeMilliseconds + (now - state.metrics.timerStartedAt).coerceAtLeast(0)
}

fun pauseTimer(state: ConstructionState, now: Long = System.currentTimeMillis()): ConstructionState {
    if (state.metrics.timerStartedAt == null) return state
    return state.copy(metrics = state.metrics.copy(activeMilliseconds = activeMilliseconds(state, now), timerStartedAt = null))
}

fun resumeTimer(state: ConstructionState, now: Long = System.currentTimeMillis()): ConstructionState {
    if (state.solved || (state.metrics.scoredAttemptEnded && !state.metrics.continuingUnscored) || state.metrics.timerStartedAt != null) return state
    return state.copy(metrics = state.metrics.copy(timerStartedAt = now))
}

fun placeOrMovePoint(state: ConstructionState, roleId: String, point: LogicalPoint): ConstructionState {
    val existing = state.points.find { it.roleId == roleId }
    val points = if (existing != null) state.points.map { if (it.id == existing.id) it.copy(point = point) else it }
    else state.points + PlayerPoint("point:$roleId", roleId, point, state.points.size)
    return state.copy(
        points = points,
        cells = extractFaces(points, state.geometry, state.cells),
        metrics = state.metrics.copy(pointMoveCount = state.metrics.pointMoveCount + if (existing != null) 1 else 0),
    )
}

fun addGeometry(state: ConstructionState, geometry: PlayerGeometry): ConstructionState {
    val next = state.geometry + geometry
    return state.copy(geometry = next, cells = extractFaces(state.points, next, state.cells))
}

fun updateGeometry(state: ConstructionState, geometry: PlayerGeometry): ConstructionState {
    val next = state.geometry.map { if (it.id == geometry.id) geometry else it }
    return state.copy(geometry = next, cells = extractFaces(state.points, next, state.cells))
}

fun deleteGeometry(state: ConstructionState, geometryId: String): ConstructionState {
    val next = state.geometry.filter { it.id != geometryId }
    return state.copy(
        geometry = next,
        cells = extractFaces(state.points, next, state.cells),
        selectedElementId = null,
        metrics = state.metrics.copy(geometryDeleteCount = state.metrics.geometryDeleteCount + 1),
    )
}

fun deletePoint(state: ConstructionState, pointId: String): ConstructionState {
    if (state.geometry.any { geometry ->
            geometry.startPointId == pointId || geometry.endPointId == pointId ||
                (geometry is InvariantHorizontalGeometry && pointId in geometry.interiorPointIds)
        }) return state
    val points = state.points.filter { it.id != pointId }
    return state.copy(points = points, cells = extractFaces(points, state.geometry, state.cells))
}

private fun orderedAssemblage(current: List<PhaseId>, phaseId: PhaseId, preferredOrder: List<PhaseId>): List<PhaseId> {
    val phases = (current + phaseId).distinct()
    if (preferredOrder.isEmpty()) return phases
    val rank = preferredOrder.withIndex().associate { it.value to it.index }
    return phases.sortedBy { rank[it] ?: Int.MAX_VALUE }
}

fun addPhaseToCell(state: ConstructionState, cellId: String, phaseId: PhaseId, preferredOrder: List<PhaseId> = emptyList()): ConstructionState {
    val cell = state.cells.find { it.id == cellId }
    if (cell == null || phaseId in cell.phaseOrder) return state
    return state.copy(cells = state.cells.map { if (it.id == cellId) it.copy(phaseOrder = orderedAssemblage(it.phaseOrder, phaseId, preferredOrder)) else it })
}

fun removePhaseFromCell(state: ConstructionState, cellId: String, phaseId: PhaseId): ConstructionState {
    val cell = state.cells.find { it.id == cellId }
    if (cell == null || phaseId !in cell.phaseOrder) return state
    return state.copy(
        cells = state.cells.map { if (it.id == cellId) it.copy(phaseOrder = it.phaseOrder - phaseId) else it },
        metrics = state.metrics.copy(phaseDeleteCount = state.metrics.phaseDeleteCount + 1),
    )
}

fun clearPhaseLabels(state: ConstructionState): ConstructionState {
    val removedCount = state.cells.sumOf { it.phaseOrder.size }
    if (removedCount == 0) return state
    return state.copy(
        activeTool = "label",
        selectedElementId = null,
        cells = state.cells.map { it.copy(phaseOrder = emptyList()) },
        metrics = state.metrics.copy(phaseDeleteCount = state.metrics.phaseDeleteCount + removedCount),
    )
}

fun togglePhaseInCell(state: ConstructionState, cellId: String, phaseId: PhaseId, preferredOrder: List<PhaseId> = emptyList()): ConstructionState {
    val cell = state.cells.find { it.id == cellId } ?: return state
    return if (phaseId in cell.phaseOrder) removePhaseFromCell(state, cellId, phaseId) else addPhaseToCell(state, cellId, phaseId, preferredOrder)
}

fun setTool(state: ConstructionState, tool: ToolId): ConstructionState = state.copy(
    activeTool = tool,
    activePointRoleId = if (tool == "point") state.activePointRoleId else null,
    activePhaseId = if (tool == "label") state.activePhaseId else null,
    selectedElementId = null,
    instructionsCollapsed = if (tool == "point") false else state.instructionsCollapsed,
)

fun formatElapsed(milliseconds: Long): String {
    val totalSeconds = milliseconds / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
}

fun markSolved(state: ConstructionState): ConstructionState = state.copy(
    solved = true,
    lastSubmitStatus = "solved",
    metrics = state.metrics.copy(timerStartedAt = null, solvedAt = Instant.now().toString()),
)

