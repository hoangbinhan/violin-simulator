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
import com.hoangbinhan.violinsim.core.Reaction
import com.hoangbinhan.violinsim.core.Song
import com.hoangbinhan.violinsim.core.StageDirector
import com.hoangbinhan.violinsim.core.StrengthVerdict
import com.hoangbinhan.violinsim.core.StrokeEvent
import com.hoangbinhan.violinsim.data.Prefs
import java.util.concurrent.CopyOnWriteArrayList

/** Last judgement, for the flash and the big text on screen. */
data class Feedback(val grade: Grade, val reason: MissReason, val errorMs: Float, val atNs: Long)

/** A comic reaction being shown on screen (sandal in the air, "KÉT!" text...). */
data class StageShow(val reaction: Reaction, val atNs: Long, val combo: Int, val fromLeft: Boolean)

/** One play of a song. */
class GameSession(private val engine: BowEngine, val song: Song) {
    enum class State { READY, PLAYING, PAUSED, FAILED, FINISHED }

    val judge = Judge(song, failEnabled = engine.prefs.audienceCanLeave)
    private val director = StageDirector()
    @Volatile var feedback: Feedback? = null; private set
    @Volatile var strengthNote: Pair<StrengthVerdict, Long>? = null; private set
    @Volatile private var hitNote: Note? = null
    @Volatile var state = State.READY; private set
    /** When the audience walked out (System.nanoTime), to time the overlay before the results. */
    @Volatile var failedAtNs = 0L; private set
    /** Song time where play stopped for a pause. */
    @Volatile private var pausedAt = 0.0
    /** Last song time seen by [frame]; used when the audio stopped before [pause] could read it. */
    @Volatile private var lastSongTime = 0.0
    private var throwSide = false
    val shows = CopyOnWriteArrayList<StageShow>()

    /** Set after the song when the offset was nudged from how the player hit (old ms, new ms). */
    var learnedOffset: Pair<Float, Float>? = null; private set

    private val offsetSec: Double get() = engine.profile.offsetMs / 1000.0

    init {
        judge.listener = { e -> onJudgeEvent(e) }
    }

    fun start() {
        val events = song.soundEvents(cueTicks = engine.prefs.cueTicks)
        NativeAudio.nativeSetPitch(song.notes.first().freqHz)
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
        song.notes.firstOrNull { song.timeOf(it) >= from }?.let { NativeAudio.nativeSetPitch(it.freqHz) }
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
        when {
            judge.stars == 3 -> { NativeAudio.fx(NativeAudio.Fx.BRAVO); show(Reaction.OVATION, 0) }
            judge.stars >= 1 -> NativeAudio.fx(NativeAudio.Fx.APPLAUSE)
        }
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

    private fun onJudgeEvent(e: JudgeEvent) {
        if (e is JudgeEvent.Failed) {
            state = State.FAILED
            failedAtNs = System.nanoTime()
            engine.strokeListener = null
            NativeAudio.nativeStopSong()
            NativeAudio.fx(NativeAudio.Fx.SAD_HORN)
        }
        for (r in director.react(e, System.nanoTime() / 1e9)) {
            when (r) {
                Reaction.SQUEAK -> NativeAudio.nativeSqueak()
                Reaction.SCREECH -> NativeAudio.fx(NativeAudio.Fx.SCREECH)
                Reaction.STRING_SNAP -> NativeAudio.fx(NativeAudio.Fx.STRING_SNAP)
                Reaction.THROW_SANDAL, Reaction.THROW_TOMATO -> NativeAudio.fx(NativeAudio.Fx.THROW)
                Reaction.APPLAUSE -> NativeAudio.fx(NativeAudio.Fx.APPLAUSE)
                Reaction.BRAVO, Reaction.OVATION -> NativeAudio.fx(NativeAudio.Fx.BRAVO)
                Reaction.WALKOUT -> Unit // sad horn above
            }
            show(r, e.combo)
        }
    }

    private fun show(r: Reaction, combo: Int) {
        val now = System.nanoTime()
        shows.removeAll { now - it.atNs > 3_000_000_000L }
        if (r == Reaction.THROW_SANDAL || r == Reaction.THROW_TOMATO) throwSide = !throwSide
        shows += StageShow(r, now, combo, throwSide)
    }

    private fun onStroke(e: StrokeEvent, songTime: Double) {
        if (songTime.isNaN() || state != State.PLAYING) return
        when (e) {
            is StrokeEvent.Onset -> {
                when (val r = judge.onStroke(songTime - offsetSec, e.dir)) {
                    is JudgeResult.Hit -> {
                        NativeAudio.nativeSetPitch(r.note.freqHz)
                        hitNote = if (r.grade == Grade.MISS) null else r.note
                        feedback = Feedback(r.grade, r.reason, r.errorMs, System.nanoTime())
                    }
                    JudgeResult.Stray -> hitNote = null
                }
            }
            is StrokeEvent.End -> {
                val v = judge.onStrokeEnd(hitNote, e.peak / engine.profile.typicalPeak)
                if (v != StrengthVerdict.OK) strengthNote = v to System.nanoTime()
                hitNote = null
            }
        }
    }
}
