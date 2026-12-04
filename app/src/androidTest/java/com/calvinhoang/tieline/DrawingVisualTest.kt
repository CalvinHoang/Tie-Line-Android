package com.calvinhoang.tieline

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.calvinhoang.tieline.core.RealSystemCatalogue
import com.calvinhoang.tieline.core.generateSimpleRound
import com.calvinhoang.tieline.ui.PracticeTarget
import com.calvinhoang.tieline.ui.practiceBoardFor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DrawingVisualTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun openBoard(source: String, task: String, tool: String): SemanticsNodeInteraction {
        compose.onNodeWithText("Drawing practice").performClick()
        compose.onNodeWithText(source).performClick()
        compose.onNodeWithText(task).performClick()
        compose.onNodeWithText(tool).performClick()
        return compose.onNodeWithContentDescription("Liquidus drawing board").assertIsDisplayed()
    }

    /** Unit board coordinates to pixels, matching the board's 30 dp plot inset. */
    private fun TouchInjectionScope.pixel(p: Offset): Offset {
        val inset = 30.dp.toPx()
        return Offset(inset + p.x * (width - 2 * inset), inset + p.y * (height - 2 * inset))
    }

    private fun TouchInjectionScope.trace(target: PracticeTarget) {
        val samples = target.samples
        swipe(curve = { time ->
            val position = time / 900f * (samples.size - 1)
            val index = position.toInt().coerceAtMost(samples.size - 2)
            val fraction = (position - index).coerceIn(0f, 1f)
            pixel(samples[index] + (samples[index + 1] - samples[index]) * fraction)
        }, durationMillis = 900)
    }

    private val leadTin get() = practiceBoardFor(RealSystemCatalogue.system("pb-sn"))

    @Test fun tracingRealLeadTinLiquidusPassesAndRestartClears() {
        val board = openBoard("Pb–Sn", "Copy reference", "Sketch")
        leadTin.targets.forEach { target -> board.performTouchInput { trace(target) } }
        compose.onNodeWithText("Check").performClick()
        compose.onNodeWithText("All 2 branches reconstructed.").assertIsDisplayed()
        compose.onNodeWithText("Restart").performClick()
        compose.onNodeWithText("0 drawn", substring = true).assertIsDisplayed()
    }

    @Test fun aRuledStraightLineFailsCopyReference() {
        val board = openBoard("Pb–Sn", "Copy reference", "Sketch")
        val target = leadTin.targets.first { it.a.x == 0f || it.b.x == 0f }
        board.performTouchInput { swipe(pixel(target.a), pixel(target.b), durationMillis = 600) }
        compose.onNodeWithText("1 drawn", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Check").performClick()
        compose.onNodeWithText("0 of 2 match", substring = true).assertIsDisplayed()
    }

    @Test fun strokeStartingOnTheLeadDotIsKept() {
        // The Pb melting point sits on the left edge; its stroke must not be lost to the back gesture.
        val board = openBoard("Pb–Sn", "Copy reference", "Sketch")
        val target = leadTin.targets.first { it.a.x == 0f || it.b.x == 0f }
        board.performTouchInput { trace(if (target.a.x == 0f) target else target.copy(a = target.b, b = target.a, samples = target.samples.reversed())) }
        compose.onNodeWithText("1 drawn", substring = true).assertIsDisplayed()
    }

    @Test fun bendingChangesExistingBranchAndUndoRestoresItsStraightShape() {
        val board = openBoard("Generated", "Solve from clues", "Place & bend")
        val generated = practiceBoardFor(generateSimpleRound(71u))
        val target = generated.targets.first()
        board.performTouchInput { click(pixel(target.a)) }
        board.performTouchInput { click(pixel(target.b)) }
        val straight = board.captureToImage().asAndroidBitmap()
        val middle = (target.a + target.b) / 2f
        board.performTouchInput { swipe(pixel(middle), pixel(Offset(middle.x, middle.y - .1f))) }
        compose.onNodeWithText("1 drawn", substring = true).assertIsDisplayed()
        assertFalse(straight.sameAs(board.captureToImage().asAndroidBitmap()))
        compose.onNodeWithText("Undo").performClick()
        assertTrue(straight.sameAs(board.captureToImage().asAndroidBitmap()))
    }
}
