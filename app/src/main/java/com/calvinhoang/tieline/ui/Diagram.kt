package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.FRAME
import com.calvinhoang.tieline.core.InvariantHorizontalGeometry
import com.calvinhoang.tieline.core.LogicalPoint
import com.calvinhoang.tieline.core.PointerPosition
import com.calvinhoang.tieline.core.PuzzleDefinition
import com.calvinhoang.tieline.core.QuadraticCurveGeometry
import com.calvinhoang.tieline.core.SvgPoint
import com.calvinhoang.tieline.core.VIEWBOX
import com.calvinhoang.tieline.core.ViewportState
import com.calvinhoang.tieline.core.fieldLabelPlacement
import com.calvinhoang.tieline.core.logicalToSvg
import com.calvinhoang.tieline.core.maximumViewportScale
import com.calvinhoang.tieline.core.panViewport
import com.calvinhoang.tieline.core.pointInPolygon
import com.calvinhoang.tieline.core.svgToLogical
import com.calvinhoang.tieline.core.zoomViewportAt
import kotlin.math.roundToInt

// Phase family colors from src/app/styles.css (.phase-* rules). The light theme
// overrides only the four var()-backed families; the literal hex families are shared.
private val DarkPhasePalette = mapOf(
    "L" to Color(0xFF62D8D6), "L1" to Color(0xFF62D8D6), "L2" to Color(0xFF83BFF0),
    "alpha" to Color(0xFFEFD47D), "alpha1" to Color(0xFFEFD47D), "alpha2" to Color(0xFFF0A56E),
    "beta" to Color(0xFFD6A0E5), "gamma" to Color(0xFFFF9F73), "delta" to Color(0xFF9BCF82),
    "epsilon" to Color(0xFF75B8F0), "zeta" to Color(0xFFEE8DAC), "eta" to Color(0xFFD0A6FF),
    "theta" to Color(0xFFF2C66D), "kappa" to Color(0xFF66D1B8), "lambda" to Color(0xFFD98F6F),
    "betaPrime" to Color(0xFFB9A6F3),
)
private val LightPhasePalette = DarkPhasePalette + mapOf(
    "L" to Color(0xFF1E5B66), "L1" to Color(0xFF1E5B66),
    "alpha" to Color(0xFF7E5C10), "alpha1" to Color(0xFF7E5C10),
    "beta" to Color(0xFF66406E), "gamma" to Color(0xFF96421A),
)

private data class BoardTransform(
    val size: Size,
    val viewport: ViewportState,
) {
    private val translation = Offset(
        (viewport.translateX / VIEWBOX.width * size.width).toFloat(),
        (viewport.translateY / VIEWBOX.height * size.height).toFloat(),
    )

    fun base(point: SvgPoint): Offset = Offset(
        (point.x / VIEWBOX.width * size.width).toFloat(),
        (point.y / VIEWBOX.height * size.height).toFloat(),
    )

    fun screen(point: SvgPoint): Offset = base(point) * viewport.scale.toFloat() + translation

    fun screen(point: LogicalPoint): Offset = screen(logicalToSvg(point))

    fun logical(screen: Offset): LogicalPoint {
        val content = (screen - translation) / viewport.scale.toFloat()
        return svgToLogical(
            content.x / size.width * VIEWBOX.width,
            content.y / size.height * VIEWBOX.height,
        )
    }
}

@Composable
fun PhaseDiagram(
    puzzle: PuzzleDefinition,
    state: ConstructionState,
    onFieldTap: (String) -> Unit,
    onViewportChange: (ViewportState) -> Unit,
    modifier: Modifier = Modifier,
    interactionDisabled: Boolean = false,
) {
    val text = rememberTextMeasurer()
    val pointById = state.points.associateBy { it.id }
    val labels = puzzle.diagramLabels.associateBy { it.id }
    val currentState by rememberUpdatedState(state)
    val currentViewportHandler by rememberUpdatedState(onViewportChange)
    val currentTapHandler by rememberUpdatedState(onFieldTap)
    val maximumScale = maximumViewportScale(puzzle.expectedFieldCount)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface

    val accessibilitySummary = buildString {
        append("Phase diagram board. Zoom ")
        append((state.viewport.scale * 100).roundToInt())
        append(" percent. ")
        val labelled = state.cells.count { it.phaseOrder.isNotEmpty() }
        append("$labelled of ${state.cells.size} fields labelled.")
    }
    val selectedLabel = labels[state.activePhaseId]?.name ?: "selected phase"
    val fieldActions = if (interactionDisabled) emptyList() else state.cells.mapIndexed { index, cell ->
        CustomAccessibilityAction("Toggle $selectedLabel in field ${index + 1}") {
            currentTapHandler(cell.id)
            true
        }
    }

    val gestureModifier = if (interactionDisabled) Modifier else Modifier
        .pointerInput(puzzle.id) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val viewport = currentState.viewport
                val anchor = PointerPosition(
                    centroid.x / size.width.coerceAtLeast(1) * VIEWBOX.width,
                    centroid.y / size.height.coerceAtLeast(1) * VIEWBOX.height,
                )
                val zoomed = zoomViewportAt(viewport, viewport.scale * zoom, anchor, maximumScale)
                currentViewportHandler(
                    panViewport(
                        zoomed,
                        pan.x / size.width.coerceAtLeast(1) * VIEWBOX.width,
                        pan.y / size.height.coerceAtLeast(1) * VIEWBOX.height,
                        maximumScale,
                    ),
                )
            }
        }
        .pointerInput(puzzle.id) {
            detectTapGestures { tap ->
                val current = currentState
                val logical = BoardTransform(Size(size.width.toFloat(), size.height.toFloat()), current.viewport).logical(tap)
                current.cells.firstOrNull { pointInPolygon(logical, it.polygon) }?.let { currentTapHandler(it.id) }
            }
        }

    Canvas(
        modifier
            .fillMaxSize()
            .semantics(mergeDescendants = true) {
                role = Role.Image
                contentDescription = "Interactive phase diagram"
                stateDescription = accessibilitySummary
                customActions = fieldActions
            }
            .then(gestureModifier),
    ) {
        val board = BoardTransform(size, state.viewport)

        // Deterministic, low-contrast fibres are the native Canvas equivalent of
        // the source SVG paper-grain filter. They stay attached to the sheet.
        for (row in 0 until 22) {
            val y = (row * 47 % 1000) / 1000f * size.height
            val start = (row * 83 % 190) / 1000f * size.width
            drawLine(muted.copy(alpha = 0.035f), Offset(start, y), Offset(size.width, y + (row % 3 - 1) * 1.2f), 0.7f)
        }

        val frameTopLeft = board.screen(SvgPoint(FRAME.left, FRAME.top))
        val frameBottomLeft = board.screen(SvgPoint(FRAME.left, FRAME.bottom))
        val frameTopRight = board.screen(SvgPoint(FRAME.right, FRAME.top))
        val frameBottomRight = board.screen(SvgPoint(FRAME.right, FRAME.bottom))
        drawLine(ink, frameTopLeft, frameBottomLeft, 2.4f)
        drawLine(ink, frameTopRight, frameBottomRight, 2.4f)
        drawLine(ink, frameBottomLeft, frameBottomRight, 2.4f)

        state.geometry.forEach { geometry ->
            val start = pointById[geometry.startPointId]?.point ?: return@forEach
            val end = pointById[geometry.endPointId]?.point ?: return@forEach
            when (geometry) {
                is QuadraticCurveGeometry -> drawPath(
                    Path().apply {
                        val a = board.screen(start)
                        val c = board.screen(geometry.control)
                        val b = board.screen(end)
                        moveTo(a.x, a.y)
                        quadraticBezierTo(c.x, c.y, b.x, b.y)
                    },
                    ink,
                    style = Stroke(2.2f, cap = StrokeCap.Round),
                )
                is InvariantHorizontalGeometry -> drawLine(accent, board.screen(start), board.screen(end), 2.4f)
            }
        }

        state.points.forEach { drawCircle(paper, 4.2f, board.screen(it.point)); drawCircle(ink, 3.0f, board.screen(it.point), style = Stroke(1.5f)) }

        val darkTheme = paper.luminance() < 0.5f
        val phasePalette = if (darkTheme) DarkPhasePalette else LightPhasePalette
        val plusColor = if (darkTheme) Color(0xFFAAB2B8) else muted
        state.cells.filter { it.phaseOrder.isNotEmpty() }.forEach { cell ->
            val placement = fieldLabelPlacement(cell.polygon, cell.phaseOrder.size)
            val entries = cell.phaseOrder.mapNotNull { id -> labels[id]?.let { label -> Triple(id, label.symbol, label.colorPhaseId) } }
            val value = buildAnnotatedString {
                entries.forEachIndexed { index, (_, symbol, colorPhaseId) ->
                    if (index > 0) withStyle(SpanStyle(color = plusColor)) { append(if (placement.orientation == "vertical") "\n+\n" else " + ") }
                    withStyle(SpanStyle(color = phasePalette[colorPhaseId] ?: ink)) { append(symbol) }
                }
            }
            val measured = text.measure(
                value,
                TextStyle(accent, (16 * placement.scale).sp, fontWeight = FontWeight.SemiBold),
            )
            val anchor = board.screen(SvgPoint(placement.x, placement.y))
            drawText(measured, topLeft = anchor - Offset(measured.size.width / 2f, measured.size.height / 2f))
        }

        puzzle.intermediateCompositions.forEach { site ->
            val measured = text.measure(site.label, TextStyle(muted, 11.sp))
            val anchor = board.screen(SvgPoint(logicalToSvg(LogicalPoint(site.compositionBPercent, 0.0)).x, FRAME.bottom + 26))
            drawText(measured, topLeft = anchor - Offset(measured.size.width / 2f, 0f))
        }

        fun axisLabel(value: String, point: SvgPoint) {
            val measured = text.measure(value, TextStyle(muted, 12.sp))
            val anchor = board.screen(point)
            drawText(measured, topLeft = anchor - Offset(measured.size.width / 2f, 0f))
        }
        axisLabel(puzzle.endMemberLabels.left, SvgPoint(FRAME.left, FRAME.bottom + 26))
        axisLabel(puzzle.endMemberLabels.right, SvgPoint(FRAME.right, FRAME.bottom + 26))
    }
}
