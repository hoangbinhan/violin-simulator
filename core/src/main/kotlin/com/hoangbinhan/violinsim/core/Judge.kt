package com.hoangbinhan.violinsim.core

import kotlin.math.abs
import kotlin.math.min

enum class Grade { PERFECT, GOOD, MISS }

enum class MissReason { NONE, WRONG_DIRECTION, WRONG_STRING, NO_STROKE }

/** Kinds of mistakes counted for the result screen ("lỗi hay mắc"). */
enum class Mistake { WRONG_DIRECTION, WRONG_STRING, LATE, EARLY, MISSED, WEAK_STRONG, NOT_SOFT, TOO_HARD, STRAY }

/** How a finished stroke's strength compared with what its note asked for. */
enum class StrengthVerdict { OK, WEAK_ON_STRONG, TOO_LOUD_ON_SOFT, TOO_HARD }

/** Outcome of one stroke the player made. */
sealed class JudgeResult {
    /** The stroke matched [note]. [errorMs] > 0 means late. */
    data class Hit(val note: Note, val grade: Grade, val reason: MissReason, val errorMs: Float) : JudgeResult()

    /** A stroke with no note near it (between notes, during the count-in...). */
    object Stray : JudgeResult()
}

/** What the screen shows for a note after judging. */
data class NoteMark(val grade: Grade, val reason: MissReason, val strength: StrengthVerdict = StrengthVerdict.OK)

/** Everything the stage (sounds, crowd, flying sandals) reacts to. Carries a snapshot of the state. */
sealed class JudgeEvent {
    abstract val combo: Int
    abstract val missStreak: Int
    abstract val audience: Float

    data class Marked(val index: Int, val grade: Grade, val reason: MissReason,
                      override val combo: Int, override val missStreak: Int, override val audience: Float) : JudgeEvent()
    data class StrokeEnded(val verdict: StrengthVerdict,
                           override val combo: Int, override val missStreak: Int, override val audience: Float) : JudgeEvent()
    data class Stray(override val combo: Int, override val missStreak: Int, override val audience: Float) : JudgeEvent()
    data class Failed(override val combo: Int, override val missStreak: Int, override val audience: Float) : JudgeEvent()
}

/**
 * Scores strokes against the song. All times are song seconds, already corrected by the player's
 * calibration offset. Thread-safe: strokes come from the sensor thread, [update] and reads from
 * the UI thread. [listener] is called inside the lock, on whichever thread caused the event.
 */
class Judge(
    private val song: Song,
    val perfectWindowSec: Double = 0.09,
    val goodWindowSec: Double = 0.18,
    /** When false the audience never walks out (settings, or the practice song). */
    failEnabled: Boolean = true,
    /** Strong notes need a peak at least this many times the player's typical stroke for Perfect. */
    private val strongRatio: Float = 1.1f,
    /** Soft notes need a peak at most this many times the typical stroke for Perfect. */
    private val softRatio: Float = 0.9f,
    /** A stroke this many times the typical one makes the violin screech. */
    private val tooHardRatio: Float = 2.4f,
    private val tooHardRatioStrong: Float = 3.0f,
    /** The audience cannot walk out during the first notes. */
    private val graceNotes: Int = 6,
    /** When true a stroke on another string than the note's is a miss (spec 007, tilt strings). */
    val checkStrings: Boolean = false,
) {
    private val times = song.notes.map { song.timeOf(it) }
    private val marks = arrayOfNulls<NoteMark>(song.notes.size)
    private val points = IntArray(song.notes.size)
    private val errors = ArrayList<Float>()
    private val mistakes = IntArray(Mistake.entries.size)
    val canFail: Boolean = failEnabled && song.canFail

    @Volatile var listener: ((JudgeEvent) -> Unit)? = null

    var score = 0; private set
    var combo = 0; private set
    var maxCombo = 0; private set
    var missStreak = 0; private set
    /** Audience excitement 0..100. */
    var audience = 60f; private set
    /** True once the audience walked out (song over, 0 stars). */
    var failed = false; private set
    var perfect = 0; private set
    var good = 0; private set
    var miss = 0; private set

    val wrongDirection: Int get() = count(Mistake.WRONG_DIRECTION)
    val strays: Int get() = count(Mistake.STRAY)

    @Synchronized
    fun count(m: Mistake): Int = mistakes[m.ordinal]

    @Synchronized
    fun mark(index: Int): NoteMark? = marks[index]

    val multiplier: Int get() = min(4, 1 + combo / 10)

    /**
     * A stroke started at [time] going [dir]. With [checkStrings], [held] is the string the tilt
     * picks (with hysteresis) and [nearest] the closest string without hysteresis; either one
     * matching the note's string counts, which gives a little slack at the borders.
     */
    @Synchronized
    fun onStroke(time: Double, dir: BowDir, held: ViolinString? = null, nearest: ViolinString? = null): JudgeResult {
        update(time)
        if (failed) return JudgeResult.Stray
        var best = -1
        var bestErr = Double.MAX_VALUE
        for (i in times.indices) {
            if (marks[i] != null) continue
            val err = time - times[i]
            if (err < -goodWindowSec) break
            if (abs(err) <= goodWindowSec && abs(err) < abs(bestErr)) {
                best = i; bestErr = err
            }
        }
        if (best < 0) {
            // Strokes before the first note's window (count-in, warming up) are free.
            if (times.isNotEmpty() && time > times[0] - goodWindowSec) {
                mistakes[Mistake.STRAY.ordinal]++
                changeAudience(-2f)
                listener?.invoke(JudgeEvent.Stray(combo, missStreak, audience))
                checkFail()
            }
            return JudgeResult.Stray
        }
        val note = song.notes[best]
        val errMs = (bestErr * 1000).toFloat()
        val result = when {
            dir != note.dir -> JudgeResult.Hit(note, Grade.MISS, MissReason.WRONG_DIRECTION, errMs)
            checkStrings && held != null && note.string != held && note.string != nearest ->
                JudgeResult.Hit(note, Grade.MISS, MissReason.WRONG_STRING, errMs)
            abs(bestErr) <= perfectWindowSec -> JudgeResult.Hit(note, Grade.PERFECT, MissReason.NONE, errMs)
            else -> JudgeResult.Hit(note, Grade.GOOD, MissReason.NONE, errMs)
        }
        if (result.grade == Grade.GOOD) mistakes[(if (errMs > 0) Mistake.LATE else Mistake.EARLY).ordinal]++
        if (result.grade != Grade.MISS) errors += errMs
        apply(best, result.grade, result.reason)
        return result
    }

    /**
     * Called when a stroke ends. [note] is the note it hit (null for a stray or a miss).
     * [peakRatio] is the stroke's peak speed divided by the player's typical peak.
     */
    @Synchronized
    fun onStrokeEnd(note: Note?, peakRatio: Float): StrengthVerdict {
        val limit = if (note?.strong == true) tooHardRatioStrong else tooHardRatio
        val m = note?.let { marks[it.index] }
        val verdict = when {
            peakRatio >= limit -> StrengthVerdict.TOO_HARD
            note == null || m == null || m.grade == Grade.MISS -> StrengthVerdict.OK
            note.strong && peakRatio < strongRatio -> StrengthVerdict.WEAK_ON_STRONG
            note.soft && peakRatio > softRatio -> StrengthVerdict.TOO_LOUD_ON_SOFT
            else -> StrengthVerdict.OK
        }
        if (verdict == StrengthVerdict.OK) return verdict
        when (verdict) {
            StrengthVerdict.TOO_HARD -> { mistakes[Mistake.TOO_HARD.ordinal]++; changeAudience(-4f) }
            StrengthVerdict.WEAK_ON_STRONG -> { mistakes[Mistake.WEAK_STRONG.ordinal]++; changeAudience(-1f) }
            StrengthVerdict.TOO_LOUD_ON_SOFT -> { mistakes[Mistake.NOT_SOFT.ordinal]++; changeAudience(-1f) }
            StrengthVerdict.OK -> Unit
        }
        if (note != null && m != null && m.grade == Grade.PERFECT) {
            // Right timing, wrong strength: Perfect becomes Good.
            marks[note.index] = m.copy(grade = Grade.GOOD, strength = verdict)
            perfect--; good++
            val half = points[note.index] / 2
            points[note.index] -= half
            score -= half
        } else if (note != null && m != null && m.grade != Grade.MISS) {
            marks[note.index] = m.copy(strength = verdict)
        }
        listener?.invoke(JudgeEvent.StrokeEnded(verdict, combo, missStreak, audience))
        checkFail()
        return verdict
    }

    /** Marks notes whose window has passed as missed. */
    @Synchronized
    fun update(time: Double) {
        if (failed) return
        for (i in times.indices) {
            if (times[i] + goodWindowSec >= time) break
            if (marks[i] == null) {
                mistakes[Mistake.MISSED.ordinal]++
                apply(i, Grade.MISS, MissReason.NO_STROKE)
                if (failed) return
            }
        }
    }

    private fun apply(i: Int, grade: Grade, reason: MissReason) {
        marks[i] = NoteMark(grade, reason)
        when (grade) {
            Grade.PERFECT -> { perfect++; combo++; missStreak = 0; changeAudience(3f); points[i] = 100 * multiplierFor(combo) }
            Grade.GOOD -> { good++; combo++; missStreak = 0; changeAudience(1.5f); points[i] = 50 * multiplierFor(combo) }
            Grade.MISS -> {
                miss++; combo = 0; missStreak++; changeAudience(-9f)
                if (reason == MissReason.WRONG_DIRECTION) mistakes[Mistake.WRONG_DIRECTION.ordinal]++
                if (reason == MissReason.WRONG_STRING) mistakes[Mistake.WRONG_STRING.ordinal]++
            }
        }
        score += points[i]
        if (combo > maxCombo) maxCombo = combo
        listener?.invoke(JudgeEvent.Marked(i, grade, reason, combo, missStreak, audience))
        checkFail()
    }

    private fun multiplierFor(c: Int) = min(4, 1 + (c - 1).coerceAtLeast(0) / 10)

    private fun changeAudience(d: Float) {
        val judged = marks.count { it != null }
        val floor = if (canFail && judged >= graceNotes) 0f else 1f
        audience = (audience + d).coerceIn(floor, 100f)
    }

    private fun checkFail() {
        if (failed || !canFail || audience > 0f) return
        failed = true
        listener?.invoke(JudgeEvent.Failed(combo, missStreak, audience))
    }

    @get:Synchronized
    val judgedCount: Int get() = marks.count { it != null }
    val isFinished: Boolean get() = judgedCount == marks.size

    /** 0..1: Perfect counts 1, Good counts 0.6. */
    @get:Synchronized
    val accuracy: Float get() = if (marks.isEmpty()) 0f else (perfect + 0.6f * good) / marks.size

    val stars: Int
        get() = when {
            failed -> 0
            accuracy >= 0.9f -> 3
            accuracy >= 0.75f -> 2
            accuracy >= 0.5f -> 1
            else -> 0
        }

    /** Mean timing error of hits in ms (positive = late), or null with no hits. */
    @get:Synchronized
    val meanErrorMs: Float? get() = if (errors.isEmpty()) null else errors.average().toFloat()

    @get:Synchronized
    val hitCount: Int get() = errors.size

    /** Mistakes that happened at least [min] times, most frequent first. */
    @Synchronized
    fun topMistakes(min: Int = 2, max: Int = 3): List<Pair<Mistake, Int>> =
        Mistake.entries.map { it to mistakes[it.ordinal] }.filter { it.second >= min }
            .sortedByDescending { it.second }.take(max)
}
