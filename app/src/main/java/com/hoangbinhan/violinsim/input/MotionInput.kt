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

    val source: MotionSource = if (gyro != null) MotionSource.GYRO else MotionSource.ACCEL
    val sensorName: String = (gyro ?: linear ?: accel)?.name ?: "không có cảm biến"
    val available: Boolean get() = gyro != null || linear != null || accel != null

    private var thread: HandlerThread? = null
    private var estimator: AccelVelocityEstimator? = null
    @Volatile var listener: Listener? = null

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
        sm.registerListener(this, sensor, SensorManager.SENSOR_DELAY_FASTEST, handler)
    }

    fun stop() {
        sm.unregisterListener(this)
        thread?.quitSafely()
        thread = null
        estimator?.reset()
    }

    override fun onSensorChanged(e: SensorEvent) {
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

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
