package com.hoangbinhan.violinsim.core

/** The violin's four strings, low to high, with their open-string notes (MIDI). */
enum class ViolinString(val openMidi: Int, val letter: String, val viName: String) {
    G(55, "G", "Sol"),
    D(62, "D", "Rê"),
    A(69, "A", "La"),
    E(76, "E", "Mi");

    companion object {
        /** First-position string for a note: G up to C#4, D up to G#4, A up to D#5, E above. */
        fun forMidi(midi: Int): ViolinString = when {
            midi < D.openMidi -> G
            midi < A.openMidi -> D
            midi < E.openMidi -> A
            else -> E
        }

        /** What a note sounds like when the finger stays put but the bow is on [on] instead. */
        fun shiftedMidi(midi: Int, noteString: ViolinString, on: ViolinString): Int =
            midi + on.openMidi - noteString.openMidi
    }
}
