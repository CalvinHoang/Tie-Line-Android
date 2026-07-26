package com.calvinhoang.tieline.core

enum class PhysicalEvalStatus { Pass, Fail, NotEvaluated }

data class PhysicalEvalLayer(
    val id: String,
    val status: PhysicalEvalStatus,
    val findings: List<String>,
)

data class PhysicalDiagramEvaluation(
    val acceptedForRendering: Boolean,
    val globallyThermodynamic: Boolean?,
    val layers: List<PhysicalEvalLayer>,
    val phaseEquilibriaAudit: PhaseEquilibriaAudit,
    val localThermodynamicAudit: RoundThermodynamicAuditResult,
    val globalThermodynamicResult: ThermodynamicContractResult?,
)

/**
 * Gibbs' phase rule for a condensed binary system at fixed pressure:
 *
 *     F = C - P + 1 = 3 - P
 *
 * The bulk-composition axis adds a phase-fraction coordinate inside a
 * two-phase field; it does not add an intensive thermodynamic degree of
 * freedom.
 */
fun condensedBinaryDegreesOfFreedom(phaseCount: Int): Int {
    require(phaseCount > 0) { "phaseCount must be positive." }
    return 3 - phaseCount
}

fun thermodynamicContractFor(
    solution: HiddenSolution,
    probesPerField: Int = 5,
): ThermodynamicContract {
    require(probesPerField > 0) { "probesPerField must be positive." }
    val pointByRole = solution.points.associate { it.roleId to it.point }
    val diagram = generatedGeometry(solution)
    val cells = extractFaces(diagram.points, diagram.geometry)
    val fieldProbes = cells.flatMapIndexed { cellIndex, cell ->
        val field = solution.expectedFields.find { sameLogicalPoint(it.witnessPoint, cell.labelPoint) }
            ?: solution.expectedFields.find { pointInPolygon(it.witnessPoint, cell.polygon) }
            ?: error("Extracted cell ${cell.id} has no thermodynamic field contract.")
        val candidates = buildList {
            add(cell.labelPoint)
            cell.polygon.forEach { vertex ->
                add(
                    LogicalPoint(
                        compositionBPercent = cell.labelPoint.compositionBPercent * .8 + vertex.compositionBPercent * .2,
                        temperatureCelsius = cell.labelPoint.temperatureCelsius * .8 + vertex.temperatureCelsius * .2,
                    ),
                )
            }
        }.filter { point -> pointInPolygon(point, cell.polygon) || sameLogicalPoint(point, cell.labelPoint) }
            .distinctBy { point ->
                "${"%.8f".format(point.compositionBPercent)}:${"%.8f".format(point.temperatureCelsius)}"
            }
            .take(probesPerField)
        candidates.mapIndexed { probeIndex, point ->
            ThermodynamicFieldContract(
                id = "${field.role}-cell-$cellIndex-probe-$probeIndex",
                compositionBPercent = point.compositionBPercent,
                temperatureCelsius = point.temperatureCelsius,
                expectedPhaseIds = field.expectedAssemblage,
            )
        }
    }
    return ThermodynamicContract(
        fields = fieldProbes,
        invariants = solution.invariants.mapIndexed { index, invariant ->
            val compositions = (listOf(invariant.startRoleId) + invariant.interiorRoleIds + invariant.endRoleId)
                .map { roleId ->
                    requireNotNull(pointByRole[roleId]) {
                        "Invariant ${index + 1} references missing point role $roleId."
                    }.compositionBPercent
                }
            ThermodynamicInvariantContract(
                id = "invariant-$index-${invariant.reactionType}",
                temperatureCelsius = invariant.temperatureCelsius,
                compositionMinBPercent = compositions.min(),
                compositionMaxBPercent = compositions.max(),
                expectedPhaseIds = invariant.expectedAssemblage,
            )
        },
    )
}

/**
 * Physics gate for a rendered T-X diagram.
 *
 * Without supplied Gibbs models this certifies the semantic geometry, Gibbs
 * phase-rule dimensionality, reaction grammar, and local Gibbs realizability
 * of every invariant archetype. With Gibbs models it additionally requires
 * every field witness and invariant span to lie on one global lower envelope.
 */
fun evaluatePhysicalDiagram(
    puzzle: PuzzleDefinition,
    solution: HiddenSolution,
    globalPhaseModels: List<ThermodynamicPhaseModel>? = null,
    globalOptions: ThermodynamicCertificateOptions? = null,
): PhysicalDiagramEvaluation {
    val structural = auditPhaseEquilibria(puzzle, solution)
    val localGibbs = auditRoundThermodynamicRealizability(puzzle, solution)

    val structuralGroups = structural.violations.groupBy { violation ->
        when (violation.category) {
            "geometry", "topology" -> "geometry-topology"
            "phase-rule" -> "phase-rule"
            else -> "phase-model-reaction"
        }
    }
    fun structuralLayer(id: String) = PhysicalEvalLayer(
        id,
        if (structuralGroups[id].isNullOrEmpty()) PhysicalEvalStatus.Pass else PhysicalEvalStatus.Fail,
        structuralGroups[id].orEmpty().map { "${it.ruleId}: ${it.message}" },
    )

    val phaseRuleFindings = buildList {
        solution.expectedFields.forEach { field ->
            val phaseCount = field.expectedAssemblage.distinct().size
            val degrees = if (phaseCount > 0) condensedBinaryDegreesOfFreedom(phaseCount) else -1
            if (phaseCount !in 1..2 || degrees !in 1..2) {
                add("${field.role}: $phaseCount phases gives F=$degrees; a finite binary T-X field requires one or two phases.")
            }
        }
        solution.invariants.forEachIndexed { index, invariant ->
            val phaseCount = invariant.expectedAssemblage.distinct().size
            val degrees = if (phaseCount > 0) condensedBinaryDegreesOfFreedom(phaseCount) else -1
            if (phaseCount != 3 || degrees != 0) {
                add("invariant $index: $phaseCount phases gives F=$degrees; a fixed-pressure binary invariant requires P=3 and F=0.")
            }
        }
    } + structuralGroups["phase-rule"].orEmpty().map { "${it.ruleId}: ${it.message}" }

    val phaseRuleLayer = PhysicalEvalLayer(
        "phase-rule",
        if (phaseRuleFindings.isEmpty()) PhysicalEvalStatus.Pass else PhysicalEvalStatus.Fail,
        phaseRuleFindings,
    )
    val localLayer = PhysicalEvalLayer(
        "local-gibbs-realizability",
        if (localGibbs.valid) PhysicalEvalStatus.Pass else PhysicalEvalStatus.Fail,
        localGibbs.violations.map { "${it.ruleId}: ${it.message}" },
    )

    val globalResult = globalPhaseModels?.let { models ->
        val options = globalOptions ?: ThermodynamicCertificateOptions(
            compositionMinBPercent = puzzle.compositionMinPercentB,
            compositionMaxBPercent = puzzle.compositionMaxPercentB,
            temperatureMinCelsius = puzzle.temperatureMinCelsius,
            temperatureMaxCelsius = puzzle.temperatureMaxCelsius,
            compositionStepBPercent = 1.0,
            temperatureStepCelsius = 10.0,
            energyTolerance = 1e-7,
            includeEquilibriumGrid = false,
        )
        compareThermodynamicContract(
            createThermodynamicCertificate(models, options),
            thermodynamicContractFor(solution),
        )
    }
    val globalLayer = PhysicalEvalLayer(
        "global-gibbs-lower-envelope",
        when {
            globalResult == null -> PhysicalEvalStatus.NotEvaluated
            globalResult.accepted -> PhysicalEvalStatus.Pass
            else -> PhysicalEvalStatus.Fail
        },
        globalResult?.violations.orEmpty().map { "${it.code}: ${it.message}" },
    )

    val layers = listOf(
        structuralLayer("geometry-topology"),
        phaseRuleLayer,
        structuralLayer("phase-model-reaction"),
        localLayer,
        globalLayer,
    )
    return PhysicalDiagramEvaluation(
        acceptedForRendering = structural.valid && localGibbs.valid && globalResult?.accepted != false,
        globallyThermodynamic = globalResult?.accepted,
        layers = layers,
        phaseEquilibriaAudit = structural,
        localThermodynamicAudit = localGibbs,
        globalThermodynamicResult = globalResult,
    )
}
