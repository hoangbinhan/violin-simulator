package com.hoangbinhan.violinsim.core

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Step 1 of calibration: the player makes [expected] strokes (pull, push, pull, ...) in their own
 * tempo. Strokes are cut by the magnitude of the motion vector; afterwards the dominant axis is
 * found by principal-component analysis and oriented so that pulls are positive.
 */
class AxisCalibrator(
    val source: MotionSource,
    val expected: List<BowDir> = List(8) { if (it % 2 == 0) BowDir.PULL else BowDir.PUSH },
    private val minStrokeNs: Long = 50_000_000L,
) {
    data class Result(
        val profile: BowProfile,
        /** Share of strokes whose direction matched the prompt, 0..1. */
        val consistency: Float,
        /** Share of motion energy on the main axis, 0..1 (1 = perfectly straight swings). */
        val axisShare: Float,
    ) {
        val ok: Boolean get() = consistency >= 0.75f && axisShare >= 0.5f
    }

    private val on = BowProfile.magnitudeOn(source)
    private val off = BowProfile.magnitudeOff(source)
    private val strokes = ArrayList<List<Vec3>>()
    private var current: ArrayList<Vec3>? = null
    private var currentStart = 0L
    private var currentPeak = 0f

    /** Number of accepted strokes so far. */
    val strokeCount: Int get() = strokes.size
    val isComplete: Boolean get() = strokes.size >= expected.size
    /** The prompt to show now. */
    val nextExpected: BowDir? get() = expected.getOrNull(strokes.size)

    fun reset() {
        strokes.clear()
        current = null
    }

    /** Returns true when a stroke was just accepted. */
    fun feed(timeNs: Long, v: Vec3): Boolean {
        if (isComplete) return false
        val m = v.length()
        val cur = current
        if (cur == null) {
            if (m >= on) {
                current = arrayListOf(v)
                currentStart = timeNs
                currentPeak = m
            }
            return false
        }
        if (m < off || reversed(cur, v)) {
            current = null
            if (timeNs - currentStart >= minStrokeNs && currentPeak >= on) {
                strokes += cur
                return true
            }
            return false
        }
        cur += v
        if (m > currentPeak) currentPeak = m
        return false
    }

    // A reversal can be fast enough that the magnitude never drops below `off`.
    private fun reversed(cur: List<Vec3>, v: Vec3): Boolean {
        val ref = cur.maxByOrNull { it.length() } ?: return false
        return (ref dot v) < 0f && v.length() >= on
    }

    fun result(): Result? {
        if (!isComplete) return null
        // Covariance (uncentered: we want the axis through zero).
        val c = Array(3) { DoubleArray(3) }
        for (s in strokes) for (v in s) {
            val a = doubleArrayOf(v.x.toDouble(), v.y.toDouble(), v.z.toDouble())
            for (i in 0..2) for (j in 0..2) c[i][j] += a[i] * a[j]
        }
        val trace = c[0][0] + c[1][1] + c[2][2]
        if (trace <= 0.0) return null
        var e = doubleArrayOf(1.0, 0.7, 0.3)
        var lambda = 0.0
        repeat(64) {
            val n = DoubleArray(3) { i -> c[i][0] * e[0] + c[i][1] * e[1] + c[i][2] * e[2] }
            val len = sqrt(n[0] * n[0] + n[1] * n[1] + n[2] * n[2])
            if (len < 1e-12) return null
            lambda = len
            e = DoubleArray(3) { n[it] / len }
        }
        var axis = Vec3(e[0].toFloat(), e[1].toFloat(), e[2].toFloat()).normalized()
        val signs = strokes.map { s -> if (s.sumOf { (it dot axis).toDouble() } >= 0.0) 1 else -1 }
        var vote = signs.zip(expected).sumOf { (s, d) -> s * d.sign }
        if (vote < 0) {
            axis = -axis
            vote = -vote
        }
        val peaks = strokes.map { s -> s.maxOf { abs(it dot axis) } }.sorted()
        val median = peaks[peaks.size / 2]
        return Result(
            profile = BowProfile(source, axis, typicalPeak = median),
            consistency = vote.toFloat() / strokes.size,
            axisShare = (lambda / trace).toFloat().coerceIn(0f, 1f),
        )
    }
}
