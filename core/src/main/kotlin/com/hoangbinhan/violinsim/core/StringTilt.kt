package com.hoangbinhan.violinsim.core

import kotlin.math.atan2
import kotlin.math.round

/**
 * Turns the phone's tilt into a position between the G string (0) and the E string (1) (spec 007).
 *
 * Gravity directions are "up" unit vectors in phone coordinates. Calibration gives the gravity
 * direction with the phone held at the G string ([gG]) and at the E string. The tilt axis is the
 * axis that turns one into the other, made perpendicular to the bow axis: a push/pull swing is a
 * rotation about the bow axis, so it barely moves the angle measured about a perpendicular axis.
 */
class StringTilt private constructor(
    private val p0: Vec3,
    private val e0: Vec3,
    /** Angle from G to E about the tilt axis, radians (> 0). */
    val spanRad: Float,
) {
    /** Signed angle of [g] about the tilt axis, measured from the G position, radians. */
    fun angleRad(g: Vec3): Float = atan2(g dot e0, g dot p0)

    /** 0 at G, 1 at E; may go outside 0..1 when tilted past the ends. */
    fun position(g: Vec3): Float = angleRad(g) / spanRad

    val spanDeg: Float get() = Math.toDegrees(spanRad.toDouble()).toFloat()

    sealed class Result {
        data class Ok(val tilt: StringTilt) : Result()
        /** The two positions are too close together. */
        data class TooSmall(val spanDeg: Float) : Result()
        /** The phone was tilted about the bow axis, so bowing would change strings. */
        object AlongBowAxis : Result()
    }

    companion object {
        const val MIN_SPAN_DEG = 24f

        fun create(gravityAtG: Vec3, gravityAtE: Vec3, bowAxis: Vec3): Result {
            val gG = gravityAtG.normalized()
            val gE = gravityAtE.normalized()
            val a = bowAxis.normalized()
            val raw = gG cross gE
            if (raw.length() < 0.05f) return Result.TooSmall(rawAngleDeg(gG, gE))
            val n = raw.normalized()
            val perp = n - a * (n dot a)
            if (perp.length() < 0.5f) return Result.AlongBowAxis
            val axis = perp.normalized()
            val p0 = (gG - axis * (gG dot axis)).normalized()
            val e0 = axis cross p0
            val span = atan2(gE dot e0, gE dot p0)
            val spanDeg = Math.toDegrees(span.toDouble()).toFloat()
            if (spanDeg < MIN_SPAN_DEG) return Result.TooSmall(spanDeg.coerceAtLeast(0f))
            val tilt = StringTilt(p0, e0, span)
            // Direct check: would a normal push/pull swing (about the bow axis) move the position
            // by more than [MAX_SWING_SHIFT] at either end or in the middle? Then bowing would
            // change strings, so the player must tilt another way.
            val mid = rotate(gG, axis, span / 2)
            for (g in listOf(gG, mid, gE)) {
                val base = tilt.position(g)
                for (deg in listOf(-SWING_TEST_DEG, SWING_TEST_DEG)) {
                    val swung = rotate(g, a, Math.toRadians(deg.toDouble()).toFloat())
                    if (kotlin.math.abs(tilt.position(swung) - base) > MAX_SWING_SHIFT) return Result.AlongBowAxis
                }
            }
            return Result.Ok(tilt)
        }

        /** A swing this big (degrees, each way) must not change the string. */
        const val SWING_TEST_DEG = 30f
        /** Largest position change allowed for that swing (zones are 1/3 wide, borders at 1/6). */
        const val MAX_SWING_SHIFT = 0.12f

        /** Rotates [v] about the unit vector [k] by [rad] (Rodrigues' formula). */
        fun rotate(v: Vec3, k: Vec3, rad: Float): Vec3 {
            val c = kotlin.math.cos(rad)
            val s = kotlin.math.sin(rad)
            return v * c + (k cross v) * s + k * ((k dot v) * (1 - c))
        }

        private fun rawAngleDeg(a: Vec3, b: Vec3): Float =
            Math.toDegrees(atan2((a cross b).length(), a dot b).toDouble()).toFloat()
    }
}

/**
 * Picks one of [count] strings from a tilt position (0 = first string, 1 = last), with equal zones
 * and [hysteresis] (fraction of the whole range) so a string does not flicker at a border.
 */
class StringSelector(val count: Int = 4, private val hysteresis: Float = 0.05f) {
    private val step = 1f / (count - 1)

    /** Current string index, -1 before the first sample. */
    var zone: Int = -1; private set

    /** Closest string without hysteresis. */
    fun nearest(pos: Float): Int = round(pos / step).toInt().coerceIn(0, count - 1)

    fun feed(pos: Float): Int {
        if (pos.isNaN()) return zone
        if (zone < 0) {
            zone = nearest(pos)
            return zone
        }
        val lo = (zone - 0.5f) * step - hysteresis
        val hi = (zone + 0.5f) * step + hysteresis
        if (pos < lo || pos > hi) zone = nearest(pos)
        return zone
    }

    fun reset() { zone = -1 }
}
