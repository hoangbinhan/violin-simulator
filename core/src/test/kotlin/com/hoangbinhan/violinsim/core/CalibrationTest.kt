package com.hoangbinhan.violinsim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class CalibrationTest {
    private fun feedBowing(cal: AxisCalibrator, axis: Vec3, peak: Float, flip: Boolean = false, noise: Vec3 = Vec3.ZERO) {
        val rate = 400
        for (i in 0 until rate * 8) {
            val t = i.toDouble() / rate
            var s = (peak * sin(2 * PI * t / 1.2)).toFloat()
            if (flip) s = -s
            cal.feed(i * 2_500_000L, axis * s + noise * (s * 0.1f))
            if (cal.isComplete) break
        }
    }

    @Test
    fun findsAxisAndOrientsPullPositive() {
        val true_ = Vec3(0.2f, -0.9f, 0.3f).normalized()
        val cal = AxisCalibrator(MotionSource.GYRO)
        feedBowing(cal, true_, 5f, noise = Vec3(1f, 0f, 0f))
        val r = cal.result()
        assertNotNull(r)
        r!!
        assertTrue("axis ${r.profile.axis}", (r.profile.axis dot true_) > 0.98f)
        assertEquals(1f, r.consistency, 1e-6f)
        assertEquals(5f, r.profile.typicalPeak, 0.6f)
        assertTrue(r.ok)
    }

    @Test
    fun oppositeSwingsFlipTheAxis() {
        val true_ = Vec3(0f, 1f, 0f)
        val cal = AxisCalibrator(MotionSource.GYRO)
        feedBowing(cal, true_, 5f, flip = true)
        val r = cal.result()!!
        assertTrue((r.profile.axis dot true_) < -0.98f)
    }

    @Test
    fun offsetIsMedianGap() {
        val beats = (0 until 12).map { it * 0.6 }
        val onsets = beats.map { it + 0.07 } + listOf(5.0) // one random extra stroke
        val r = OffsetCalibrator.compute(beats, onsets)
        assertEquals(70f, r.offsetMs, 1f)
        assertTrue(r.ok)
        assertFalse(OffsetCalibrator.compute(beats, emptyList()).ok)
    }
}
