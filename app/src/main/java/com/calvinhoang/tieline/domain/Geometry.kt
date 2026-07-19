package com.calvinhoang.tieline.domain

import kotlin.math.abs

private const val EPSILON = 1e-6

fun sampleQuadratic(
    start: LogicalPoint,
    control: LogicalPoint,
    end: LogicalPoint,
    segments: Int = 24,
): List<LogicalPoint> = (0..segments).map { index ->
    val t = index.toDouble() / segments
    val inverse = 1.0 - t
    LogicalPoint(
        compositionBPercent =
            inverse * inverse * start.compositionBPercent +
                2.0 * inverse * t * control.compositionBPercent +
                t * t * end.compositionBPercent,
        temperatureCelsius =
            inverse * inverse * start.temperatureCelsius +
                2.0 * inverse * t * control.temperatureCelsius +
                t * t * end.temperatureCelsius,
    )
}

fun pointInPolygon(point: LogicalPoint, polygon: List<LogicalPoint>): Boolean {
    var inside = false
    var previous = polygon.lastIndex
    for (index in polygon.indices) {
        val currentPoint = polygon[index]
        val previousPoint = polygon[previous]
        val crosses = (currentPoint.temperatureCelsius > point.temperatureCelsius) !=
            (previousPoint.temperatureCelsius > point.temperatureCelsius)
        if (crosses) {
            val denominator = previousPoint.temperatureCelsius - currentPoint.temperatureCelsius
            val safeDenominator = if (abs(denominator) < EPSILON) EPSILON else denominator
            val edgeX = (previousPoint.compositionBPercent - currentPoint.compositionBPercent) *
                (point.temperatureCelsius - currentPoint.temperatureCelsius) / safeDenominator +
                currentPoint.compositionBPercent
            if (point.compositionBPercent < edgeX) inside = !inside
        }
        previous = index
    }
    return inside
}

fun polygonCentroid(polygon: List<LogicalPoint>): LogicalPoint {
    var twiceArea = 0.0
    var x = 0.0
    var y = 0.0
    polygon.indices.forEach { index ->
        val current = polygon[index]
        val next = polygon[(index + 1) % polygon.size]
        val cross = current.compositionBPercent * next.temperatureCelsius -
            next.compositionBPercent * current.temperatureCelsius
        twiceArea += cross
        x += (current.compositionBPercent + next.compositionBPercent) * cross
        y += (current.temperatureCelsius + next.temperatureCelsius) * cross
    }
    if (abs(twiceArea) < EPSILON) return polygon.first()
    val centroid = LogicalPoint(x / (3.0 * twiceArea), y / (3.0 * twiceArea))
    if (pointInPolygon(centroid, polygon)) return centroid
    return LogicalPoint(
        polygon.map { it.compositionBPercent }.average(),
        polygon.map { it.temperatureCelsius }.average(),
    )
}

fun canonicalPhaseKey(phases: List<PhaseId>): String = phases.distinct().sorted().joinToString("|")

