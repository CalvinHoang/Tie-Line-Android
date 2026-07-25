package com.calvinhoang.tieline.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.calvinhoang.tieline.core.ConstructionState
import com.calvinhoang.tieline.core.FRAME
import com.calvinhoang.tieline.core.FieldLabelPlacement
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

// Board stroke tokens from src/app/styles.css (.board-frame, .geometry-line,
// .invariant-line) including the :root[data-theme="light"] overrides. Widths are
// dp because the source declares them in CSS pixels with non-scaling-stroke.
private val DarkFrameColor = Color(0xFF596068)
private val LightFrameColor = Color(0xFF5B4F3B)
private val DarkCurveColor = Color(0xFFDCE1E4)
private val LightCurveColor = Color(0xFF2B2318)

private data class LabelDraw(val layout: TextLayoutResult, val anchor: SvgPoint)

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
    val text = rememberTextMeasurer(cacheSize = 32)
    val pointById = remember(state.points) { state.points.associateBy { it.id } }
    val labels = remember(puzzle.diagramLabels) { puzzle.diagramLabels.associateBy { it.id } }
    val currentState by rememberUpdatedState(state)
    val currentViewportHandler by rememberUpdatedState(onViewportChange)
    val currentTapHandler by rememberUpdatedState(onFieldTap)
    val maximumScale = maximumViewportScale(puzzle.expectedFieldCount)
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val paper = MaterialTheme.colorScheme.surface
    val darkTheme = paper.luminance() < 0.5f
    val boardSurface = MaterialTheme.colorScheme.surfaceVariant
    val frameColor = if (darkTheme) DarkFrameColor else LightFrameColor
    val curveColor = if (darkTheme) DarkCurveColor else LightCurveColor
    val curveWidth = if (darkTheme) 2.25.dp else 2.dp
    val invariantWidth = if (darkTheme) 2.8.dp else 2.4.dp

    // Label placement runs a polygon-fitting grid search per field. Keyed like the
    // source's cache — field plus phase count, validated on polygon identity — so a
    // pan or pinch reuses the result instead of re-solving every frame.
    val placementCache = remember(puzzle.id) { mutableMapOf<String, Pair<List<LogicalPoint>, FieldLabelPlacement>>() }
    val phasePalette = if (darkTheme) DarkPhasePalette else LightPhasePalette
    val plusColor = if (darkTheme) Color(0xFFAAB2B8) else muted

    // Text measurement is hoisted out of the draw scope: layouts depend on the
    // labels and the theme, never on the viewport, so they survive every gesture
    // frame and are rebuilt only when a field's labels actually change.
    val labelDraws = remember(state.cells, labels, phasePalette, plusColor, ink, text) {
        state.cells.filter { it.phaseOrder.isNotEmpty() }.map { cell ->
            val key = "${cell.id}:${cell.phaseOrder.size}"
            val cached = placementCache[key]
            val placement = if (cached != null && cached.first === cell.polygon) {
                cached.second
            } else {
                fieldLabelPlacement(cell.polygon, cell.phaseOrder.size).also { placementCache[key] = cell.polygon to it }
            }
            val entries = cell.phaseOrder.mapNotNull { id -> labels[id]?.let { label -> label.symbol to label.colorPhaseId } }
            val value = buildAnnotatedString {
                entries.forEachIndexed { index, (symbol, colorPhaseId) ->
                    if (index > 0) withStyle(SpanStyle(color = plusColor)) { append(if (placement.orientation == "vertical") "\n+\n" else " + ") }
                    withStyle(SpanStyle(color = phasePalette[colorPhaseId] ?: ink)) { append(symbol) }
                }
            }
            LabelDraw(
                text.measure(value, TextStyle(accent, (16 * placement.scale).sp, fontWeight = FontWeight.SemiBold)),
                SvgPoint(placement.x, placement.y),
            )
        }
    }

    val axisDraws = remember(puzzle, muted, text) {
        val labelStyle = TextStyle(muted, 12.sp)
        val compositionStyle = TextStyle(muted, 11.sp)
        puzzle.intermediateCompositions.map { site ->
            LabelDraw(
                text.measure(site.label, compositionStyle),
                SvgPoint(logicalToSvg(LogicalPoint(site.compositionBPercent, 0.0)).x, FRAME.bottom + 26),
            )
        } + listOf(
            LabelDraw(text.measure(puzzle.endMemberLabels.left, labelStyle), SvgPoint(FRAME.left, FRAME.bottom + 26)),
            LabelDraw(text.measure(puzzle.endMemberLabels.right, labelStyle), SvgPoint(FRAME.right, FRAME.bottom + 26)),
        )
    }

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

        // .board-surface: the plot sits on its own plate, a step apart from the
        // sheet the shell paints.
        val plateTopLeft = board.screen(SvgPoint(FRAME.left, FRAME.top))
        val plateBottomRight = board.screen(SvgPoint(FRAME.right, FRAME.bottom))
        drawRect(
            boardSurface,
            topLeft = plateTopLeft,
            size = Size(plateBottomRight.x - plateTopLeft.x, plateBottomRight.y - plateTopLeft.y),
        )

        val frameBottomLeft = board.screen(SvgPoint(FRAME.left, FRAME.bottom))
        val frameTopRight = board.screen(SvgPoint(FRAME.right, FRAME.top))
        val frameWidth = 1.6.dp.toPx()
        drawLine(frameColor, plateTopLeft, frameBottomLeft, frameWidth)
        drawLine(frameColor, frameTopRight, plateBottomRight, frameWidth)
        drawLine(frameColor, frameBottomLeft, plateBottomRight, frameWidth)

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
                    curveColor,
                    style = Stroke(curveWidth.toPx(), cap = StrokeCap.Round),
                )
                is InvariantHorizontalGeometry -> drawLine(accent, board.screen(start), board.screen(end), invariantWidth.toPx())
            }
        }

        state.points.forEach { drawCircle(paper, 4.2f, board.screen(it.point)); drawCircle(ink, 3.0f, board.screen(it.point), style = Stroke(1.5f)) }

        labelDraws.forEach { draw ->
            val anchor = board.screen(draw.anchor)
            drawText(draw.layout, topLeft = anchor - Offset(draw.layout.size.width / 2f, draw.layout.size.height / 2f))
        }

        axisDraws.forEach { draw ->
            val anchor = board.screen(draw.anchor)
            drawText(draw.layout, topLeft = anchor - Offset(draw.layout.size.width / 2f, 0f))
        }
    }
}
