package com.calvinhoang.tieline

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.calvinhoang.tieline.core.generateSimpleRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DrawingVisualTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun openBoard(task: String, tool: String): SemanticsNodeInteraction {
        compose.onNodeWithText("Drawing practice").performClick()
        compose.onNodeWithText(task).performClick()
        compose.onNodeWithText(tool).performClick()
        return compose.onNodeWithContentDescription("Eutectic drawing board").assertIsDisplayed()
    }

    private fun anchors(seed: UInt): Pair<Offset, Offset> {
        val points = generateSimpleRound(seed).solution.points.associate { point ->
            point.roleId to Offset(
                (point.point.compositionBPercent / 100).toFloat(),
                (1 - point.point.temperatureCelsius / 1100).toFloat(),
            )
        }
        return points.getValue("a-melt") to points.getValue("eutectic")
    }

    private fun Offset.pixel(width: Int, height: Int) = Offset(
        (x * width).coerceIn(1f, width - 1f),
        (y * height).coerceIn(1f, height - 1f),
    )

    @Test fun leadTinCanBeSolvedAndRestarted() {
        val board = openBoard("Solve from clues", "Place & bend")
        compose.onNodeWithText("Lead–tin reference").performClick()
        val eutectic = Offset(.6213f, 1f - 182.2f / 350f)
        for (melt in listOf(Offset(0f, 1f - 327.5f / 350f), Offset(1f, 1f - 231.9f / 350f))) {
            board.performTouchInput { click(melt.pixel(width, height)) }
            board.performTouchInput { click(eutectic.pixel(width, height)) }
        }
        compose.onNodeWithText("Check").performClick()
        compose.onNodeWithText("Both branches reconstructed.").assertIsDisplayed()
        compose.onNodeWithText("Restart").performClick()
        compose.onNodeWithText("0 drawn", substring = true).assertIsDisplayed()
    }
    @Test fun sketchShadesNewFieldAndUndoRestoresReferencePixels() {
        val board = openBoard("Copy reference", "Sketch")
        val before = board.captureToImage().asAndroidBitmap()
        val (start, end) = anchors(7u)
        board.performTouchInput { swipe(start.pixel(width, height), end.pixel(width, height)) }
        compose.onNodeWithText("1 drawn", substring = true).assertIsDisplayed()
        val drawn = board.captureToImage().asAndroidBitmap()
        // Probe well inside the triangle bounded by the stroke, frame and isotherm.
        val inside = Offset(end.x * .2f, start.y * .25f + end.y * .75f).pixel(drawn.width, drawn.height)
        val x = inside.x.toInt()
        val y = inside.y.toInt()
        assertFalse(before.getPixel(x, y) == drawn.getPixel(x, y))
        assertEquals(before.getPixel(before.width / 2, 2), drawn.getPixel(drawn.width / 2, 2))
        compose.onNodeWithText("Undo").performClick()
        assertTrue(before.sameAs(board.captureToImage().asAndroidBitmap()))
    }

    @Test fun bendingChangesExistingBranchAndUndoRestoresItsStraightShape() {
        val board = openBoard("Solve from clues", "Place & bend")
        val (start, end) = anchors(71u)
        board.performTouchInput { click(start.pixel(width, height)) }
        board.performTouchInput { click(end.pixel(width, height)) }
        val straight = board.captureToImage().asAndroidBitmap()
        val middle = (start + end) / 2f
        board.performTouchInput {
            swipe(middle.pixel(width, height), Offset(middle.x, middle.y - .1f).pixel(width, height))
        }
        compose.onNodeWithText("1 drawn", substring = true).assertIsDisplayed()
        assertFalse(straight.sameAs(board.captureToImage().asAndroidBitmap()))
        compose.onNodeWithText("Undo").performClick()
        assertTrue(straight.sameAs(board.captureToImage().asAndroidBitmap()))
    }
}
