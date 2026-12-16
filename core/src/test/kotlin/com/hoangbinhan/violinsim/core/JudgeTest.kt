package com.hoangbinhan.violinsim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JudgeTest {
    private val song = Songs.odeToJoy

    @Test
    fun songIsWellFormed() {
        assertEquals(62, song.notes.size)
        assertEquals(64.0, song.notes.last().let { it.beat + it.beats }, 1e-9)
        song.notes.forEachIndexed { i, n -> assertEquals(if (i % 2 == 0) BowDir.PULL else BowDir.PUSH, n.dir) }
        assertTrue(song.notes[46].strong && song.notes[46].midi == 57)
        val events = song.soundEvents(cueTicks = true)
        assertTrue(events.zipWithNext().all { (a, b) -> a.timeSec <= b.timeSec })
    }

    @Test
    fun perfectPlayGetsThreeStars() {
        val j = Judge(song)
        for (n in song.notes) {
            val r = j.onStroke(song.timeOf(n) + 0.02, n.dir)
            assertTrue(r is JudgeResult.Hit && r.grade == Grade.PERFECT)
            j.onStrokeEnd(n, 1.3f)
        }
        j.update(song.lengthSec)
        assertEquals(62, j.perfect)
        assertEquals(3, j.stars)
        assertEquals(62, j.maxCombo)
        assertEquals(20f, j.meanErrorMs!!, 0.5f)
    }

    @Test
    fun wrongDirectionLateAndMissing() {
        val j = Judge(song)
        val n0 = song.notes[0]
        val r0 = j.onStroke(song.timeOf(n0), BowDir.PUSH)
        assertEquals(MissReason.WRONG_DIRECTION, (r0 as JudgeResult.Hit).reason)
        val n1 = song.notes[1]
        val r1 = j.onStroke(song.timeOf(n1) + 0.15, n1.dir) as JudgeResult.Hit
        assertEquals(Grade.GOOD, r1.grade)
        assertEquals(150f, r1.errorMs, 1f)
        // Note 2 is skipped; a stroke long before note 3 is a stray.
        assertTrue(j.onStroke(song.timeOf(song.notes[3]) - 0.4, BowDir.PUSH) is JudgeResult.Stray)
        j.update(song.timeOf(song.notes[2]) + 0.3)
        assertEquals(MissReason.NO_STROKE, j.mark(2)!!.reason)
        assertEquals(2, j.miss)
        assertEquals(0, j.combo)
    }

    @Test
    fun weakStrokeOnStrongNoteIsDowngraded() {
        val j = Judge(song)
        val n = song.notes[0]
        assertTrue(n.strong)
        j.onStroke(song.timeOf(n), n.dir)
        j.onStrokeEnd(n, 0.8f)
        assertEquals(Grade.GOOD, j.mark(0)!!.grade)
        assertEquals(StrengthVerdict.WEAK_ON_STRONG, j.mark(0)!!.strength)
        assertEquals(1, j.count(Mistake.WEAK_STRONG))
        assertEquals(1, j.good)
        assertEquals(0, j.perfect)
    }
}
