package com.calvinhoang.tieline.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private const val EPSILON = 1e-6

fun sameLogicalPoint(a: LogicalPoint, b: LogicalPoint): Boolean =
    abs(a.compositionBPercent - b.compositionBPercent) < EPSILON &&
        abs(a.temperatureCelsius - b.temperatureCelsius) < EPSILON

fun sampleQuadratic(start: LogicalPoint, control: LogicalPoint, end: LogicalPoint, segments: Int = 24): List<LogicalPoint> =
    (0..segments).map { index ->
        val t = index.toDouble() / segments
        val inverse = 1.0 - t
        LogicalPoint(
            inverse * inverse * start.compositionBPercent + 2 * inverse * t * control.compositionBPercent + t * t * end.compositionBPercent,
            inverse * inverse * start.temperatureCelsius + 2 * inverse * t * control.temperatureCelsius + t * t * end.temperatureCelsius,
        )
    }

fun geometryPolyline(geometry: PlayerGeometry, points: List<PlayerPoint>): List<LogicalPoint> {
    val start = points.find { it.id == geometry.startPointId }?.point ?: return emptyList()
    val end = points.find { it.id == geometry.endPointId }?.point ?: return emptyList()
    return when (geometry) {
        is QuadraticCurveGeometry -> sampleQuadratic(start, geometry.control, end)
        is InvariantHorizontalGeometry -> (listOf(start) + geometry.interiorPointIds.mapNotNull { id -> points.find { it.id == id }?.point } + end)
            .sortedBy { it.compositionBPercent }
    }
}

private fun orientation(a: LogicalPoint, b: LogicalPoint, c: LogicalPoint): Double =
    (b.compositionBPercent - a.compositionBPercent) * (c.temperatureCelsius - a.temperatureCelsius) -
        (b.temperatureCelsius - a.temperatureCelsius) * (c.compositionBPercent - a.compositionBPercent)

private fun onSegment(a: LogicalPoint, b: LogicalPoint, point: LogicalPoint): Boolean =
    point.compositionBPercent <= max(a.compositionBPercent, b.compositionBPercent) + EPSILON &&
        point.compositionBPercent >= min(a.compositionBPercent, b.compositionBPercent) - EPSILON &&
        point.temperatureCelsius <= max(a.temperatureCelsius, b.temperatureCelsius) + EPSILON &&
        point.temperatureCelsius >= min(a.temperatureCelsius, b.temperatureCelsius) - EPSILON

fun segmentsIntersect(a: LogicalPoint, b: LogicalPoint, c: LogicalPoint, d: LogicalPoint): Boolean {
    val o1 = orientation(a, b, c)
    val o2 = orientation(a, b, d)
    val o3 = orientation(c, d, a)
    val o4 = orientation(c, d, b)
    if (((o1 > EPSILON && o2 < -EPSILON) || (o1 < -EPSILON && o2 > EPSILON)) &&
        ((o3 > EPSILON && o4 < -EPSILON) || (o3 < -EPSILON && o4 > EPSILON))) return true
    if (abs(o1) <= EPSILON && onSegment(a, b, c)) return true
    if (abs(o2) <= EPSILON && onSegment(a, b, d)) return true
    if (abs(o3) <= EPSILON && onSegment(c, d, a)) return true
    if (abs(o4) <= EPSILON && onSegment(c, d, b)) return true
    return false
}

fun hasIllegalIntersection(candidate: PlayerGeometry, existingGeometry: List<PlayerGeometry>, points: List<PlayerPoint>): Boolean {
    val candidateLine = geometryPolyline(candidate, points)
    existingGeometry.forEach { geometry ->
        val existingLine = geometryPolyline(geometry, points)
        for (i in 0 until candidateLine.lastIndex) for (j in 0 until existingLine.lastIndex) {
            if (!segmentsIntersect(candidateLine[i], candidateLine[i + 1], existingLine[j], existingLine[j + 1])) continue
            val declared = listOf(candidateLine[i], candidateLine[i + 1]).any { point ->
                listOf(existingLine[j], existingLine[j + 1]).any { other ->
                    sameLogicalPoint(point, other) && points.any { sameLogicalPoint(it.point, point) }
                }
            }
            if (!declared) return true
        }
    }
    return false
}

fun pointInPolygon(point: LogicalPoint, polygon: List<LogicalPoint>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    polygon.indices.forEach { i ->
        val xi = polygon[i].compositionBPercent
        val yi = polygon[i].temperatureCelsius
        val xj = polygon[j].compositionBPercent
        val yj = polygon[j].temperatureCelsius
        val denominator = if (abs(yj - yi) < EPSILON) EPSILON else yj - yi
        val intersects = ((yi > point.temperatureCelsius) != (yj > point.temperatureCelsius)) &&
            point.compositionBPercent < ((xj - xi) * (point.temperatureCelsius - yi)) / denominator + xi
        if (intersects) inside = !inside
        j = i
    }
    return inside
}

fun polygonArea(polygon: List<LogicalPoint>): Double = polygon.indices.sumOf { index ->
    val point = polygon[index]
    val next = polygon[(index + 1) % polygon.size]
    point.compositionBPercent * next.temperatureCelsius - next.compositionBPercent * point.temperatureCelsius
} / 2.0

fun polygonLabelPoint(polygon: List<LogicalPoint>): LogicalPoint {
    val signedArea = polygonArea(polygon)
    var x = 0.0
    var y = 0.0
    polygon.indices.forEach { index ->
        val current = polygon[index]
        val next = polygon[(index + 1) % polygon.size]
        val cross = current.compositionBPercent * next.temperatureCelsius - next.compositionBPercent * current.temperatureCelsius
        x += (current.compositionBPercent + next.compositionBPercent) * cross
        y += (current.temperatureCelsius + next.temperatureCelsius) * cross
    }
    if (abs(signedArea) < EPSILON) return polygon.first()
    val centroid = LogicalPoint(x / (6 * signedArea), y / (6 * signedArea))
    if (pointInPolygon(centroid, polygon)) return centroid
    return LogicalPoint(polygon.map { it.compositionBPercent }.average(), polygon.map { it.temperatureCelsius }.average())
}

fun unorderedPairKey(a: String, b: String): String = listOf(a, b).sorted().joinToString("|")
fun canonicalPhaseKey(phases: List<String>): String = phases.distinct().sorted().joinToString("|")

