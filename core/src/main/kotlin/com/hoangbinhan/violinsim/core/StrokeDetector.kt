package com.hoangbinhan.violinsim.core

import kotlin.math.abs
import kotlin.math.exp

/** Events produced by [StrokeDetector]. Times are in the same clock as the input samples (ns). */
sealed class StrokeEvent {
    /** A new stroke just started. [timeNs] is interpolated to the exact threshold crossing. */
    data class Onset(val timeNs: Long, val dir: BowDir) : StrokeEvent()

    /** The current stroke ended. [peak] is the highest speed reached along the axis (always positive). */
    data class End(val timeNs: Long, val dir: BowDir, val peak: Float, val durationNs: Long) : StrokeEvent()
}

/**
 * Turns a stream of signed speeds along the bow axis into stroke onsets and ends.
 * Uses hysteresis (on/off thresholds) and a light low-pass to ignore hand tremor.
 * Not thread-safe: feed it from one thread.
 */
class StrokeDetector(
    var onThreshold: Float,
    var offThreshold: Float,
    private val smoothingTauSec: Float = 0.005f,
) {
    private var lastT = Long.MIN_VALUE
    private var smoothed = 0f
    private var active: BowDir? = null
    private var startT = 0L
    private var peak = 0f

    /** Latest smoothed speed (signed). */
    var speed: Float = 0f
        private set

    fun reset() {
        lastT = Long.MIN_VALUE
        smoothed = 0f
        speed = 0f
        active = null
        peak = 0f
    }

    /** Feeds one sample; returns 0, 1 or 2 events (an end followed by a new onset on a fast reversal). */
    fun feed(timeNs: Long, rawSpeed: Float): List<StrokeEvent> {
        if (lastT == Long.MIN_VALUE) {
            lastT = timeNs
            smoothed = rawSpeed
            speed = rawSpeed
            return emptyList()
        }
        val dt = ((timeNs - lastT).coerceAtLeast(0L)) / 1e9f
        val prevT = lastT
        val prev = smoothed
        val k = if (smoothingTauSec <= 0f) 1f else 1f - exp(-dt / smoothingTauSec)
        smoothed += (rawSpeed - smoothed) * k
        lastT = timeNs
        speed = smoothed
        val v = smoothed

        val out = ArrayList<StrokeEvent>(2)
        val cur = active
        if (cur != null) {
            val along = v * cur.sign
            if (along > peak) peak = along
            if (along < offThreshold) {
                out += StrokeEvent.End(timeNs, cur, peak, timeNs - startT)
                active = null
            }
        }
        if (active == null && abs(v) >= onThreshold) {
            val dir = BowDir.ofSign(v)
            // Interpolate the crossing time between the previous and the current sample.
            val prevAlong = prev * dir.sign
            val curAlong = v * dir.sign
            val frac = if (curAlong - prevAlong > 1e-6f)
                ((onThreshold - prevAlong) / (curAlong - prevAlong)).coerceIn(0f, 1f) else 1f
            val onset = prevT + ((timeNs - prevT) * frac).toLong()
            active = dir
            startT = onset
            peak = curAlong
            out += StrokeEvent.Onset(onset, dir)
        }
        return out
    }
}
