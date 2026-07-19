package com.calvinhoang.tieline.core

import kotlin.math.hypot
import kotlin.math.round

data class SvgPoint(val x: Double, val y: Double)
data class ViewBox(val width: Double, val height: Double)
data class Frame(val left: Double, val top: Double, val right: Double, val bottom: Double)

val VIEWBOX = ViewBox(1000.0, 1000.0)
val FRAME = Frame(92.0, 64.0, 940.0, 800.0)

fun logicalToSvg(point: LogicalPoint): SvgPoint = SvgPoint(
    x = FRAME.left + (point.compositionBPercent / 100.0) * (FRAME.right - FRAME.left),
    y = FRAME.bottom - (point.temperatureCelsius / 1100.0) * (FRAME.bottom - FRAME.top),
)

fun svgToLogical(x: Double, y: Double): LogicalPoint = LogicalPoint(
    compositionBPercent = ((x - FRAME.left) / (FRAME.right - FRAME.left) * 100.0).coerceIn(0.0, 100.0),
    temperatureCelsius = ((FRAME.bottom - y) / (FRAME.bottom - FRAME.top) * 1100.0).coerceIn(0.0, 1100.0),
)

fun constrainPoint(raw: LogicalPoint, constraint: PlacementConstraint): LogicalPoint = when (constraint) {
    PlacementConstraint.LeftEdge -> raw.copy(compositionBPercent = 0.0)
    PlacementConstraint.RightEdge -> raw.copy(compositionBPercent = 100.0)
    PlacementConstraint.BottomEdge -> raw.copy(temperatureCelsius = 0.0)
    is PlacementConstraint.FixedTemperature -> raw.copy(temperatureCelsius = constraint.temperatureCelsius)
}

fun formatCoordinate(point: LogicalPoint): String =
    "${round(point.temperatureCelsius).toInt()}° · ${round(point.compositionBPercent).toInt()}%B"

fun roleById(roles: List<PointRoleDefinition>, roleId: String): PointRoleDefinition =
    requireNotNull(roles.find { it.id == roleId }) { "Unknown point role: $roleId" }

fun distance(a: LogicalPoint, b: LogicalPoint): Double =
    hypot(a.compositionBPercent - b.compositionBPercent, (a.temperatureCelsius - b.temperatureCelsius) / 11.0)

