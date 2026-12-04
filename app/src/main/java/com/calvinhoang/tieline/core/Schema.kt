package com.calvinhoang.tieline.core

import java.io.Serializable

typealias PhaseId = String
typealias DiagramLabelId = String
typealias PointRoleId = String
typealias GeometryId = String
typealias CellId = String
typealias BinaryInvariantType = String
typealias PhaseKind = String
typealias PhaseCompositionRole = String
typealias PhaseTemperatureRole = String
typealias ReactionType = String
typealias BoundaryKind = String
typealias ToolId = String
typealias SubmitStatus = String
typealias ViolationCategory = String

const val CONSTRUCTION_VERSION = 3

data class InvariantIncidence(val above: List<List<PhaseId>>, val below: List<List<PhaseId>>)

data class LogicalPoint(val compositionBPercent: Double, val temperatureCelsius: Double) : Serializable

data class PhaseDefinition(
    val id: PhaseId,
    val symbol: String,
    val name: String,
    val kind: PhaseKind,
    val required: Boolean,
    val compositionGroupId: String? = null,
    val phaseFamilyId: String? = null,
    val compositionRole: PhaseCompositionRole? = null,
    val temperatureRole: PhaseTemperatureRole? = null,
    val labelEquivalenceGroup: String? = null,
    val compositionSiteId: String? = null,
    val fixedCompositionBPercent: Double? = null,
    val intermediateThermalMode: String? = null,
    val partialSolubility: Boolean? = null,
)

data class IntermediateCompositionDefinition(
    val id: String,
    val label: String,
    val compositionBPercent: Double,
    val phaseIds: List<PhaseId>,
)

sealed interface PlacementConstraint : Serializable {
    data object LeftEdge : PlacementConstraint
    data object RightEdge : PlacementConstraint
    data object BottomEdge : PlacementConstraint
    data class FixedTemperature(val temperatureCelsius: Double) : PlacementConstraint
}

data class PointRoleDefinition(
    val id: PointRoleId,
    val symbol: String,
    val instructionLabel: String,
    val constraint: PlacementConstraint,
    val required: Boolean,
)

data class PlayerPoint(
    val id: String,
    val roleId: PointRoleId,
    val point: LogicalPoint,
    val createdAtOrdinal: Int,
) : Serializable

sealed interface PlayerGeometry : Serializable {
    val id: GeometryId
    val startPointId: String
    val endPointId: String
    val createdBy: String
}

data class QuadraticCurveGeometry(
    override val id: GeometryId,
    override val startPointId: String,
    override val endPointId: String,
    val control: LogicalPoint,
    override val createdBy: String,
    val boundaryKind: BoundaryKind? = null,
    val compositionSiteId: String? = null,
    val semanticRole: String? = null,
    val fieldBoundary: Boolean? = null,
) : PlayerGeometry

data class InvariantHorizontalGeometry(
    override val id: GeometryId,
    override val startPointId: String,
    override val endPointId: String,
    val interiorPointIds: List<String>,
    val temperatureCelsius: Double,
    val phaseOrder: List<PhaseId>,
    override val createdBy: String,
) : PlayerGeometry

data class OrientedBoundaryRef(
    val geometryId: String,
    val segmentId: String? = null,
    val direction: String,
) : Serializable

data class ExtractedCell(
    val id: CellId,
    val dimension: Int = 2,
    val boundary: List<OrientedBoundaryRef>,
    val polygon: List<LogicalPoint>,
    val labelPoint: LogicalPoint,
    val phaseOrder: List<PhaseId>,
) : Serializable

data class NumericInstruction(val id: String, val compactText: String, val roleId: PointRoleId? = null)

data class RequiredCurveSpec(
    val startRoleId: PointRoleId,
    val endRoleId: PointRoleId,
    val semanticRole: String,
    val boundaryKind: BoundaryKind,
    val compositionSiteId: String? = null,
)

data class DiagramLabelDefinition(
    val id: DiagramLabelId,
    val symbol: String,
    val name: String,
    val phaseIds: List<PhaseId>,
    val scope: String,
    val colorPhaseId: PhaseId,
    val labelEquivalenceGroup: String? = null,
)

data class RequiredInvariantSpec(
    val startRoleId: PointRoleId,
    val endRoleId: PointRoleId,
    val interiorRoleIds: List<PointRoleId>,
    val expectedAssemblage: List<PhaseId>,
    val reactionType: ReactionType,
    val incidence: InvariantIncidence? = null,
    val reactantPhaseIds: List<PhaseId>? = null,
    val productPhaseIds: List<PhaseId>? = null,
    val phaseCompositionRoleIds: Map<PhaseId, PointRoleId>? = null,
    val participantNotation: Map<PhaseId, String>? = null,
)

data class ExpectedFieldSpec(
    val role: String,
    val expectedAssemblage: List<PhaseId>,
    val expectedLabelIds: List<DiagramLabelId>? = null,
    val witnessPoint: LogicalPoint,
    val texture: String? = null,
)

data class EndMemberLabels(val left: String, val right: String)

/**
 * Real temperature scale for boards computed from measured systems. Geometry
 * stays on the internal 0–1100 scale; this maps it back to °C for the axis.
 */
data class TemperatureAxis(
    val minimumCelsius: Double,
    val maximumCelsius: Double,
    val ticksCelsius: List<Double>,
    val compositionLabel: String,
) {
    fun logical(celsius: Double) = (celsius - minimumCelsius) / (maximumCelsius - minimumCelsius) * 1100.0
}

data class PuzzleDefinition(
    val schemaVersion: String,
    val id: String,
    val title: String,
    val compositionMinPercentB: Double,
    val compositionMaxPercentB: Double,
    val temperatureMinCelsius: Double,
    val temperatureMaxCelsius: Double,
    val endMemberLabels: EndMemberLabels,
    val intermediateCompositions: List<IntermediateCompositionDefinition>,
    val phases: List<PhaseDefinition>,
    val diagramLabels: List<DiagramLabelDefinition>,
    val pointRoles: List<PointRoleDefinition>,
    val instructions: List<NumericInstruction>,
    val permittedTools: List<ToolId>,
    val requiredCurves: List<RequiredCurveSpec>,
    val requiredInvariants: List<RequiredInvariantSpec>,
    val expectedFieldCount: Int,
    val expectedFields: List<ExpectedFieldSpec>,
    val allowExtraGeometryOnSubmit: Boolean,
    val temperatureAxis: TemperatureAxis? = null,
)

data class HiddenPointSolution(val roleId: PointRoleId, val point: LogicalPoint)

data class SolutionCurve(
    val startRoleId: PointRoleId,
    val endRoleId: PointRoleId,
    val recommendedControl: LogicalPoint,
    val semanticRole: String? = null,
    val boundaryKind: BoundaryKind? = null,
    val compositionSiteId: String? = null,
    val fieldBoundary: Boolean? = null,
)

data class HiddenInvariantSolution(
    val startRoleId: PointRoleId,
    val endRoleId: PointRoleId,
    val interiorRoleIds: List<PointRoleId>,
    val temperatureCelsius: Double,
    val expectedAssemblage: List<PhaseId>,
    val reactionType: ReactionType,
    val incidence: InvariantIncidence? = null,
    val reactantPhaseIds: List<PhaseId>? = null,
    val productPhaseIds: List<PhaseId>? = null,
    val phaseCompositionRoleIds: Map<PhaseId, PointRoleId>? = null,
    val participantNotation: Map<PhaseId, String>? = null,
)

data class HiddenSolution(
    val puzzleId: String,
    val points: List<HiddenPointSolution>,
    val curves: List<SolutionCurve>,
    val invariants: List<HiddenInvariantSolution>,
    val expectedFields: List<ExpectedFieldSpec>,
)

data class ViewportState(val scale: Double, val translateX: Double, val translateY: Double) : Serializable

data class PuzzleMetrics(
    val activeMilliseconds: Long,
    val timerStartedAt: Long? = null,
    val submitCount: Int,
    val submissionsRemaining: Int,
    val scoredAttemptEnded: Boolean,
    val continuingUnscored: Boolean,
    val localInvalidityCheckingEnabled: Boolean,
    val pointMoveCount: Int,
    val geometryDeleteCount: Int,
    val phaseDeleteCount: Int,
    val undoCount: Int,
    val solvedAt: String? = null,
) : Serializable

data class ConstructionState(
    val version: Int = CONSTRUCTION_VERSION,
    val puzzleId: String,
    val points: List<PlayerPoint>,
    val geometry: List<PlayerGeometry>,
    val cells: List<ExtractedCell>,
    val activeTool: ToolId,
    val activePointRoleId: PointRoleId? = null,
    val activePhaseId: PhaseId? = null,
    val selectedElementId: String? = null,
    val instructionsCollapsed: Boolean,
    val viewport: ViewportState,
    val metrics: PuzzleMetrics,
    val solved: Boolean,
    val revealed: Boolean,
    val lastSubmitStatus: SubmitStatus? = null,
) : Serializable

data class RuleViolation(
    val ruleId: String,
    val category: ViolationCategory,
    val severity: String,
    val elementIds: List<String>,
    val message: String,
)

data class ValidationResult(val status: String, val violations: List<RuleViolation>)
