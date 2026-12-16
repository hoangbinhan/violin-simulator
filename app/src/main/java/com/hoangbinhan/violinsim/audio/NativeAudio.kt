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

    /** Schedules [events] (song time in seconds) and starts the song after [delaySec]. Returns song frame 0. */
    fun startSong(events: List<SoundEvent>, delaySec: Float): Long = nativeStartSong(
        FloatArray(events.size) { events[it].timeSec.toFloat() },
        IntArray(events.size) { events[it].kind.code },
        FloatArray(events.size) { events[it].freqHz },
        FloatArray(events.size) { events[it].durSec },
        FloatArray(events.size) { events[it].gain },
        delaySec,
    )

    /** Stream details for the on-screen readout. */
    data class StreamInfo(
        val api: String, val sharing: String, val performance: String,
        val burstFrames: Int, val bufferFrames: Int, val sampleRate: Int,
    ) {
        val burstMs: Double get() = burstFrames * 1000.0 / sampleRate
        val bufferMs: Double get() = bufferFrames * 1000.0 / sampleRate
    }

    fun streamInfo(): StreamInfo? {
        val p = nativeInfo().split('|')
        if (p.size < 6) return null
        return StreamInfo(p[0], p[1], p[2], p[3].toIntOrNull() ?: 0, p[4].toIntOrNull() ?: 0, p[5].toIntOrNull() ?: 48000)
    }
}
