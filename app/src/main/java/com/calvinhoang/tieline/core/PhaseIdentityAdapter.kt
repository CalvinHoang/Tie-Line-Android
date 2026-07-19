package com.calvinhoang.tieline.core

data class InferredIdentityInputs(
    val semanticPhases: List<SemanticPhaseRecord>,
    val inferredFacts: List<InferredPhaseFacts>,
    val cells: List<ExtractedCell>,
)

data class AdaptedPhaseIdentity(
    val puzzle: PuzzleDefinition,
    val solution: HiddenSolution,
    val identityPlan: PhaseIdentityPlan,
    val inferredFacts: List<InferredPhaseFacts>,
)

private data class PhaseEvidence(
    val phase: PhaseDefinition,
    val cells: List<ExtractedCell>,
    val singlePhaseCells: List<ExtractedCell>,
    var touchesA: Boolean,
    var touchesB: Boolean,
    var centroid: Double,
    val meanTemperature: Double,
    val compositionSiteId: String?,
    val fixedCompositionBPercent: Double?,
    var temperatureRole: PhaseTemperatureRole? = null,
    var derivativeOf: String? = null,
    var familyKey: String? = null,
)

private fun identityFieldForCell(cell: ExtractedCell, solution: HiddenSolution): ExpectedFieldSpec? =
    solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
        ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }

private fun touches(cell: ExtractedCell, frameId: String) = cell.boundary.any { it.geometryId == frameId }
private fun mean(values: List<Double>, fallback: Double) = if (values.isEmpty()) fallback else values.average()
private fun roleCellsFor(cells: List<ExtractedCell>): List<ExtractedCell> =
    cells.filter { touches(it, "frame-left") != touches(it, "frame-right") }.ifEmpty { cells }

private fun sameCompositionDomain(left: PhaseEvidence, right: PhaseEvidence): Boolean =
    if (left.compositionSiteId != null || right.compositionSiteId != null) {
        left.compositionSiteId != null && left.compositionSiteId == right.compositionSiteId
    } else left.touchesA == right.touchesA && left.touchesB == right.touchesB

private fun compositionContract(evidence: PhaseEvidence): CompositionContract? = when {
    evidence.phase.kind == "liquid" -> null
    evidence.compositionSiteId != null -> "fixed-composition"
    evidence.touchesA && evidence.touchesB -> "complete-range"
    evidence.touchesA -> "a-terminal"
    evidence.touchesB -> "b-terminal"
    else -> "intermediate"
}

private fun phaseState(phase: PhaseDefinition): String = when (phase.kind) {
    "liquid" -> "liquid"
    "line-compound" -> "line-compound"
    else -> "solid-solution"
}

/** Direct Kotlin translation of domain/phase-identity-adapter.ts inference. */
fun inferPhaseIdentityInputs(puzzle: PuzzleDefinition, solution: HiddenSolution): InferredIdentityInputs {
    val diagram = generatedGeometry(solution)
    val cells = extractFaces(diagram.points, diagram.geometry)
    val fieldByCell = cells.associate { it.id to identityFieldForCell(it, solution) }
    val topLiquidSourceKey = cells.asSequence()
        .filter { cell -> cell.boundary.any { it.geometryId == "frame-top" } }
        .mapNotNull { fieldByCell[it.id]?.expectedAssemblage }
        .find { it.size == 1 }?.first()
    val pointByRole = solution.points.associate { it.roleId to it.point }
    val monotectic = solution.invariants.find { it.reactionType == "monotectic" }
    val phaseById = puzzle.phases.associateBy { it.id }
    val parentLiquid = monotectic?.reactantPhaseIds?.find { phaseById[it]?.kind == "liquid" }
    val productLiquid = monotectic?.productPhaseIds?.find { phaseById[it]?.kind == "liquid" }
    fun invariantCompositions(phaseId: String) = solution.invariants.mapNotNull { invariant ->
        invariant.phaseCompositionRoleIds?.get(phaseId)?.let(pointByRole::get)?.compositionBPercent
    }
    val siteByPhase = puzzle.intermediateCompositions.flatMap { site -> site.phaseIds.map { it to site } }.toMap()

    val evidence = linkedMapOf<String, PhaseEvidence>()
    puzzle.phases.forEach { phase ->
        val phaseCells = cells.filter { fieldByCell[it.id]?.expectedAssemblage?.contains(phase.id) == true }
        val singles = phaseCells.filter { fieldByCell[it.id]?.expectedAssemblage == listOf(phase.id) }
        val preferred = singles.ifEmpty { roleCellsFor(phaseCells) }
        val site = siteByPhase[phase.id]
        evidence[phase.id] = PhaseEvidence(
            phase, phaseCells, singles,
            phase.kind != "line-compound" && preferred.any { touches(it, "frame-left") },
            phase.kind != "line-compound" && preferred.any { touches(it, "frame-right") },
            site?.compositionBPercent ?: mean(invariantCompositions(phase.id), mean(preferred.map { it.labelPoint.compositionBPercent }, 50.0)),
            mean(singles.map { it.labelPoint.temperatureCelsius }, mean(phaseCells.map { it.labelPoint.temperatureCelsius }, 550.0)),
            site?.id ?: phase.compositionSiteId, site?.compositionBPercent ?: phase.fixedCompositionBPercent,
            familyKey = phase.phaseFamilyId,
        )
    }

    fun curveKind(index: Int) = solution.curves[index].boundaryKind ?: boundaryKindForRole(solution.curves[index].semanticRole)
    fun incidentCells(index: Int) = cells.filter { cell -> cell.boundary.any { it.geometryId == "generated-curve:$index" } }

    val polymorphGroups = solution.curves.indices.filter { curveKind(it) == "polymorph-boundary" }.flatMap { index ->
        incidentCells(index).mapNotNull { cell ->
            val ids = (fieldByCell[cell.id]?.expectedAssemblage ?: emptyList()).filter { phaseById[it]?.kind != "liquid" }.sorted()
            ids.takeIf { it.size == 2 }
        }
    }.distinct()
    polymorphGroups.forEach { ids ->
        val members = ids.mapNotNull(evidence::get)
        if (members.size == 2 && sameCompositionDomain(members[0], members[1])) {
            val key = "inferred-polymorph-${ids.joinToString("-")}"
            val ordered = members.sortedBy { it.meanTemperature }
            ordered[0].temperatureRole = "low-temperature"; ordered[1].temperatureRole = "high-temperature"
            members.forEach { it.familyKey = key }
        }
    }

    val orderingIndexes = solution.curves.indices.filter { curveKind(it) == "ordering-boundary" }
    if (orderingIndexes.isNotEmpty()) {
        val orderingCells = orderingIndexes.flatMap(::incidentCells).distinctBy { it.id }
        val orderedIds = orderingCells.flatMap { cell ->
            fieldByCell[cell.id]?.takeIf { it.texture == "ordered-solid-solution" }?.expectedAssemblage ?: emptyList()
        }.toSet()
        orderedIds.forEach { orderedId ->
            val ordered = evidence[orderedId] ?: return@forEach
            val candidates = orderingCells.flatMap { fieldByCell[it.id]?.expectedAssemblage ?: emptyList() }
                .filter { it != orderedId && evidence[it]?.phase?.kind != "liquid" }
            val baseId = candidates.find { it !in orderedIds } ?: return@forEach
            val base = evidence[baseId] ?: return@forEach
            val key = "inferred-ordering-$baseId"
            base.familyKey = key; ordered.familyKey = key; ordered.derivativeOf = baseId
            ordered.touchesA = base.touchesA; ordered.touchesB = base.touchesB; ordered.centroid = base.centroid
        }
    }

    evidence.values.filter { it.familyKey != null && it.derivativeOf == null && it.phase.kind != "liquid" }
        .groupBy { it.familyKey!! }.values.forEach { group ->
            if (group.size == 2 && sameCompositionDomain(group[0], group[1]) && group.none { it.temperatureRole != null }) {
                val ordered = group.sortedBy { it.meanTemperature }
                ordered[0].temperatureRole = "low-temperature"; ordered[1].temperatureRole = "high-temperature"
            }
        }

    val semantic = evidence.values.map { item ->
        SemanticPhaseRecord(
            item.phase.id, phaseState(item.phase), compositionContract(item), item.temperatureRole, item.familyKey,
            siteByPhase[item.phase.id]?.label, item.derivativeOf?.let { PhaseRelationship("ordered-derivative", it) }, item.phase.required,
        )
    }
    val facts = evidence.values.map { item ->
        InferredPhaseFacts(
            item.phase.id, item.touchesA, item.touchesB, item.centroid, item.compositionSiteId, item.fixedCompositionBPercent,
            item.temperatureRole, item.derivativeOf,
            if (item.phase.kind != "liquid") null else when (item.phase.id) {
                parentLiquid -> "monotectic-parent"; productLiquid -> "monotectic-product"; topLiquidSourceKey -> "homogeneous-parent"; else -> "immiscible-branch"
            }, false,
        )
    }
    return InferredIdentityInputs(semantic, facts, cells)
}

private fun remapIds(ids: List<PhaseId>?, idMap: Map<PhaseId, PhaseId>) = ids?.map { idMap[it] ?: it }
private fun remapRoleRecord(record: Map<PhaseId, String>?, idMap: Map<PhaseId, PhaseId>) =
    record?.mapKeys { (phaseId, _) -> idMap[phaseId] ?: phaseId }

private fun remapInvariant(invariant: HiddenInvariantSolution, idMap: Map<PhaseId, PhaseId>) = invariant.copy(
    expectedAssemblage = remapIds(invariant.expectedAssemblage, idMap)!!,
    reactantPhaseIds = remapIds(invariant.reactantPhaseIds, idMap), productPhaseIds = remapIds(invariant.productPhaseIds, idMap),
    phaseCompositionRoleIds = remapRoleRecord(invariant.phaseCompositionRoleIds, idMap),
)
private fun remapInvariant(invariant: RequiredInvariantSpec, idMap: Map<PhaseId, PhaseId>) = invariant.copy(
    expectedAssemblage = remapIds(invariant.expectedAssemblage, idMap)!!,
    reactantPhaseIds = remapIds(invariant.reactantPhaseIds, idMap), productPhaseIds = remapIds(invariant.productPhaseIds, idMap),
    phaseCompositionRoleIds = remapRoleRecord(invariant.phaseCompositionRoleIds, idMap),
)

/** Direct Kotlin translation of domain/phase-identity-adapter.ts remapping. */
fun adaptPhaseIdentities(puzzle: PuzzleDefinition, solution: HiddenSolution): AdaptedPhaseIdentity {
    val inferred = inferPhaseIdentityInputs(puzzle, solution)
    val raw = derivePhaseIdentity(inferred.semanticPhases, inferred.inferredFacts)
    fun liquidId(symbol: String) = symbol.replace("L₁", "L1").replace("L₂", "L2").replace("L₃", "L3")
    val rawBySource = raw.phases.associateBy { it.sourceKey }
    val finalBySource = puzzle.phases.associate { phase -> phase.id to if (phase.kind == "liquid") liquidId(rawBySource[phase.id]?.symbol ?: phase.symbol) else raw.phaseIdBySourceKey[phase.id] ?: phase.id }
    val rawToFinal = puzzle.phases.associate { phase -> (raw.phaseIdBySourceKey[phase.id] ?: phase.id) to finalBySource.getValue(phase.id) }
    val identityPlan = PhaseIdentityPlan(
        raw.phases.map { it.copy(id = finalBySource[it.sourceKey] ?: it.id) }, finalBySource,
        raw.answerAutomorphisms.map { mapping -> mapping.mapKeys { (from, _) -> rawToFinal[from] ?: from }.mapValues { (_, to) -> rawToFinal[to] ?: to } },
    )
    val idMap = puzzle.phases.associate { it.id to finalBySource.getValue(it.id) }
    val derivativeKeys = inferred.semanticPhases.filter { it.relationship != null }.map { it.sourceKey }.toSet()
    fun singleCells(sourceKey: String) = inferred.cells.filter { cell -> identityFieldForCell(cell, solution)?.expectedAssemblage == listOf(sourceKey) }
    fun stableDomainRole(sourceKey: String): String {
        val singles = singleCells(sourceKey); val reachesA = singles.any { touches(it, "frame-left") }; val reachesB = singles.any { touches(it, "frame-right") }
        return if (reachesA && reachesB) "complete-range" else if (reachesA) "a-terminal" else if (reachesB) "b-terminal" else "intermediate"
    }
    fun remapFields(fields: List<ExpectedFieldSpec>) = fields.map { it.copy(expectedAssemblage = remapIds(it.expectedAssemblage, idMap)!!) }
    val remappedSolution = solution.copy(invariants = solution.invariants.map { remapInvariant(it, idMap) }, expectedFields = remapFields(solution.expectedFields))
    val phases = identityPlan.phases.map { derived ->
        val definition = derived.toPhaseDefinition()
        definition.copy(compositionRole = when {
            derived.sourceKey in derivativeKeys -> stableDomainRole(derived.sourceKey)
            definition.kind !in setOf("line-compound", "liquid") && singleCells(derived.sourceKey).isEmpty() -> null
            else -> definition.compositionRole
        })
    }
    val remappedPuzzle = puzzle.copy(
        phases = phases,
        intermediateCompositions = puzzle.intermediateCompositions.map { it.copy(phaseIds = remapIds(it.phaseIds, idMap)!!) },
        requiredInvariants = puzzle.requiredInvariants.map { remapInvariant(it, idMap) }, expectedFields = remapFields(puzzle.expectedFields),
    )
    val notated = applyDiagramNotation(remappedPuzzle, remappedSolution)
    return AdaptedPhaseIdentity(notated.first, notated.second, identityPlan, inferred.inferredFacts)
}
