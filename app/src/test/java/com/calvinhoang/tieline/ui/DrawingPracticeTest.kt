package com.calvinhoang.tieline.ui

import androidx.compose.ui.geometry.Offset
import com.calvinhoang.tieline.core.leadTinRound
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingPracticeTest {
    @Test fun reconstructLeadTinLiquidusFromBothMeltingPoints() {
        val solution = leadTinRound(1u).solution
        fun board(sn: Double, temp: Double) = Offset((sn / 100).toFloat(), (1 - temp / 350).toFloat())
        val eutectic = board(62.13, 182.2)
        val melts = listOf(board(0.0, 327.5), board(100.0, 231.9))
        val points = solution.points.associate { it.roleId to board(it.point.compositionBPercent, it.point.temperatureCelsius) }
        val targets = solution.curves.filter { it.semanticRole?.startsWith("liquidus") == true }.map {
            PracticeCurve(points.getValue(it.startRoleId), board(it.recommendedControl.compositionBPercent,
                it.recommendedControl.temperatureCelsius), points.getValue(it.endRoleId))
        }
        val strokes = melts.map { melt -> fitPracticeStroke(melt, eutectic,
            (0..40).map { step -> melt + (eutectic - melt) * (step / 40f) }) }
        assertTrue(targets.size == 2 && targets.all { goal -> strokes.any { matchesPracticeCurve(it, goal, false) } })
        assertFalse(matchesPracticeCurve(strokes.first(), targets.last(), false))
    }
    @Test fun accuratelyTracedBranchScoresInEitherDirection() {
        val target = PracticeCurve(Offset(0f, .1f), Offset(.25f, .19f), Offset(.5f, .55f))
        val samples = (0..40).map { target.at(it / 40f) }
        val forward = fitPracticeStroke(target.a, target.b, samples)
        val backward = fitPracticeStroke(target.b, target.a, samples.reversed())
        assertTrue(matchesPracticeCurve(forward, target, copying = true))
        assertTrue(matchesPracticeCurve(backward, target, copying = true))
    }

    @Test fun solvingAcceptsDifferentBendsButRequiresTheCorrectEndpoints() {
        val target = PracticeCurve(Offset(1f, .12f), Offset(.7f, .17f), Offset(.4f, .55f))
        assertTrue(matchesPracticeCurve(target.copy(control = Offset(.6f, .35f)), target, copying = false))
        assertFalse(matchesPracticeCurve(target.copy(b = Offset(.2f, .55f)), target, copying = false))
        assertFalse(matchesPracticeCurve(target.copy(control = Offset(.8f, .95f)), target, copying = false))
    }
}
