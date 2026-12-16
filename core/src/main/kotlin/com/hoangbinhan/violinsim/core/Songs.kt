package com.hoangbinhan.violinsim.core

/**
 * Song list. Melodies here are in the public domain; arrangements (bowing, chords, tempo) are
 * original to this project. See ASSETS_LICENSES.md.
 */
object Songs {
    private const val A2 = 45
    private const val D3 = 50
    private const val A3 = 57
    private const val CS4 = 61
    private const val D4 = 62
    private const val E4 = 64
    private const val FS4 = 66
    private const val G4 = 67
    private const val A4 = 69

    /** "Ode to Joy", Ludwig van Beethoven, Symphony No. 9 (1824). Public domain. D major. */
    val odeToJoy: Song by lazy {
        val q = 1.0
        val phraseA = listOf(FS4 to q, FS4 to q, G4 to q, A4 to q, A4 to q, G4 to q, FS4 to q, E4 to q,
            D4 to q, D4 to q, E4 to q, FS4 to q)
        val endOpen = listOf(FS4 to 1.5, E4 to 0.5, E4 to 2.0)
        val endClosed = listOf(E4 to 1.5, D4 to 0.5, D4 to 2.0)
        val bridge = listOf(
            E4 to q, E4 to q, FS4 to q, D4 to q,
            E4 to q, FS4 to 0.5, G4 to 0.5, FS4 to q, D4 to q,
            E4 to q, FS4 to 0.5, G4 to 0.5, FS4 to q, E4 to q,
            D4 to q, E4 to q, A3 to 2.0,
        )
        val melody = phraseA + endOpen + phraseA + endClosed + bridge + phraseA + endClosed
        val dChord = listOf(D3, A3, D4, FS4)
        val aChord = listOf(A2, A3, CS4, E4)
        // (beat, chord) changes; each bar is 4 beats.
        val chords = listOf(
            0.0 to dChord, 4.0 to aChord, 8.0 to dChord, 12.0 to aChord,
            16.0 to dChord, 20.0 to aChord, 24.0 to dChord, 28.0 to aChord, 30.0 to dChord,
            32.0 to aChord, 36.0 to dChord, 38.0 to aChord, 44.0 to dChord, 46.0 to aChord,
            48.0 to dChord, 52.0 to aChord, 56.0 to dChord, 60.0 to aChord, 62.0 to dChord,
        )
        // Accents (index into the melody): phrase starts and the low A.
        val strong = setOf(0, 15, 30, 46, 47)
        Song.build("Ode to Joy", "Beethoven", bpm = 84.0, melody = melody, strongAt = strong, chords = chords)
    }

    /** Click track for calibration step 2: 4 count-in clicks, then [beats] clicks. */
    fun calibrationClicks(bpm: Double = 90.0, beats: Int = 16): Song {
        val melody = List(beats) { D4 to 1.0 }
        return Song.build("Calibration", "", bpm, melody, emptySet(), emptyList())
    }
}
