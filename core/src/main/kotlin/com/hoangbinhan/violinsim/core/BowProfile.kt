package com.hoangbinhan.violinsim.core

/** Which sensor drives the bow. */
enum class MotionSource { GYRO, ACCEL }

/**
 * Everything learned about one player during calibration.
 *
 * @param axis unit vector in device coordinates; motion projected on it is positive for a pull (kéo).
 * @param typicalPeak median peak speed of the player's strokes along [axis] (rad/s for gyro, m/s for accel).
 * @param offsetMs how late (ms) the detected stroke onset lands compared with the beat the player hears.
 *                 Subtracted before judging.
 */
data class BowProfile(
    val source: MotionSource,
    val axis: Vec3,
    val typicalPeak: Float,
    val offsetMs: Float = 0f,
) {
    /** Onset threshold: a stroke starts when speed along the axis passes this. */
    val onThreshold: Float get() = typicalPeak * 0.35f
    /** Stroke ends when speed falls under this. */
    val offThreshold: Float get() = typicalPeak * 0.18f

    /** Maps a signed speed along the axis to a bow loudness 0..1.4 for the synth. */
    fun bowLevel(speed: Float): Float {
        val dead = typicalPeak * 0.12f
        val a = kotlin.math.abs(speed)
        if (a <= dead) return 0f
        return ((a - dead) / (typicalPeak - dead)).coerceIn(0f, 1.4f)
    }

    companion object {
        /** Used before calibration: a phone held upright, swinging around its long axis. */
        fun default(source: MotionSource) = when (source) {
            MotionSource.GYRO -> BowProfile(source, Vec3(0f, -1f, 0f), typicalPeak = 4f)
            MotionSource.ACCEL -> BowProfile(source, Vec3(1f, 0f, 0f), typicalPeak = 0.8f)
        }

        /** Absolute thresholds for the uncalibrated magnitude-based segmentation. */
        fun magnitudeOn(source: MotionSource) = if (source == MotionSource.GYRO) 1.2f else 0.30f
        fun magnitudeOff(source: MotionSource) = if (source == MotionSource.GYRO) 0.6f else 0.15f
    }
}
