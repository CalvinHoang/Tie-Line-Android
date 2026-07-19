package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.domain.LogicalPoint
import com.calvinhoang.tieline.domain.PuzzleDefinition
import com.calvinhoang.tieline.domain.PhaseId
import com.calvinhoang.tieline.domain.pointInPolygon
import com.calvinhoang.tieline.domain.polygonCentroid

private data class PlotTransform(
    val origin: Offset,
    val size: Size,
    val minimumTemperature: Double,
    val maximumTemperature: Double,
) {
    fun toOffset(point: LogicalPoint): Offset = Offset(
        x = origin.x + (point.compositionBPercent / 100.0).toFloat() * size.width,
        y = origin.y + ((maximumTemperature - point.temperatureCelsius) /
            (maximumTemperature - minimumTemperature)).toFloat() * size.height,
    )

    fun toLogical(offset: Offset): LogicalPoint = LogicalPoint(
        compositionBPercent = ((offset.x - origin.x) / size.width * 100f).toDouble(),
        temperatureCelsius = maximumTemperature -
            ((offset.y - origin.y) / size.height).toDouble() * (maximumTemperature - minimumTemperature),
    )
}

@Composable
fun PhaseDiagram(
    puzzle: PuzzleDefinition,
    labels: Map<String, List<PhaseId>>,
    onFieldTap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val phaseById = puzzle.phases.associateBy { it.id }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1.08f)
            .pointerInput(puzzle.id) {
                detectTapGestures { tap ->
                    val transform = PlotTransform(
                        origin = Offset(size.width * 0.12f, size.height * 0.06f),
                        size = Size(size.width * 0.82f, size.height * 0.78f),
                        minimumTemperature = puzzle.temperatureMinCelsius,
                        maximumTemperature = puzzle.temperatureMaxCelsius,
                    )
                    val logical = transform.toLogical(tap)
                    puzzle.fields.firstOrNull { pointInPolygon(logical, it.polygon) }?.let { onFieldTap(it.id) }
                }
            },
    ) {
        val transform = PlotTransform(
            origin = Offset(size.width * 0.12f, size.height * 0.06f),
            size = Size(size.width * 0.82f, size.height * 0.78f),
            minimumTemperature = puzzle.temperatureMinCelsius,
            maximumTemperature = puzzle.temperatureMaxCelsius,
        )
        val ink = Color(0xFF282725)
        val accent = Color(0xFFB64A2E)
        val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round)

        drawLine(ink, transform.origin, transform.origin + Offset(0f, transform.size.height), 2.4f)
        drawLine(
            ink,
            transform.origin + Offset(transform.size.width, 0f),
            transform.origin + Offset(transform.size.width, transform.size.height),
            2.4f,
        )
        drawLine(
            ink,
            transform.origin + Offset(0f, transform.size.height),
            transform.origin + Offset(transform.size.width, transform.size.height),
            2.4f,
        )

        puzzle.boundaries.forEach { boundary ->
            val path = Path().apply {
                moveTo(transform.toOffset(boundary.start).x, transform.toOffset(boundary.start).y)
                quadraticBezierTo(
                    transform.toOffset(boundary.control).x,
                    transform.toOffset(boundary.control).y,
                    transform.toOffset(boundary.end).x,
                    transform.toOffset(boundary.end).y,
                )
            }
            drawPath(path, ink, style = stroke)
        }
        puzzle.invariants.forEach { invariant ->
            drawLine(ink, transform.toOffset(invariant.start), transform.toOffset(invariant.end), 2.2f)
        }

        labels.forEach { (fieldId, phaseIds) ->
            if (phaseIds.isEmpty()) return@forEach
            val field = puzzle.fields.firstOrNull { it.id == fieldId } ?: return@forEach
            val center = transform.toOffset(polygonCentroid(field.polygon))
            val label = phaseIds.mapNotNull { phaseById[it]?.symbol }.joinToString(" + ")
            val measured = textMeasurer.measure(label, TextStyle(color = accent, fontSize = 16.sp))
            drawText(measured, topLeft = center - Offset(measured.size.width / 2f, measured.size.height / 2f))
        }

        drawAxisLabel(puzzle.endMemberLeft, transform.origin + Offset(-2f, transform.size.height + 12f), textMeasurer, ink)
        drawAxisLabel(puzzle.endMemberRight, transform.origin + Offset(transform.size.width - 8f, transform.size.height + 12f), textMeasurer, ink)
        drawAxisLabel("Temperature", Offset(4f, transform.origin.y + transform.size.height / 2f), textMeasurer, ink)
        drawAxisLabel("Composition →", transform.origin + Offset(transform.size.width / 2f - 48f, transform.size.height + 36f), textMeasurer, ink)
    }
}

private fun DrawScope.drawAxisLabel(
    text: String,
    topLeft: Offset,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    color: Color,
) {
    drawText(textMeasurer, text, topLeft, style = TextStyle(color = color, fontSize = 12.sp))
}
