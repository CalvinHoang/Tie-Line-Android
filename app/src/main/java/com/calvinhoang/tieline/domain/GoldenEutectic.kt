package com.calvinhoang.tieline.domain

private val aMelt = LogicalPoint(0.0, 1000.0)
private val bMelt = LogicalPoint(100.0, 850.0)
private val alphaEutectic = LogicalPoint(10.0, 700.0)
private val eutectic = LogicalPoint(40.0, 700.0)
private val betaEutectic = LogicalPoint(80.0, 700.0)
private val alphaLow = LogicalPoint(0.0, 0.0)
private val betaLow = LogicalPoint(100.0, 0.0)

private val liquidusLeft = QuadraticBoundary(aMelt, LogicalPoint(17.0, 860.0), eutectic)
private val liquidusRight = QuadraticBoundary(bMelt, LogicalPoint(70.0, 790.0), eutectic)
private val solidusLeft = QuadraticBoundary(aMelt, LogicalPoint(5.0, 840.0), alphaEutectic)
private val solidusRight = QuadraticBoundary(bMelt, LogicalPoint(91.0, 790.0), betaEutectic)
private val solvusLeft = QuadraticBoundary(alphaLow, LogicalPoint(2.0, 390.0), alphaEutectic)
private val solvusRight = QuadraticBoundary(betaLow, LogicalPoint(95.0, 400.0), betaEutectic)

private fun sampled(boundary: QuadraticBoundary): List<LogicalPoint> =
    sampleQuadratic(boundary.start, boundary.control, boundary.end)

val goldenEutecticPuzzle = PuzzleDefinition(
    id = "tie-line-eutectic-001",
    title = "Tie-Line",
    temperatureMinCelsius = 0.0,
    temperatureMaxCelsius = 1100.0,
    endMemberLeft = "A",
    endMemberRight = "B",
    phases = listOf(
        PhaseDefinition("L", "L", "Liquid"),
        PhaseDefinition("alpha", "α", "Alpha"),
        PhaseDefinition("beta", "β", "Beta"),
    ),
    boundaries = listOf(
        liquidusLeft,
        liquidusRight,
        solidusLeft,
        solidusRight,
        solvusLeft,
        solvusRight,
    ),
    invariants = listOf(InvariantLine(alphaEutectic, betaEutectic)),
    fields = listOf(
        FieldDefinition(
            id = "liquid",
            polygon = listOf(LogicalPoint(0.0, 1100.0), LogicalPoint(100.0, 1100.0), bMelt) +
                sampled(liquidusRight).drop(1) + sampled(liquidusLeft).reversed().drop(1),
            expectedAssemblage = listOf("L"),
        ),
        FieldDefinition(
            id = "liquid-alpha",
            polygon = sampled(liquidusLeft) + listOf(alphaEutectic) + sampled(solidusLeft).reversed().drop(1),
            expectedAssemblage = listOf("L", "alpha"),
        ),
        FieldDefinition(
            id = "liquid-beta",
            polygon = sampled(liquidusRight) + listOf(betaEutectic) + sampled(solidusRight).reversed().drop(1),
            expectedAssemblage = listOf("L", "beta"),
        ),
        FieldDefinition(
            id = "alpha",
            polygon = sampled(solidusLeft) + sampled(solvusLeft).reversed().drop(1),
            expectedAssemblage = listOf("alpha"),
        ),
        FieldDefinition(
            id = "beta",
            polygon = sampled(solidusRight) + sampled(solvusRight).reversed().drop(1),
            expectedAssemblage = listOf("beta"),
        ),
        FieldDefinition(
            id = "alpha-beta",
            polygon = listOf(alphaEutectic, betaEutectic) + sampled(solvusRight).reversed().drop(1) +
                listOf(alphaLow) + sampled(solvusLeft).drop(1),
            expectedAssemblage = listOf("alpha", "beta"),
        ),
    ),
)

