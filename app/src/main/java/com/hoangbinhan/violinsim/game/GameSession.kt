package com.hoangbinhan.violinsim.game

import com.hoangbinhan.violinsim.audio.NativeAudio
import com.hoangbinhan.violinsim.audio.SongClock
import com.hoangbinhan.violinsim.core.Grade
import com.hoangbinhan.violinsim.core.Judge
import com.hoangbinhan.violinsim.core.JudgeEvent
import com.hoangbinhan.violinsim.core.JudgeResult
import com.hoangbinhan.violinsim.core.MissReason
import com.hoangbinhan.violinsim.core.Note
import com.hoangbinhan.violinsim.core.OffsetLearner
import com.hoangbinhan.violinsim.core.Song
import com.hoangbinhan.violinsim.core.StrokeEvent
import com.hoangbinhan.violinsim.data.Prefs

/** Last judgement, for the flash and the big text on screen. */
data class Feedback(val grade: Grade, val reason: MissReason, val errorMs: Float, val atNs: Long)

/**
 * One play of a song. Judging is silent and has no stage effects: the only sound is the violin
 * the player bows plus the accompaniment (spec 006).
 */
class GameSession(private val engine: BowEngine, val song: Song) {
    enum class State { READY, PLAYING, PAUSED, FAILED, FINISHED }

    /** Tilt picks the string and wrong strings are judged (spec 007). Fixed for this play. */
    val strings: Boolean = engine.stringsActive
    val judge = Judge(song, failEnabled = engine.prefs.audienceCanLeave, checkStrings = strings)
    @Volatile var feedback: Feedback? = null; private set
    @Volatile private var hitNote: Note? = null
    @Volatile var state = State.READY; private set
    /** When the audience walked out (System.nanoTime), to time the overlay before the results. */
    @Volatile var failedAtNs = 0L; private set
    /** Song time where play stopped for a pause. */
    @Volatile private var pausedAt = 0.0
    /** Last song time seen by [frame]; used when the audio stopped before [pause] could read it. */
    @Volatile private var lastSongTime = 0.0

    /** Set after the song when the offset was nudged from how the player hit (old ms, new ms). */
    var learnedOffset: Pair<Float, Float>? = null; private set

    private val offsetSec: Double get() = engine.profile.offsetMs / 1000.0

    init {
        judge.listener = { e -> onJudgeEvent(e) }
    }

    fun start() {
        val events = song.soundEvents(cueTicks = engine.prefs.cueTicks)
        play(song.notes.first())
        SongClock.start(NativeAudio.startSong(events, delaySec = 0.8f))
        engine.strokeListener = BowEngine.StrokeListener { e, t -> onStroke(e, t) }
        state = State.PLAYING
    }

    /** Stops the music where it is; [resume] picks up from the same spot after a 3-beat count-in. */
    fun pause() {
        if (state != State.PLAYING) return
        val t = SongClock.songTimeNow()
        pausedAt = (if (t.isNaN()) lastSongTime else t).coerceAtLeast(0.0)
        engine.strokeListener = null
        hitNote = null
        NativeAudio.nativeStopSong()
        SongClock.stop()
        state = State.PAUSED
    }

    fun resume() {
        if (state != State.PAUSED) return
        val from = pausedAt.coerceAtLeast(song.timeOfBeat(0.0))
        pausedAt = from  // the count-in on screen counts down to here
        val countIn = 3
        val events = song.resumeEvents(from, cueTicks = engine.prefs.cueTicks, countIn = countIn)
        val firstSec = from - countIn * song.secPerBeat
        song.notes.firstOrNull { song.timeOf(it) >= from }?.let { play(it) }
        SongClock.start(NativeAudio.startSong(events, delaySec = 0.3f, fromSec = firstSec))
        engine.strokeListener = BowEngine.StrokeListener { e, t -> onStroke(e, t) }
        state = State.PLAYING
    }

    /** Where a resume restarts, for the count-in drawing. */
    val resumeFromSec: Double get() = pausedAt

    fun stop() {
        engine.strokeListener = null
        NativeAudio.nativeStopSong()
        SongClock.stop()
    }

    /** Song time heard now (seconds), not yet corrected for the player's offset. */
    fun now(): Double = SongClock.songTimeNow()

    /** UI thread, every frame. */
    fun frame(): State {
        if (state != State.PLAYING) return state
        val t = now()
        if (t.isNaN()) return state
        lastSongTime = t
        judge.update(t - offsetSec)
        if (state == State.PLAYING && t > song.lengthSec) finish()
        return state
    }

    private fun finish() {
        state = State.FINISHED
        engine.strokeListener = null
        learnOffset()
    }

    /**
     * If the player was consistently early or late over the whole song, move the offset halfway
     * toward it. Fixes a skipped or noisy calibration step 2 without asking the player to redo it.
     */
    private fun learnOffset() {
        val old = engine.profile.offsetMs
        val new = OffsetLearner.adjust(old, judge.meanErrorMs, judge.hitCount) ?: return
        engine.setOffset(new, Prefs.OffsetSource.LEARNED)
        learnedOffset = old to new
    }

    /** Sets the violin's pitch for [n]; in string mode the sound follows the string the tilt picks. */
    private fun play(n: Note) = engine.playNote(n.midi, if (strings) n.string else null)

    private fun onJudgeEvent(e: JudgeEvent) {
        if (e is JudgeEvent.Failed) {
            state = State.FAILED
            failedAtNs = System.nanoTime()
            engine.strokeListener = null
            NativeAudio.nativeStopSong()
        }
    }

    private fun onStroke(e: StrokeEvent, songTime: Double) {
        if (songTime.isNaN() || state != State.PLAYING) return
        when (e) {
            is StrokeEvent.Onset -> {
                val held = if (strings) engine.currentString else null
                val nearest = if (strings) engine.nearestString else null
                when (val r = judge.onStroke(songTime - offsetSec, e.dir, held, nearest)) {
                    is JudgeResult.Hit -> {
                        play(r.note)
                        hitNote = if (r.grade == Grade.MISS) null else r.note
                        feedback = Feedback(r.grade, r.reason, r.errorMs, System.nanoTime())
                    }
                    JudgeResult.Stray -> hitNote = null
                }
            }
            is StrokeEvent.End -> {
                judge.onStrokeEnd(hitNote, e.peak / engine.profile.typicalPeak)
                hitNote = null
            }
        }
    }
}
