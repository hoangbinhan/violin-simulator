package com.hoangbinhan.violinsim.core

import kotlin.math.pow

/** Sound kinds understood by the native sequencer. Codes must match AudioEngine.cpp. */
enum class SoundKind(val code: Int) { PLUCK(0), TICK(1) }

/** One accompaniment or cue sound, scheduled on the song clock. */
data class SoundEvent(val timeSec: Double, val kind: SoundKind, val freqHz: Float, val durSec: Float, val gain: Float)

/** One bow stroke the player must make. [beat] counts quarter notes from the first melody beat. */
data class Note(
    val index: Int,
    val beat: Double,
    val beats: Double,
    val midi: Int,
    val dir: BowDir,
    val strong: Boolean = false,
) {
    val freqHz: Float get() = midiToHz(midi)
}

fun midiToHz(midi: Int): Float = (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()

/**
 * A playable song: melody notes the player bows (the game picks the pitch, the player gives
 * rhythm, direction and strength) plus a plucked accompaniment and a count-in.
 */
class Song(
    val title: String,
    val composer: String,
    val bpm: Double,
    val notes: List<Note>,
    /** Accompaniment: (beat, midi, gain) plucks. */
    private val accompaniment: List<Triple<Double, Int, Float>>,
    val countInBeats: Int = 4,
) {
    val secPerBeat: Double get() = 60.0 / bpm

    /** Song time 0 is the first count-in click. */
    fun timeOfBeat(beat: Double): Double = (countInBeats + beat) * secPerBeat
    fun timeOf(note: Note): Double = timeOfBeat(note.beat)

    val lengthSec: Double
        get() = notes.maxOf { timeOfBeat(it.beat + it.beats) } + 1.0

    fun soundEvents(cueTicks: Boolean): List<SoundEvent> {
        val out = ArrayList<SoundEvent>()
        for (i in 0 until countInBeats) {
            val last = i == countInBeats - 1
            out += SoundEvent(i * secPerBeat, SoundKind.TICK, if (last) 1568f else 1046f, 0.05f, 0.55f)
        }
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
        return out.sortedBy { it.timeSec }
    }

    companion object {
        /** Alternating bowing starting with a pull, as violinists usually do. */
        fun build(
            title: String, composer: String, bpm: Double,
            melody: List<Pair<Int, Double>>, strongAt: Set<Int>,
            chords: List<Pair<Double, List<Int>>>, beatsPerBar: Int = 4,
        ): Song {
            var beat = 0.0
            val notes = melody.mapIndexed { i, (midi, len) ->
                val n = Note(i, beat, len, midi, if (i % 2 == 0) BowDir.PULL else BowDir.PUSH, i in strongAt)
                beat += len
                n
            }
            // Oom-pah: bass on beats 1 and 3, soft chord on 2 and 4.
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
            return Song(title, composer, bpm, notes, acc)
        }
    }
}
