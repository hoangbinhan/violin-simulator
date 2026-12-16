package com.hoangbinhan.violinsim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class StrokeDetectorTest {
    private val rateHz = 400
    private val stepNs = 1_000_000_000L / rateHz

    /** Sine-shaped bowing: positive half = pull, negative half = push. */
    private fun bowing(periodSec: Double, peak: Float, seconds: Double): List<Pair<Long, Float>> =
        (0 until (seconds * rateHz).toInt()).map { i ->
            val t = i.toDouble() / rateHz
            i * stepNs to (peak * sin(2 * PI * t / periodSec)).toFloat()
        }

    @Test
    fun alternatingStrokesAreDetectedInOrder() {
        val d = StrokeDetector(onThreshold = 1.4f, offThreshold = 0.7f)
        val onsets = bowing(1.0, 4f, 4.0).flatMap { (t, v) -> d.feed(t, v) }
            .filterIsInstance<StrokeEvent.Onset>()
        assertEquals(8, onsets.size)
        onsets.forEachIndexed { i, o -> assertEquals(if (i % 2 == 0) BowDir.PULL else BowDir.PUSH, o.dir) }
        // Pull starts where 4*sin(2πt) crosses 1.4 → t ≈ 0.0569 s (plus a few ms of smoothing).
        val firstMs = onsets[0].timeNs / 1e6
        assertTrue("first onset at $firstMs ms", firstMs in 55.0..70.0)
    }

    @Test
    fun tremorBelowThresholdIsIgnored() {
        val d = StrokeDetector(onThreshold = 1.4f, offThreshold = 0.7f)
        val events = bowing(0.2, 0.6f, 3.0).flatMap { (t, v) -> d.feed(t, v) }
        assertTrue(events.isEmpty())
    }

    @Test
    fun endReportsPeak() {
        val d = StrokeDetector(onThreshold = 1.4f, offThreshold = 0.7f)
        val ends = bowing(1.0, 4f, 1.0).flatMap { (t, v) -> d.feed(t, v) }
            .filterIsInstance<StrokeEvent.End>()
        assertTrue(ends.isNotEmpty())
        assertEquals(4f, ends[0].peak, 0.15f)
        assertEquals(BowDir.PULL, ends[0].dir)
    }
}
