package com.hoangbinhan.violinsim.game

import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.audio.SongClock
import com.hoangbinhan.violinsim.core.OffsetCalibrator
import com.hoangbinhan.violinsim.core.Songs
import com.hoangbinhan.violinsim.core.StrokeEvent
import com.hoangbinhan.violinsim.core.midiToHz
import java.util.concurrent.CopyOnWriteArrayList

/** Calibration step 2: stroke along with clicks; measures the player's timing offset. */
class OffsetSession(private val engine: BowEngine) {
    val song = Songs.calibrationClicks()
    private val onsets = CopyOnWriteArrayList<Double>()
    @Volatile var lastOnsetNs = 0L; private set
    val strokeCount: Int get() = onsets.size

    fun start() {
        onsets.clear()
        NativeAudio.nativeSetPitch(midiToHz(62))
        // Cue ticks on: the clicks are the song.
        SongClock.start(NativeAudio.startSong(song.soundEvents(cueTicks = true), delaySec = 0.8f))
        engine.strokeListener = BowEngine.StrokeListener { e, t ->
            if (e is StrokeEvent.Onset && !t.isNaN()) {
                onsets += t
                lastOnsetNs = System.nanoTime()
            }
        }
    }

    fun now(): Double = SongClock.songTimeNow()
    val isOver: Boolean get() = now() > song.lengthSec

    fun stop() {
        engine.strokeListener = null
        NativeAudio.nativeStopSong()
        SongClock.stop()
    }

    fun result(): OffsetCalibrator.Result =
        OffsetCalibrator.compute(song.notes.map { song.timeOf(it) }, onsets.toList())
}
