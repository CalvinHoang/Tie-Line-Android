package com.calvinhoang.tieline.core

val goldenPuzzle = PuzzleDefinition(
    schemaVersion = "tie-line-mvp-3",
    id = "tie-line-eutectic-001",
    title = "Tie-Line",
    compositionMinPercentB = 0.0,
    compositionMaxPercentB = 100.0,
    temperatureMinCelsius = 0.0,
    temperatureMaxCelsius = 1100.0,
    endMemberLabels = EndMemberLabels("A", "B"),
    intermediateCompositions = emptyList(),
    phases = listOf(
        PhaseDefinition("L", "L", "Liquid", "liquid", true),
        PhaseDefinition("alpha", "α", "Alpha", "terminal-solid", true),
        PhaseDefinition("beta", "β", "Beta", "terminal-solid", true),
    ),
    diagramLabels = listOf(
        DiagramLabelDefinition("L", "L", "Liquid", listOf("L"), "global-phase", "L"),
        DiagramLabelDefinition("alpha", "α", "Alpha", listOf("alpha"), "global-phase", "alpha"),
        DiagramLabelDefinition("beta", "β", "Beta", listOf("beta"), "global-phase", "beta"),
    ),
    pointRoles = listOf(
        PointRoleDefinition("a-melt", "Aₘ", "A 1000°", PlacementConstraint.LeftEdge, true),
        PointRoleDefinition("b-melt", "Bₘ", "B 850°", PlacementConstraint.RightEdge, true),
        PointRoleDefinition("alpha-eut", "αE", "α@E 10%B", PlacementConstraint.FixedTemperature(700.0), true),
        PointRoleDefinition("eutectic", "E", "E 700° · 40%B", PlacementConstraint.FixedTemperature(700.0), true),
        PointRoleDefinition("beta-eut", "βE", "β@E 80%B", PlacementConstraint.FixedTemperature(700.0), true),
        PointRoleDefinition("alpha-low", "α0", "α@0 0%B", PlacementConstraint.BottomEdge, true),
        PointRoleDefinition("beta-low", "β0", "β@0 100%B", PlacementConstraint.BottomEdge, true),
    ),
    instructions = emptyList(),
    permittedTools = listOf("point", "curve", "horizontal", "label", "select", "erase"),
    requiredCurves = listOf(
        RequiredCurveSpec("a-melt", "eutectic", "liquidus-left", "liquidus"),
        RequiredCurveSpec("b-melt", "eutectic", "liquidus-right", "liquidus"),
        RequiredCurveSpec("a-melt", "alpha-eut", "solidus-left", "solidus"),
        RequiredCurveSpec("b-melt", "beta-eut", "solidus-right", "solidus"),
        RequiredCurveSpec("alpha-low", "alpha-eut", "solvus-left", "solvus"),
        RequiredCurveSpec("beta-low", "beta-eut", "solvus-right", "solvus"),
    ),
    requiredInvariants = listOf(RequiredInvariantSpec("alpha-eut", "beta-eut", listOf("eutectic"), listOf("L", "alpha", "beta"), "eutectic")),
    expectedFieldCount = 6,
    expectedFields = listOf(
        ExpectedFieldSpec("liquid", listOf("L"), witnessPoint = LogicalPoint(50.0, 900.0)),
        ExpectedFieldSpec("alpha", listOf("alpha"), witnessPoint = LogicalPoint(2.0, 500.0)),
        ExpectedFieldSpec("beta", listOf("beta"), witnessPoint = LogicalPoint(96.0, 425.0)),
        ExpectedFieldSpec("liquid-alpha", listOf("L", "alpha"), witnessPoint = LogicalPoint(12.0, 850.0)),
        ExpectedFieldSpec("liquid-beta", listOf("L", "beta"), witnessPoint = LogicalPoint(78.0, 775.0)),
        ExpectedFieldSpec("alpha-beta", listOf("alpha", "beta"), witnessPoint = LogicalPoint(50.0, 350.0)),
    ),
    allowExtraGeometryOnSubmit = false,
)

val goldenSolution = HiddenSolution(
    puzzleId = goldenPuzzle.id,
    points = listOf(
        HiddenPointSolution("a-melt", LogicalPoint(0.0, 1000.0)), HiddenPointSolution("b-melt", LogicalPoint(100.0, 850.0)),
        HiddenPointSolution("alpha-eut", LogicalPoint(10.0, 700.0)), HiddenPointSolution("eutectic", LogicalPoint(40.0, 700.0)),
        HiddenPointSolution("beta-eut", LogicalPoint(80.0, 700.0)), HiddenPointSolution("alpha-low", LogicalPoint(0.0, 0.0)),
        HiddenPointSolution("beta-low", LogicalPoint(100.0, 0.0)),
    ),
    curves = listOf(
        SolutionCurve("a-melt", "eutectic", LogicalPoint(17.0, 860.0)), SolutionCurve("b-melt", "eutectic", LogicalPoint(70.0, 790.0)),
        SolutionCurve("a-melt", "alpha-eut", LogicalPoint(5.0, 840.0)), SolutionCurve("b-melt", "beta-eut", LogicalPoint(91.0, 790.0)),
        SolutionCurve("alpha-low", "alpha-eut", LogicalPoint(2.0, 390.0)), SolutionCurve("beta-low", "beta-eut", LogicalPoint(95.0, 400.0)),
    ),
    invariants = listOf(HiddenInvariantSolution("alpha-eut", "beta-eut", listOf("eutectic"), 700.0, listOf("L", "alpha", "beta"), "eutectic")),
    expectedFields = goldenPuzzle.expectedFields,
)

