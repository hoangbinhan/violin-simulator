package com.hoangbinhan.violinsim.game

import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.audio.SongClock
import com.hoangbinhan.violinsim.core.Grade
import com.hoangbinhan.violinsim.core.Judge
import com.hoangbinhan.violinsim.core.JudgeResult
import com.hoangbinhan.violinsim.core.MissReason
import com.hoangbinhan.violinsim.core.Note
import com.hoangbinhan.violinsim.core.Song
import com.hoangbinhan.violinsim.core.StrokeEvent

/** Last judgement, for the flash and the big text on screen. */
data class Feedback(val grade: Grade, val reason: MissReason, val errorMs: Float, val atNs: Long)

/** One play of a song. */
class GameSession(private val engine: BowEngine, val song: Song) {
    val judge = Judge(song)
    @Volatile var feedback: Feedback? = null; private set
    @Volatile private var hitNote: Note? = null
    @Volatile var started = false; private set
    private val offsetSec: Double get() = engine.profile.offsetMs / 1000.0

    fun start() {
        val events = song.soundEvents(cueTicks = engine.prefs.cueTicks)
        NativeAudio.nativeSetPitch(song.notes.first().freqHz)
        val start = NativeAudio.startSong(events, delaySec = 0.8f)
        SongClock.start(start)
        engine.strokeListener = BowEngine.StrokeListener { e, t -> onStroke(e, t) }
        started = true
    }

    fun stop() {
        engine.strokeListener = null
        NativeAudio.nativeStopSong()
        SongClock.stop()
    }

    /** Song time heard now (seconds), corrected for the player's offset. */
    fun now(): Double = SongClock.songTimeNow()

    /** UI thread, every frame. Returns true when the song is over. */
    fun frame(): Boolean {
        val t = now()
        if (t.isNaN()) return false
        judge.update(t - offsetSec)
        return t > song.lengthSec
    }

    private fun onStroke(e: StrokeEvent, songTime: Double) {
        if (songTime.isNaN()) return
        when (e) {
            is StrokeEvent.Onset -> {
                when (val r = judge.onStroke(songTime - offsetSec, e.dir)) {
                    is JudgeResult.Hit -> {
                        NativeAudio.nativeSetPitch(r.note.freqHz)
                        if (r.grade == Grade.MISS) NativeAudio.nativeSqueak()
                        hitNote = if (r.grade == Grade.MISS) null else r.note
                        feedback = Feedback(r.grade, r.reason, r.errorMs, System.nanoTime())
                    }
                    JudgeResult.Stray -> hitNote = null
                }
            }
            is StrokeEvent.End -> {
                hitNote?.let { judge.onStrokeEnd(it, e.peak / engine.profile.typicalPeak) }
                hitNote = null
            }
        }
    }
}
