package com.hoangbinhan.violinsim.audio

/**
 * Maps a monotonic time (System.nanoTime base) to "song time": the position in the song that the
 * player hears out of the speaker at that moment. Uses the stream's presentation timestamps, so the
 * audio output latency is already accounted for. Thread-safe.
 */
object SongClock {
    private class Anchor(val frame: Long, val nanos: Long, val fromTimestamp: Boolean)

    @Volatile private var anchor: Anchor? = null
    @Volatile private var lastRefreshNs = 0L
    @Volatile var songStartFrame: Long = Long.MIN_VALUE
        private set
    @Volatile var sampleRate: Int = 48000
        private set

    /** True when the stream reports real presentation timestamps (AAudio usually does). */
    val usesTimestamps: Boolean get() = anchor?.fromTimestamp == true

    fun start(songStart: Long) {
        sampleRate = NativeAudio.nativeSampleRate()
        songStartFrame = songStart
        refresh(force = true)
    }

    fun stop() {
        songStartFrame = Long.MIN_VALUE
    }

    val isRunning: Boolean get() = songStartFrame != Long.MIN_VALUE

    /** Cheap to call often; really queries the stream at most every 20 ms. */
    fun refresh(force: Boolean = false) {
        val now = System.nanoTime()
        if (!force && now - lastRefreshNs < 20_000_000L) return
        lastRefreshNs = now
        val out = LongArray(2)
        val prev = anchor
        anchor = if (NativeAudio.nativeGetTimestamp(out) && out[1] > 0) {
            Anchor(out[0], out[1], true)
        } else if (prev != null && prev.fromTimestamp && now - prev.nanos < 2_000_000_000L) {
            // One failed query (common right after a start or a route change): the last real
            // timestamp still maps frames to time correctly, so keep it rather than switch clocks.
            prev
        } else {
            // Fallback: frames written minus the estimated output latency.
            val lat = NativeAudio.nativeLatencyMillis().coerceAtLeast(0.0)
            val frames = NativeAudio.nativeFramesRendered() - (lat * sampleRate / 1000.0).toLong()
            Anchor(frames, now, false)
        }
    }

    /** Song seconds heard at monotonic time [monoNs]; NaN when no song runs. */
    fun songTimeAt(monoNs: Long): Double {
        val start = songStartFrame
        val a = anchor ?: return Double.NaN
        if (start == Long.MIN_VALUE) return Double.NaN
        val frame = a.frame + (monoNs - a.nanos) * sampleRate / 1e9
        return (frame - start) / sampleRate
    }

    /** Asks the stream right now whether it reports presentation timestamps (for the readout). */
    fun probeTimestamps(): Boolean {
        val out = LongArray(2)
        return NativeAudio.nativeGetTimestamp(out) && out[1] > 0
    }

    fun songTimeNow(): Double {
        refresh()
        return songTimeAt(System.nanoTime())
    }
}
