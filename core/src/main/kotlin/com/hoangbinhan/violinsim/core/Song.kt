package com.hoangbinhan.violinsim.core

import kotlin.math.pow

/**
 * Sound kinds understood by the native sequencer. Codes must match AudioEngine.cpp.
 * Codes 2.. are comic effects, triggered on the spot through [FxKind] rather than scheduled.
 */
enum class SoundKind(val code: Int) { PLUCK(0), TICK(1) }

/** One accompaniment or cue sound, scheduled on the song clock. */
data class SoundEvent(val timeSec: Double, val kind: SoundKind, val freqHz: Float, val durSec: Float, val gain: Float)

/** How hard a note must be bowed, relative to the player's calibrated typical stroke. */
enum class Dynamic { NORMAL, STRONG, SOFT }

/** One bow stroke the player must make. [beat] counts quarter notes from the first melody beat. */
data class Note(
    val index: Int,
    val beat: Double,
    val beats: Double,
    val midi: Int,
    val dir: BowDir,
    val dynamic: Dynamic = Dynamic.NORMAL,
    /** The string a violinist would play this note on in first position (spec 007). */
    val string: ViolinString = ViolinString.forMidi(midi),
) {
    val freqHz: Float get() = midiToHz(midi)
    val strong: Boolean get() = dynamic == Dynamic.STRONG
    val soft: Boolean get() = dynamic == Dynamic.SOFT
}

fun midiToHz(midi: Int): Float = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()

enum class Difficulty(val label: String, val level: Int) {
    PRACTICE("Bài tập", 0), EASY("Dễ", 1), MEDIUM("Vừa", 2), HARD("Khó", 3)
}

/**
 * A playable song: melody notes the player bows (the game picks the pitch, the player gives
 * rhythm, direction and strength) plus a plucked accompaniment and a count-in.
 */
class Song(
    val id: String,
    val title: String,
    val composer: String,
    val bpm: Double,
    val notes: List<Note>,
    /** Accompaniment: (beat, midi, gain) plucks. */
    private val accompaniment: List<Triple<Double, Int, Float>>,
    val countInBeats: Int = 4,
    val difficulty: Difficulty = Difficulty.EASY,
    /** Whether the audience can walk out and end the song early (off for the practice song). */
    val canFail: Boolean = true,
    /** One short line for the song list: what this song asks of the player. */
    val blurb: String = "",
) {
    val secPerBeat: Double get() = 60.0 / bpm

    /** Song time 0 is the first count-in click. */
    fun timeOfBeat(beat: Double): Double = (countInBeats + beat) * secPerBeat
    fun timeOf(note: Note): Double = timeOfBeat(note.beat)

    val lengthSec: Double
        get() = notes.maxOf { timeOfBeat(it.beat + it.beats) } + 1.0

    val hasStrong: Boolean get() = notes.any { it.strong }
    val hasSoft: Boolean get() = notes.any { it.soft }
    /** Strings the melody uses, low to high. */
    val strings: List<ViolinString> get() = notes.map { it.string }.distinct().sorted()
    /** Shortest gap between two strokes, in seconds (how fast the song gets). */
    val fastestStrokeSec: Double get() = notes.zipWithNext().minOfOrNull { (a, b) -> timeOf(b) - timeOf(a) } ?: secPerBeat

    fun soundEvents(cueTicks: Boolean): List<SoundEvent> {
        val out = ArrayList<SoundEvent>()
        for (i in 0 until countInBeats) {
            val last = i == countInBeats - 1
            out += SoundEvent(i * secPerBeat, SoundKind.TICK, if (last) 1568f else 1046f, 0.05f, 0.55f)
        }
        out += bodyEvents(cueTicks)
        return out.sortedBy { it.timeSec }
    }

    /**
     * Events to resume the song at song time [fromSec] after a pause: [countIn] clicks one beat
     * apart ending one beat before [fromSec], then everything from [fromSec] on. Times are still
     * song times (the first click is at fromSec - countIn beats).
     */
    fun resumeEvents(fromSec: Double, cueTicks: Boolean, countIn: Int = 3): List<SoundEvent> {
        val out = ArrayList<SoundEvent>()
        for (i in countIn downTo 1) {
            out += SoundEvent(fromSec - i * secPerBeat, SoundKind.TICK, if (i == 1) 1568f else 1046f, 0.05f, 0.55f)
        }
        out += bodyEvents(cueTicks).filter { it.timeSec >= fromSec - 1e-6 }
        return out.sortedBy { it.timeSec }
    }

    private fun bodyEvents(cueTicks: Boolean): List<SoundEvent> {
        val out = ArrayList<SoundEvent>()
        for ((beat, midi, gain) in accompaniment) {
            out += SoundEvent(timeOfBeat(beat), SoundKind.PLUCK, midiToHz(midi), (secPerBeat * 1.6).toFloat(), gain)
        }
        if (cueTicks) {
            for (n in notes) {
                // High tick for a pull, low tick for a push: helps when the screen is hard to read.
                val f = if (n.dir == BowDir.PULL) 1760f else 1175f
                out += SoundEvent(timeOf(n), SoundKind.TICK, f, 0.03f, 0.22f)
            }
        }
        return out
    }

    companion object {
        /** Alternating bowing starting with a pull, as violinists usually do. */
        fun build(
            id: String, title: String, composer: String, bpm: Double,
            melody: List<Pair<Int, Double>>,
            chords: List<Pair<Double, List<Int>>>,
            strongAt: Set<Int> = emptySet(),
            softAt: Set<Int> = emptySet(),
            beatsPerBar: Int = 4,
            difficulty: Difficulty = Difficulty.EASY,
            canFail: Boolean = true,
            blurb: String = "",
        ): Song {
            var beat = 0.0
            val notes = melody.mapIndexed { i, (midi, len) ->
                val dyn = when (i) {
                    in strongAt -> Dynamic.STRONG
                    in softAt -> Dynamic.SOFT
                    else -> Dynamic.NORMAL
                }
                val n = Note(i, beat, len, midi, if (i % 2 == 0) BowDir.PULL else BowDir.PUSH, dyn)
                beat += len
                n
            }
            // Oom-pah: bass on even beats, soft chord on odd beats.
            val acc = ArrayList<Triple<Double, Int, Float>>()
            val totalBeats = beat
            for ((idx, ch) in chords.withIndex()) {
                val start = ch.first
                val end = chords.getOrNull(idx + 1)?.first ?: totalBeats
                var b = start
                while (b < end - 1e-9) {
                    val inBar = ((b % beatsPerBar) + beatsPerBar) % beatsPerBar
                    if (inBar % 2.0 == 0.0) acc += Triple(b, ch.second[0], 0.55f)
                    else ch.second.drop(1).forEach { acc += Triple(b, it, 0.16f) }
                    b += 1.0
                }
            }
            return Song(id, title, composer, bpm, notes, acc, difficulty = difficulty, canFail = canFail, blurb = blurb)
        }
    }
}
