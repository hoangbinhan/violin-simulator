package com.hoangbinhan.violinsim.core

import kotlin.math.exp

/**
 * Fallback for phones without a gyroscope: turns acceleration into a rough, drift-limited
 * velocity vector with a leaky integrator. Worse than the gyroscope but enough for push/pull.
 *
 * @param includesGravity true for TYPE_ACCELEROMETER (gravity is removed with a slow low-pass),
 *                        false for TYPE_LINEAR_ACCELERATION.
 */
class AccelVelocityEstimator(
    private val includesGravity: Boolean,
    private val leakTauSec: Float = 0.35f,
    private val gravityTauSec: Float = 0.6f,
) {
    private var lastT = Long.MIN_VALUE
    private var gravity = Vec3.ZERO
    private var velocity = Vec3.ZERO

    fun reset() {
        lastT = Long.MIN_VALUE
        velocity = Vec3.ZERO
    }

    fun feed(timeNs: Long, a: Vec3): Vec3 {
        if (lastT == Long.MIN_VALUE) {
            lastT = timeNs
            gravity = if (includesGravity) a else Vec3.ZERO
            return velocity
        }
        val dt = ((timeNs - lastT).coerceIn(0L, 100_000_000L)) / 1e9f
        lastT = timeNs
        val lin = if (includesGravity) {
            gravity += (a - gravity) * (1f - exp(-dt / gravityTauSec))
            a - gravity
        } else a
        velocity = velocity * exp(-dt / leakTauSec) + lin * dt
        return velocity
    }
}
