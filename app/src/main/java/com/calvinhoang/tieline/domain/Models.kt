package com.calvinhoang.tieline.domain

typealias PhaseId = String

data class LogicalPoint(
    val compositionBPercent: Double,
    val temperatureCelsius: Double,
)

data class PhaseDefinition(
    val id: PhaseId,
    val symbol: String,
    val name: String,
)

data class QuadraticBoundary(
    val start: LogicalPoint,
    val control: LogicalPoint,
    val end: LogicalPoint,
)

data class InvariantLine(
    val start: LogicalPoint,
    val end: LogicalPoint,
)

data class FieldDefinition(
    val id: String,
    val polygon: List<LogicalPoint>,
    val expectedAssemblage: List<PhaseId>,
)

data class PuzzleDefinition(
    val id: String,
    val title: String,
    val temperatureMinCelsius: Double,
    val temperatureMaxCelsius: Double,
    val endMemberLeft: String,
    val endMemberRight: String,
    val phases: List<PhaseDefinition>,
    val boundaries: List<QuadraticBoundary>,
    val invariants: List<InvariantLine>,
    val fields: List<FieldDefinition>,
)

