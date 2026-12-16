package com.hoangbinhan.violinsim.input

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import com.hoangbinhan.violinsim.core.AccelVelocityEstimator
import com.hoangbinhan.violinsim.core.MotionSource
import com.hoangbinhan.violinsim.core.Vec3

/**
 * Reads the gyroscope (or, on phones without one, the accelerometer) at the fastest rate on a
 * dedicated high-priority thread and hands motion vectors to [onSample] on that same thread.
 * Times passed on are System.nanoTime based so they line up with the audio clock.
 */
class MotionInput(context: Context) : SensorEventListener {
    fun interface Listener {
        fun onSample(monoNs: Long, motion: Vec3)
    }

    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val gyro: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
    private val linear: Sensor? = sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    // Tilt (which string): fused orientation first, then the gravity sensor, then a smoothed
    // accelerometer (spec 007).
    private val gameRotation: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    private val gravitySensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GRAVITY)
    private val tiltSensor: Sensor? = gameRotation ?: gravitySensor ?: accel
    val tiltName: String = when (tiltSensor) {
        null -> "không có"
        gameRotation -> "xoay tổng hợp (${tiltSensor?.name})"
        gravitySensor -> "trọng lực (${tiltSensor?.name})"
        else -> "gia tốc, làm mượt (${tiltSensor?.name})"
    }
    val tiltAvailable: Boolean get() = tiltSensor != null

    val source: MotionSource = if (gyro != null) MotionSource.GYRO else MotionSource.ACCEL
    val sensorName: String = (gyro ?: linear ?: accel)?.name ?: "không có cảm biến"
    val available: Boolean get() = gyro != null || linear != null || accel != null

    private var thread: HandlerThread? = null
    private var estimator: AccelVelocityEstimator? = null
    @Volatile var listener: Listener? = null
    /** Gets the "up" direction in phone coordinates (unit vector), on the motion thread. */
    @Volatile var gravityListener: ((Vec3) -> Unit)? = null
    private var bowSensor: Sensor? = null
    private val rotMatrix = FloatArray(9)
    private var smoothedAccel: Vec3? = null
    private var lastAccelNs = 0L
    @Volatile var tiltRateHz: Float = 0f; private set
    private var tiltCount = 0
    private var tiltWindowStart = 0L

    // Live stats for the readout.
    @Volatile var rateHz: Float = 0f; private set
    /** Average time from the sensor's own timestamp to our code receiving the event, ms. */
    @Volatile var deliveryDelayMs: Float = 0f; private set
    private var countWindowStart = 0L
    private var count = 0

    fun start() {
        if (thread != null || !available) return
        val t = HandlerThread("motion", Process.THREAD_PRIORITY_URGENT_AUDIO).also { it.start() }
        thread = t
        val handler = Handler(t.looper)
        val sensor = when (source) {
            MotionSource.GYRO -> gyro!!
            MotionSource.ACCEL -> {
                estimator = AccelVelocityEstimator(includesGravity = linear == null)
                linear ?: accel!!
            }
        }
        bowSensor = sensor
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST, handler)
        val tilt = tiltSensor
        if (tilt != null && tilt != sensor) sm.registerListener(this, tilt, 10_000, handler)
    }

    fun stop() {
        sm.unregisterListener(this)
        thread?.quitSafely()
        thread = null
        estimator?.reset()
        smoothedAccel = null
    }

    override fun onSensorChanged(e: SensorEvent) {
        if (e.sensor == tiltSensor) onTilt(e)
        if (e.sensor != bowSensor) return
        val nowMono = System.nanoTime()
        val nowElapsed = SystemClock.elapsedRealtimeNanos()
        // SensorEvent.timestamp uses the elapsedRealtime base on modern devices.
        var delay = nowElapsed - e.timestamp
        val mono = if (delay in 0..500_000_000L) nowMono - delay else {
            delay = 0; nowMono
        }
        deliveryDelayMs += (delay / 1e6f - deliveryDelayMs) * 0.05f

        count++
        if (countWindowStart == 0L) countWindowStart = nowMono
        val win = nowMono - countWindowStart
        if (win >= 1_000_000_000L) {
            rateHz = count * 1e9f / win
            count = 0
            countWindowStart = nowMono
        }

        val v = Vec3(e.values[0], e.values[1], e.values[2])
        val motion = estimator?.feed(mono, v) ?: v
        listener?.onSample(mono, motion)
    }

    private fun onTilt(e: SensorEvent) {
        val now = System.nanoTime()
        tiltCount++
        if (tiltWindowStart == 0L) tiltWindowStart = now
        if (now - tiltWindowStart >= 1_000_000_000L) {
            tiltRateHz = tiltCount * 1e9f / (now - tiltWindowStart)
            tiltCount = 0
            tiltWindowStart = now
        }
        val up: Vec3 = when (e.sensor.type) {
            Sensor.TYPE_GAME_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotMatrix, e.values)
                // World "up" (z) seen from the phone: the third row of the rotation matrix.
                Vec3(rotMatrix[6], rotMatrix[7], rotMatrix[8])
            }
            Sensor.TYPE_GRAVITY -> Vec3(e.values[0], e.values[1], e.values[2])
            else -> {
                // Accelerometer fallback: low-pass (~0.15 s) to keep mostly gravity.
                val v = Vec3(e.values[0], e.values[1], e.values[2])
                val prev = smoothedAccel
                val dt = if (lastAccelNs == 0L) 0.01f else ((e.timestamp - lastAccelNs) / 1e9f).coerceIn(0.001f, 0.1f)
                lastAccelNs = e.timestamp
                val k = dt / (0.15f + dt)
                val s = if (prev == null) v else prev + (v - prev) * k
                smoothedAccel = s
                s
            }
        }
        if (up.length() < 1e-3f) return
        gravityListener?.invoke(up.normalized())
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
