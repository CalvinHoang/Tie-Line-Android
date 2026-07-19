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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.InvariantHorizontalGeometry
import com.calvinhoang.tieline.core.LogicalPoint
import com.calvinhoang.tieline.core.PuzzleDefinition
import com.calvinhoang.tieline.core.QuadraticCurveGeometry
import com.calvinhoang.tieline.core.pointInPolygon
import com.calvinhoang.tieline.core.point

private data class PlotTransform(val origin: Offset, val size: Size, val minT: Double, val maxT: Double) {
    fun offset(point: LogicalPoint) = Offset(origin.x + (point.compositionBPercent / 100).toFloat() * size.width, origin.y + ((maxT - point.temperatureCelsius) / (maxT - minT)).toFloat() * size.height)
    fun logical(value: Offset) = LogicalPoint(((value.x - origin.x) / size.width * 100).toDouble(), maxT - ((value.y - origin.y) / size.height) * (maxT - minT))
}

@Composable
fun PhaseDiagram(puzzle: PuzzleDefinition, state: ConstructionState, onFieldTap: (String) -> Unit, modifier: Modifier = Modifier) {
    val text = rememberTextMeasurer(); val pointById = state.points.associateBy { it.id }; val labels = puzzle.diagramLabels.associateBy { it.id }
    Canvas(modifier.fillMaxWidth().aspectRatio(1.08f).semantics { contentDescription = "Phase diagram board" }.pointerInput(puzzle.id, state.viewport) {
        detectTapGestures { tap ->
            val plot = PlotTransform(Offset(size.width * .1f, size.height * .05f), Size(size.width * .84f, size.height * .8f), puzzle.temperatureMinCelsius, puzzle.temperatureMaxCelsius)
            val logical = plot.logical(tap); state.cells.firstOrNull { pointInPolygon(logical, it.polygon) }?.let { onFieldTap(it.id) }
        }
    }) {
        val plot = PlotTransform(Offset(size.width * .1f, size.height * .05f), Size(size.width * .84f, size.height * .8f), puzzle.temperatureMinCelsius, puzzle.temperatureMaxCelsius)
        val ink = Color(0xff292824); val accent = Color(0xffad472f); val stroke = Stroke(2.2f, cap = StrokeCap.Round)
        drawLine(ink, plot.origin, plot.origin + Offset(0f, plot.size.height), 2.4f); drawLine(ink, plot.origin + Offset(plot.size.width, 0f), plot.origin + Offset(plot.size.width, plot.size.height), 2.4f); drawLine(ink, plot.origin + Offset(0f, plot.size.height), plot.origin + Offset(plot.size.width, plot.size.height), 2.4f)
        state.geometry.forEach { geometry ->
            val start = pointById[geometry.startPointId]?.point ?: return@forEach; val end = pointById[geometry.endPointId]?.point ?: return@forEach
            when (geometry) {
                is QuadraticCurveGeometry -> drawPath(Path().apply { val a = plot.offset(start); val c = plot.offset(geometry.control); val b = plot.offset(end); moveTo(a.x, a.y); quadraticBezierTo(c.x, c.y, b.x, b.y) }, ink, style = stroke)
                is InvariantHorizontalGeometry -> drawLine(ink, plot.offset(start), plot.offset(end), 2.2f)
            }
        }
        state.points.forEach { drawCircle(ink, 2.8f, plot.offset(it.point)) }
        state.cells.filter { it.phaseOrder.isNotEmpty() }.forEach { cell ->
            val value = cell.phaseOrder.mapNotNull { labels[it]?.symbol }.joinToString(" + "); val measured = text.measure(value, TextStyle(accent, 16.sp)); val anchor = plot.offset(cell.labelPoint)
            drawText(measured, topLeft = anchor - Offset(measured.size.width / 2f, measured.size.height / 2f))
        }
        puzzle.intermediateCompositions.forEach { site ->
            val value = text.measure(site.label, TextStyle(ink, 11.sp)); drawText(value, topLeft = plot.offset(point(site.compositionBPercent, puzzle.temperatureMinCelsius)) + Offset(-value.size.width / 2f, 8f))
        }
        drawText(text, puzzle.endMemberLabels.left, plot.origin + Offset(-4f, plot.size.height + 8f), TextStyle(ink, 12.sp)); drawText(text, puzzle.endMemberLabels.right, plot.origin + Offset(plot.size.width - 8f, plot.size.height + 8f), TextStyle(ink, 12.sp))
    }
}
