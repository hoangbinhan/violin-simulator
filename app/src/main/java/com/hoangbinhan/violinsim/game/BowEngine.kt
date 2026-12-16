package com.hoangbinhan.violinsim.game

import android.content.Context
import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.audio.SongClock
import com.hoangbinhan.violinsim.core.AxisCalibrator
import com.hoangbinhan.violinsim.core.BowProfile
import com.hoangbinhan.violinsim.core.StrokeDetector
import com.hoangbinhan.violinsim.core.StrokeEvent
import com.hoangbinhan.violinsim.core.Vec3
import com.hoangbinhan.violinsim.core.midiToHz
import com.hoangbinhan.violinsim.data.Prefs
import com.hoangbinhan.violinsim.input.MotionInput

/**
 * Wires the motion sensor to the synth. Runs the stroke detector on the sensor thread so a swing
 * reaches the audio engine without a hop through the UI thread.
 */
class BowEngine(context: Context) {
    fun interface StrokeListener {
        /** Sensor thread. [songTime] is NaN when no song is running. */
        fun onStroke(event: StrokeEvent, songTime: Double)
    }

    val prefs = Prefs(context)
    val motion = MotionInput(context)

    @Volatile var profile: BowProfile = prefs.loadProfile(motion.source) ?: BowProfile.default(motion.source)
        private set
    @Volatile var calibrated: Boolean = prefs.loadProfile(motion.source) != null
        private set

    private val detector = StrokeDetector(profile.onThreshold, profile.offThreshold)
    @Volatile var strokeListener: StrokeListener? = null
    @Volatile private var axisCal: AxisCalibrator? = null
    @Volatile private var axisCalCallback: ((Int) -> Unit)? = null

    /** Signed speed along the bow axis (positive = pull), for the live meter. */
    @Volatile var liveSpeed: Float = 0f; private set
    @Volatile var liveLevel: Float = 0f; private set
    @Volatile var audioOk: Boolean = false; private set
    /** Bumped on every pause; a running song checks it to know the audio was interrupted. */
    @Volatile var generation: Int = 0; private set

    init {
        motion.listener = MotionInput.Listener { t, v -> onSample(t, v) }
    }

    fun resume() {
        audioOk = NativeAudio.nativeStart()
        NativeAudio.nativeSetPitch(midiToHz(62))
        motion.start()
    }

    fun pause() {
        generation++
        motion.stop()
        NativeAudio.nativeSetBow(0f)
        NativeAudio.nativeStopSong()
        SongClock.stop()
        NativeAudio.nativeStop()
        detector.reset()
    }

    fun setProfile(p: BowProfile) {
        profile = p
        calibrated = true
        detector.onThreshold = p.onThreshold
        detector.offThreshold = p.offThreshold
        detector.reset()
        prefs.saveProfile(p)
    }

    /** Starts calibration step 1. [onStroke] gets the number of accepted strokes (sensor thread). */
    fun beginAxisCalibration(cal: AxisCalibrator, onStroke: (Int) -> Unit) {
        axisCalCallback = onStroke
        axisCal = cal
    }

    fun endAxisCalibration() {
        axisCal = null
        axisCalCallback = null
        NativeAudio.nativeSetBow(0f)
    }

    private fun onSample(monoNs: Long, v: Vec3) {
        if (SongClock.isRunning) SongClock.refresh()
        val cal = axisCal
        if (cal != null) {
            // Axis unknown yet: loudness follows the overall swing speed.
            val m = v.length()
            liveSpeed = m
            liveLevel = BowProfile.default(profile.source).bowLevel(m)
            NativeAudio.nativeSetBow(liveLevel)
            if (cal.feed(monoNs, v)) axisCalCallback?.invoke(cal.strokeCount)
            return
        }
        val p = profile
        val events = detector.feed(monoNs, v dot p.axis)
        liveSpeed = detector.speed
        liveLevel = p.bowLevel(detector.speed)
        NativeAudio.nativeSetBow(liveLevel)
        if (events.isNotEmpty()) {
            val l = strokeListener ?: return
            for (e in events) {
                val t = when (e) {
                    is StrokeEvent.Onset -> e.timeNs
                    is StrokeEvent.End -> e.timeNs
                }
                l.onStroke(e, SongClock.songTimeAt(t))
            }
        }
    }

    /** Numbers for the latency readout. */
    data class Readout(
        val outputLatencyMs: Double,
        val sensorRateHz: Float,
        val sensorDelayMs: Float,
        val motionToSoundMs: Double,
        val offsetMs: Float,
        val stream: NativeAudio.StreamInfo?,
        val usesTimestamps: Boolean,
    )

    fun readout(): Readout {
        val lat = NativeAudio.nativeLatencyMillis()
        val info = NativeAudio.streamInfo()
        // Sensor delivery + detector smoothing (~5 ms) + waiting for the next audio callback (half a
        // burst on average) + the stream's own output latency.
        val total = if (lat >= 0) motion.deliveryDelayMs + 5.0 + (info?.burstMs ?: 0.0) / 2 + lat else -1.0
        return Readout(lat, motion.rateHz, motion.deliveryDelayMs, total, profile.offsetMs, info, SongClock.usesTimestamps)
    }
}
