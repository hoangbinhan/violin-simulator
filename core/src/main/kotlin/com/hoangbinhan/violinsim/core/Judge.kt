package com.hoangbinhan.violinsim.core

import kotlin.math.abs
import kotlin.math.min

enum class Grade { PERFECT, GOOD, MISS }

enum class MissReason { NONE, WRONG_DIRECTION, NO_STROKE }

/** Outcome of one stroke the player made. */
sealed class JudgeResult {
    /** The stroke matched [note]. [errorMs] > 0 means late. */
    data class Hit(val note: Note, val grade: Grade, val reason: MissReason, val errorMs: Float) : JudgeResult()

    /** A stroke with no note near it (between notes, during the count-in...). */
    object Stray : JudgeResult()
}

/** What the screen shows for a note after judging. */
data class NoteMark(val grade: Grade, val reason: MissReason, val weak: Boolean = false)

/**
 * Scores strokes against the song. All times are song seconds, already corrected by the player's
 * calibration offset. Thread-safe: strokes come from the sensor thread, [update] and reads from
 * the UI thread.
 */
class Judge(
    private val song: Song,
    val perfectWindowSec: Double = 0.09,
    val goodWindowSec: Double = 0.18,
    /** Strong notes need a peak at least this many times the player's typical stroke for Perfect. */
    private val strongRatio: Float = 1.1f,
) {
    private val times = song.notes.map { song.timeOf(it) }
    private val marks = arrayOfNulls<NoteMark>(song.notes.size)
    private val errors = ArrayList<Float>()

    var score = 0; private set
    var combo = 0; private set
    var maxCombo = 0; private set
    /** Audience excitement 0..100. */
    var audience = 50f; private set
    /** True once the audience meter has hit 0 at least once (no fail in the prototype). */
    var audienceLeft = false; private set
    var perfect = 0; private set
    var good = 0; private set
    var miss = 0; private set
    var wrongDirection = 0; private set
    var weakStrong = 0; private set
    var strays = 0; private set

    @Synchronized
    fun mark(index: Int): NoteMark? = marks[index]

    val multiplier: Int get() = min(4, 1 + combo / 10)

    @Synchronized
    fun onStroke(time: Double, dir: BowDir): JudgeResult {
        update(time)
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
            strays++
            audience = (audience - 1f).coerceIn(0f, 100f)
            return JudgeResult.Stray
        }
        val note = song.notes[best]
        val errMs = (bestErr * 1000).toFloat()
        val result = when {
            dir != note.dir -> JudgeResult.Hit(note, Grade.MISS, MissReason.WRONG_DIRECTION, errMs)
            abs(bestErr) <= perfectWindowSec -> JudgeResult.Hit(note, Grade.PERFECT, MissReason.NONE, errMs)
            else -> JudgeResult.Hit(note, Grade.GOOD, MissReason.NONE, errMs)
        }
        apply(best, result.grade, result.reason)
        if (result.grade != Grade.MISS) errors += errMs
        return result
    }

    /** Called when the stroke that hit [note] ends; downgrades a weak stroke on a strong note. */
    @Synchronized
    fun onStrokeEnd(note: Note, peakRatio: Float) {
        val m = marks[note.index] ?: return
        if (note.strong && m.grade == Grade.PERFECT && peakRatio < strongRatio) {
            marks[note.index] = m.copy(grade = Grade.GOOD, weak = true)
            perfect--; good++; weakStrong++
            score -= 50 * multiplier
        }
    }

    /** Marks notes whose window has passed as missed. */
    @Synchronized
    fun update(time: Double) {
        for (i in times.indices) {
            if (times[i] + goodWindowSec >= time) break
            if (marks[i] == null) apply(i, Grade.MISS, MissReason.NO_STROKE)
        }
    }

    private fun apply(i: Int, grade: Grade, reason: MissReason) {
        marks[i] = NoteMark(grade, reason)
        when (grade) {
            Grade.PERFECT -> { perfect++; combo++; audience += 4f; score += 100 * multiplier }
            Grade.GOOD -> { good++; combo++; audience += 2f; score += 50 * multiplier }
            Grade.MISS -> {
                miss++; combo = 0; audience -= 8f
                if (reason == MissReason.WRONG_DIRECTION) wrongDirection++
            }
        }
        if (combo > maxCombo) maxCombo = combo
        audience = audience.coerceIn(0f, 100f)
        if (audience <= 0f) audienceLeft = true
    }

    @get:Synchronized
    val judgedCount: Int get() = marks.count { it != null }
    val isFinished: Boolean get() = judgedCount == marks.size

    /** 0..1: Perfect counts 1, Good counts 0.6. */
    @get:Synchronized
    val accuracy: Float get() = if (marks.isEmpty()) 0f else (perfect + 0.6f * good) / marks.size

    val stars: Int
        get() = when {
            accuracy >= 0.9f -> 3
            accuracy >= 0.75f -> 2
            accuracy >= 0.5f -> 1
            else -> 0
        }

    /** Mean timing error of hits in ms (positive = late), or null with no hits. */
    @get:Synchronized
    val meanErrorMs: Float? get() = if (errors.isEmpty()) null else errors.average().toFloat()
}
