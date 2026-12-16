package com.hoangbinhan.violinsim.core

import kotlin.math.abs

/**
 * Step 2 of calibration: the player strokes along with clicks. The median gap between each click
 * and the nearest stroke onset is the player's audio/motion offset (it also absorbs sensor delay
 * and the audio output latency that the clock correction did not catch).
 */
object OffsetCalibrator {
    data class Result(val offsetMs: Float, val spreadMs: Float, val matched: Int) {
        val ok: Boolean get() = matched >= 6
    }

    /** All times in seconds on the same song clock. */
    fun compute(beats: List<Double>, onsets: List<Double>, maxGapSec: Double = 0.35): Result {
        val gaps = ArrayList<Double>()
        for (b in beats) {
            val nearest = onsets.minByOrNull { abs(it - b) } ?: continue
            if (abs(nearest - b) <= maxGapSec) gaps += nearest - b
        }
        if (gaps.isEmpty()) return Result(0f, 0f, 0)
        val sorted = gaps.sorted()
        val median = sorted[sorted.size / 2]
        val spread = sorted.map { abs(it - median) }.sorted()[sorted.size / 2]
        return Result(
            offsetMs = (median * 1000).toFloat().coerceIn(-250f, 250f),
            spreadMs = (spread * 1000).toFloat(),
            matched = gaps.size,
        )
    }
}
