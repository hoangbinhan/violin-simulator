package com.hoangbinhan.violinsim.audio

import com.hoangbinhan.violinsim.core.SoundEvent

/** Thin JNI wrapper around the Oboe engine in app/src/main/cpp. */
object NativeAudio {
    init {
        System.loadLibrary("violinaudio")
    }

    external fun nativeStart(): Boolean
    external fun nativeStop()
    external fun nativeSetBow(level: Float)
    external fun nativeSetPitch(hz: Float)
    external fun nativeSqueak()
    external fun nativeFx(type: Int)
    external fun nativeStartSong(
        times: FloatArray, kinds: IntArray, freqs: FloatArray, durs: FloatArray, gains: FloatArray, delaySec: Float,
    ): Long
    external fun nativeStopSong()
    external fun nativeGetTimestamp(out: LongArray): Boolean
    external fun nativeFramesRendered(): Long
    external fun nativeSampleRate(): Int
    external fun nativeLatencyMillis(): Double
    external fun nativeInfo(): String
    external fun nativeRestartCount(): Int

    /**
     * Schedules [events] and starts them after [delaySec]. Event times are song seconds; [fromSec] is
     * the song time that plays first (0 for a fresh start, earlier than the pause point when resuming).
     * Returns the stream frame of song time 0 (may lie in the past when resuming).
     */
    fun startSong(events: List<SoundEvent>, delaySec: Float, fromSec: Double = 0.0): Long {
        val first = nativeStartSong(
            FloatArray(events.size) { (events[it].timeSec - fromSec).toFloat() },
            IntArray(events.size) { events[it].kind.code },
            FloatArray(events.size) { events[it].freqHz },
            FloatArray(events.size) { events[it].durSec },
            FloatArray(events.size) { events[it].gain },
            delaySec,
        )
        return first - Math.round(fromSec * nativeSampleRate())
    }

    /** Comic stage sounds, synthesized in Synth.h (codes match FxType there). */
    enum class Fx(val code: Int) { SCREECH(1), STRING_SNAP(2), APPLAUSE(3), THROW(4), SAD_HORN(5), BRAVO(6) }

    fun fx(f: Fx) = nativeFx(f.code)

    /** Stream details for the on-screen readout. */
    data class StreamInfo(
        val api: String, val sharing: String, val performance: String,
        val burstFrames: Int, val bufferFrames: Int, val sampleRate: Int,
        /** Glitches (underruns) since the stream opened; each one makes the tuner add a burst. */
        val xRuns: Int, val deviceId: Int,
    ) {
        val burstMs: Double get() = burstFrames * 1000.0 / sampleRate
        val bufferMs: Double get() = bufferFrames * 1000.0 / sampleRate
    }

    fun streamInfo(): StreamInfo? {
        val p = nativeInfo().split('|')
        if (p.size < 6) return null
        return StreamInfo(
            p[0], p[1], p[2], p[3].toIntOrNull() ?: 0, p[4].toIntOrNull() ?: 0, p[5].toIntOrNull() ?: 48000,
            p.getOrNull(6)?.toIntOrNull() ?: 0, p.getOrNull(7)?.toIntOrNull() ?: 0,
        )
    }
}
