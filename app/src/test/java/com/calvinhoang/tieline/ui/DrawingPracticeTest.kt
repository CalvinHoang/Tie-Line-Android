package com.calvinhoang.tieline.ui

import androidx.compose.ui.geometry.Offset
import com.calvinhoang.tieline.core.RealSystemCatalogue
import com.calvinhoang.tieline.core.generateSimpleRound
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class DrawingPracticeTest {
    companion object {
        @JvmStatic @BeforeClass fun installAssets() {
            val directory = File("src/main/assets/real-systems")
            RealSystemCatalogue.install { name -> File(directory, name).readText() }
        }
    }

    private val leadTin by lazy { practiceBoardFor(RealSystemCatalogue.system("pb-sn")) }

    private fun trace(target: PracticeTarget, reverse: Boolean = false): PracticeCurve {
        val samples = if (reverse) target.samples.reversed() else target.samples
        return fitPracticeStroke(samples.first(), samples.last(), samples)
    }

    @Test fun leadTinBoardFillsTheFrame() {
        // The window is 0-360 °C, so the eutectic sits mid-board rather than in the bottom third.
        assertEquals(2, leadTin.targets.size)
        val eutectic = leadTin.anchors.single { it.x > .3f && it.x < .9f }
        assertEquals(1 - 181.4f / 360f, eutectic.y, .01f)
        val lead = leadTin.anchors.single { it.x == 0f }
        assertTrue("Pb melting point sits near the top", lead.y < .12f)
        assertEquals("Pb", leadTin.leftLabel)
    }

    @Test fun tracingTheRealLiquidusPassesInEitherDirection() {
        leadTin.targets.forEach { target ->
            assertTrue(matchesPracticeCurve(trace(target), target, copying = true))
            assertTrue(matchesPracticeCurve(trace(target, reverse = true), target, copying = true))
        }
    }

    @Test fun aStraightChordNoLongerPassesCopyReference() {
        // The Pb-side liquidus bows away from its chord; a ruler line must not count as a copy.
        val target = leadTin.targets.maxBy { kotlin.math.abs(signedBow(it.samples)) }
        val straight = PracticeCurve(target.a, (target.a + target.b) * .5f, target.b)
        assertFalse(matchesPracticeCurve(straight, target, copying = true))
        val ruledInk = fitPracticeStroke(target.a, target.b, (0..40).map { target.a + (target.b - target.a) * (it / 40f) })
        assertFalse(matchesPracticeCurve(ruledInk, target, copying = true))
        // A slightly shaky hand that follows the real curve still passes.
        val shaky = target.samples.mapIndexed { i, p -> p + Offset(0f, if (i % 2 == 0) .006f else -.006f) }
        assertTrue(matchesPracticeCurve(fitPracticeStroke(target.a, target.b, shaky), target, copying = true))
        // The best single quadratic, as built with the bend handle, also passes.
        assertTrue(matchesPracticeCurve(trace(target).copy(trace = emptyList()), target, copying = true))
        // Solving from clues still accepts it as a liquidus with the right endpoints only if it bends correctly.
        val wrongBend = straight.copy(control = straight.control * 2f - trace(target).control)
        assertFalse(matchesPracticeCurve(wrongBend, target, copying = false))
        assertTrue(matchesPracticeCurve(trace(target), target, copying = false))
    }

    @Test fun endpointsMustMatch() {
        val (first, second) = leadTin.targets
        assertFalse(matchesPracticeCurve(trace(first), second, copying = false))
        assertFalse(matchesPracticeCurve(trace(first).copy(b = Offset(.2f, .55f)), first, copying = true))
    }

    @Test fun generatedRoundsStillWork() {
        val board = practiceBoardFor(generateSimpleRound(7u))
        assertEquals(2, board.targets.size)
        board.targets.forEach { assertTrue(matchesPracticeCurve(trace(it), it, copying = true)) }
    }

    @Test fun everyRealBoardOffersADrawableLiquidus() {
        RealSystemCatalogue.index().forEach { entry ->
            val board = practiceBoardFor(RealSystemCatalogue.system(entry.id))
            assertTrue("${entry.id} has a liquidus to draw", board.targets.isNotEmpty())
            board.targets.forEach { assertTrue("${entry.id} trace", matchesPracticeCurve(trace(it), it, copying = true)) }
        }
    }
}
