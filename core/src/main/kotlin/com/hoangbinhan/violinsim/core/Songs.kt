package com.hoangbinhan.violinsim.core

/**
 * Song list. Every melody here is in the public domain; arrangements (key, bowing, dynamics,
 * chords, tempo) are original to this project. See ASSETS_LICENSES.md.
 */
object Songs {
    // MIDI note numbers used below.
    private const val E2 = 40
    private const val C3 = 48
    private const val G2 = 43
    private const val A2 = 45
    private const val B2 = 47
    private const val FS2 = 42
    private const val D3 = 50
    private const val FS3 = 54
    private const val G3 = 55
    private const val GS3 = 56
    private const val A3 = 57
    private const val B3 = 59
    private const val C4 = 60
    private const val CS4 = 61
    private const val D4 = 62
    private const val E4 = 64
    private const val FS4 = 66
    private const val G4 = 67
    private const val A4 = 69
    private const val B4 = 71
    private const val C5 = 72
    private const val CS5 = 73
    private const val D5 = 74
    private const val E5 = 76
    private const val FS5 = 78
    private const val G5 = 79

    private val D_MAJ = listOf(D3, A3, D4, FS4)
    private val G_MAJ = listOf(G2, G3, B3, D4)
    private val A_MAJ = listOf(A2, A3, CS4, E4)
    private val E_MAJ = listOf(E2, GS3, B3, E4)
    private val B_MIN = listOf(B2, FS3, B3, D4)
    private val FS_MIN = listOf(FS2, FS3, A3, CS4)
    private val E_MIN = listOf(E2, G3, B3, E4)
    private val C_MAJ = listOf(C3, G3, C4, E4)

    /**
     * "Twinkle, Twinkle, Little Star": French folk tune "Ah! vous dirai-je, maman" (1761), also
     * set by Mozart (K. 265, 1781). Public domain. Slow, quarter notes only: the practice song,
     * the audience never walks out.
     */
    val twinkle: Song by lazy {
        val q = 1.0
        val h = 2.0
        val l1 = listOf(D4 to q, D4 to q, A4 to q, A4 to q, B4 to q, B4 to q, A4 to h)
        val l2 = listOf(G4 to q, G4 to q, FS4 to q, FS4 to q, E4 to q, E4 to q, D4 to h)
        val l3 = listOf(A4 to q, A4 to q, G4 to q, G4 to q, FS4 to q, FS4 to q, E4 to h)
        val melody = l1 + l2 + l3 + l3 + l1 + l2
        val chords = listOf(
            0.0 to D_MAJ, 4.0 to G_MAJ, 6.0 to D_MAJ,
            8.0 to G_MAJ, 10.0 to D_MAJ, 12.0 to A_MAJ, 14.0 to D_MAJ,
            16.0 to D_MAJ, 18.0 to G_MAJ, 20.0 to D_MAJ, 22.0 to A_MAJ,
            24.0 to D_MAJ, 26.0 to G_MAJ, 28.0 to D_MAJ, 30.0 to A_MAJ,
            32.0 to D_MAJ, 36.0 to G_MAJ, 38.0 to D_MAJ,
            40.0 to G_MAJ, 42.0 to D_MAJ, 44.0 to A_MAJ, 46.0 to D_MAJ,
        )
        Song.build(
            "twinkle", "Twinkle Twinkle", "Dân ca Pháp / Mozart", bpm = 80.0, melody = melody, chords = chords,
            difficulty = Difficulty.PRACTICE, canFail = false,
            blurb = "Chậm, chỉ kéo và đẩy. Khán giả không bỏ về.",
        )
    }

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
        // (beat, chord) changes; each bar is 4 beats.
        val chords = listOf(
            0.0 to D_MAJ, 4.0 to A_MAJ, 8.0 to D_MAJ, 12.0 to A_MAJ,
            16.0 to D_MAJ, 20.0 to A_MAJ, 24.0 to D_MAJ, 28.0 to A_MAJ, 30.0 to D_MAJ,
            32.0 to A_MAJ, 36.0 to D_MAJ, 38.0 to A_MAJ, 44.0 to D_MAJ, 46.0 to A_MAJ,
            48.0 to D_MAJ, 52.0 to A_MAJ, 56.0 to D_MAJ, 60.0 to A_MAJ, 62.0 to D_MAJ,
        )
        // Accents (index into the melody): phrase starts and the low A.
        Song.build(
            "ode", "Ode to Joy", "Beethoven", bpm = 84.0, melody = melody, chords = chords,
            strongAt = setOf(0, 15, 30, 46, 47), difficulty = Difficulty.EASY,
            blurb = "Kéo, đẩy và vài nốt MẠNH.",
        )
    }

    /**
     * Canon in D, Johann Pachelbel (c. 1680–1706). Public domain. The two best-known violin lines
     * in long bows over the famous chord loop: first soft, then normal, then strong.
     */
    val canon: Song by lazy {
        val h = 2.0
        val lineA = listOf(FS5, E5, D5, CS5, B4, A4, B4, CS5).map { it to h }
        val lineB = listOf(D5, CS5, B4, A4, G4, FS4, G4, E4).map { it to h }
        val melody = lineA + lineB + lineA + lineB + lineA + listOf(D5 to 4.0)
        val loop = listOf(D_MAJ, A_MAJ, B_MIN, FS_MIN, G_MAJ, D_MAJ, G_MAJ, A_MAJ)
        val chords = ArrayList<Pair<Double, List<Int>>>()
        for (i in 0 until 40) chords += (i * 2.0) to loop[i % 8]
        chords += 80.0 to D_MAJ
        Song.build(
            "canon", "Canon in D", "Pachelbel", bpm = 84.0, melody = melody, chords = chords,
            softAt = (0 until 16).toSet(),
            strongAt = (32..40).toSet(),
            difficulty = Difficulty.MEDIUM,
            blurb = "Vĩ dài. Đoạn đầu NHẸ, đoạn cuối MẠNH.",
        )
    }

    /** "Jingle Bells", James Lord Pierpont (1857). Public domain. Chorus in D major, brisk. */
    val jingleBells: Song by lazy {
        val q = 1.0
        val h = 2.0
        val e = 0.5
        val bars12 = listOf(FS4 to q, FS4 to q, FS4 to h, FS4 to q, FS4 to q, FS4 to h)
        val bar3 = listOf(FS4 to q, A4 to q, D4 to 1.5, E4 to e)
        val bar4 = listOf(FS4 to 4.0)
        val bar5 = listOf(G4 to q, G4 to q, G4 to 1.5, G4 to e)
        val bar6 = listOf(G4 to q, FS4 to q, FS4 to q, FS4 to e, FS4 to e)
        val bar7 = listOf(FS4 to q, E4 to q, E4 to q, FS4 to q)
        val bar8 = listOf(E4 to h, A4 to h)
        val bar15 = listOf(A4 to q, A4 to q, G4 to q, E4 to q)
        val bar16 = listOf(D4 to 4.0)
        val first = bars12 + bar3 + bar4 + bar5 + bar6 + bar7 + bar8
        val second = bars12 + bar3 + bar4 + bar5 + bar6 + bar15 + bar16
        val melody = first + second
        val chords = listOf(
            0.0 to D_MAJ, 16.0 to G_MAJ, 20.0 to D_MAJ, 24.0 to E_MAJ, 28.0 to A_MAJ,
            32.0 to D_MAJ, 48.0 to G_MAJ, 52.0 to D_MAJ, 56.0 to A_MAJ, 60.0 to D_MAJ,
        )
        // "Hey!" (the high A that ends the first half) and the final D.
        val strong = setOf(first.size - 1, melody.size - 1, 0, first.size)
        Song.build(
            "jingle", "Jingle Bells", "J. L. Pierpont", bpm = 108.0, melody = melody, chords = chords,
            strongAt = strong, difficulty = Difficulty.MEDIUM,
            blurb = "Nhanh, có cặp nốt ngắn liền nhau.",
        )
    }

    /**
     * "Bốn dây buông": the four open strings G D A E, up and down, first in long bows then in
     * quarter notes. An exercise written for this project. Practice song for tilt strings (spec 007).
     */
    val openStrings: Song by lazy {
        val up = listOf(G3, G3, D4, D4, A4, A4, E5, E5)
        val down = listOf(E5, E5, A4, A4, D4, D4, G3, G3)
        val slow = (up + down).map { it to 2.0 }
        val fast = (up + down).map { it to 1.0 }
        val melody = slow + fast + listOf(G3 to 4.0)
        val chordFor = mapOf(G3 to G_MAJ, D4 to D_MAJ, A4 to A_MAJ, E5 to E_MIN)
        val chords = ArrayList<Pair<Double, List<Int>>>()
        var beat = 0.0
        for ((midi, len) in melody) {
            val ch = chordFor.getValue(midi)
            if (chords.lastOrNull()?.second != ch) chords += beat to ch
            beat += len
        }
        Song.build(
            "open4", "Bốn dây buông", "Bài tập", bpm = 72.0, melody = melody, chords = chords,
            difficulty = Difficulty.PRACTICE, canFail = false,
            blurb = "Tập nghiêng máy đổi đủ 4 dây: Sol, Rê, La, Mi. Khán giả không bỏ về.",
        )
    }

    /** G major scale over two octaves, up and down: every string, one after another. Exercise. */
    val gScale: Song by lazy {
        val up = listOf(G3, A3, B3, C4, D4, E4, FS4, G4, A4, B4, C5, D5, E5, FS5, G5)
        val down = up.reversed().drop(1).dropLast(1)
        val melody = (up + down).map { it to 1.0 } + listOf(G3 to 4.0)
        val chords = listOf(
            0.0 to G_MAJ, 4.0 to C_MAJ, 8.0 to D_MAJ, 12.0 to G_MAJ,
            16.0 to C_MAJ, 20.0 to D_MAJ, 24.0 to G_MAJ, 26.0 to D_MAJ, 28.0 to G_MAJ,
        )
        Song.build(
            "gscale", "Gam Sol trưởng 2 quãng tám", "Bài tập", bpm = 76.0, melody = melody, chords = chords,
            difficulty = Difficulty.MEDIUM,
            blurb = "Đi lên rồi đi xuống qua cả 4 dây, mỗi dây 4 nốt.",
        )
    }

    val all: List<Song> by lazy { listOf(twinkle, openStrings, odeToJoy, gScale, canon, jingleBells) }

    fun byId(id: String): Song = all.firstOrNull { it.id == id } ?: odeToJoy

    /** Click track for calibration step 2: 4 count-in clicks, then [beats] clicks. */
    fun calibrationClicks(bpm: Double = 90.0, beats: Int = 16): Song {
        val melody = List(beats) { D4 to 1.0 }
        return Song.build("calibration", "Calibration", "", bpm, melody, emptyList(), canFail = false)
    }
}
