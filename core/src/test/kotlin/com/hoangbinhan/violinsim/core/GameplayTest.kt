package com.hoangbinhan.violinsim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameplayTest {
    @Test
    fun allSongsAreWellFormed() {
        assertEquals(listOf("twinkle", "ode", "canon", "jingle"), Songs.all.map { it.id })
        for (song in Songs.all) {
            assertTrue(song.title, song.notes.size >= 30)
            // Notes follow each other with no gaps or overlaps and alternate pull/push.
            song.notes.zipWithNext().forEach { (a, b) -> assertEquals(song.title, a.beat + a.beats, b.beat, 1e-9) }
            song.notes.forEachIndexed { i, n -> assertEquals(if (i % 2 == 0) BowDir.PULL else BowDir.PUSH, n.dir) }
            // Playable range of a violin (G3 and up) and no faster than 0.25 s between strokes.
            assertTrue(song.notes.all { it.midi >= 55 })
            assertTrue(song.title, song.fastestStrokeSec >= 0.25)
            val ev = song.soundEvents(cueTicks = true)
            assertTrue(ev.zipWithNext().all { (a, b) -> a.timeSec <= b.timeSec })
        }
        // Twinkle 42 notes in 48 beats; Jingle Bells chorus ends on a long D after 64 beats.
        assertEquals(42, Songs.twinkle.notes.size)
        assertEquals(64.0, Songs.jingleBells.notes.last().let { it.beat + it.beats }, 1e-9)
        assertEquals(62, Songs.jingleBells.notes.last().midi)
        assertEquals(84.0, Songs.canon.notes.last().let { it.beat + it.beats }, 1e-9)
        assertTrue(Songs.canon.hasSoft && Songs.canon.hasStrong)
        assertFalse(Songs.twinkle.canFail)
    }

    @Test
    fun resumeEventsStartWithACountInBeforeTheResumePoint() {
        val song = Songs.odeToJoy
        val from = song.timeOf(song.notes[10])
        val ev = song.resumeEvents(from, cueTicks = false)
        val ticks = ev.takeWhile { it.timeSec < from - 1e-9 }
        assertEquals(3, ticks.size)
        assertTrue(ticks.all { it.kind == SoundKind.TICK })
        assertEquals(from - 3 * song.secPerBeat, ev.first().timeSec, 1e-9)
        assertTrue(ev.drop(3).all { it.timeSec >= from - 1e-6 })
    }

    @Test
    fun softNotesMustBeBowedGently() {
        val song = Songs.canon
        val j = Judge(song)
        val n0 = song.notes[0]
        j.onStroke(song.timeOf(n0), n0.dir)
        assertEquals(StrengthVerdict.TOO_LOUD_ON_SOFT, j.onStrokeEnd(n0, 1.0f))
        assertEquals(Grade.GOOD, j.mark(0)!!.grade)
        val n1 = song.notes[1]
        j.onStroke(song.timeOf(n1), n1.dir)
        assertEquals(StrengthVerdict.OK, j.onStrokeEnd(n1, 0.6f))
        assertEquals(Grade.PERFECT, j.mark(1)!!.grade)
    }

    @Test
    fun wildStrokeScreeches() {
        val song = Songs.odeToJoy
        val j = Judge(song)
        val n1 = song.notes[1]
        j.onStroke(song.timeOf(n1), n1.dir)
        assertEquals(StrengthVerdict.TOO_HARD, j.onStrokeEnd(n1, 2.6f))
        assertEquals(1, j.count(Mistake.TOO_HARD))
        assertEquals(Grade.GOOD, j.mark(1)!!.grade)
        // Strong notes may be bowed harder before screeching.
        val n0 = song.notes[0]
        assertTrue(n0.strong)
        val j2 = Judge(song)
        j2.onStroke(song.timeOf(n0), n0.dir)
        assertEquals(StrengthVerdict.OK, j2.onStrokeEnd(n0, 2.6f))
    }

    @Test
    fun audienceWalksOutWhenEverythingIsMissed() {
        val song = Songs.odeToJoy
        val events = ArrayList<JudgeEvent>()
        val j = Judge(song)
        j.listener = { events += it }
        j.update(song.lengthSec)
        assertTrue(j.failed)
        assertEquals(0, j.stars)
        // Grace: the first 6 misses cannot end the song; 60 / 9 means it ends soon after.
        assertTrue(j.judgedCount in 7..9)
        assertEquals(1, events.count { it is JudgeEvent.Failed })
    }

    @Test
    fun practiceSongAndSettingNeverFail() {
        val j = Judge(Songs.twinkle)
        j.update(Songs.twinkle.lengthSec)
        assertFalse(j.failed)
        assertTrue(j.isFinished)
        val j2 = Judge(Songs.odeToJoy, failEnabled = false)
        j2.update(Songs.odeToJoy.lengthSec)
        assertFalse(j2.failed)
    }

    @Test
    fun goodPlayNeverFailsAndMistakesAreRanked() {
        val song = Songs.odeToJoy
        val j = Judge(song)
        song.notes.forEachIndexed { i, n ->
            // Every third note late (Good), every seventh the wrong way.
            val dir = if (i % 7 == 6) n.dir.opposite else n.dir
            val dt = if (i % 3 == 2) 0.14 else 0.0
            j.onStroke(song.timeOf(n) + dt, dir)
            j.onStrokeEnd(if (dir == n.dir) n else null, if (n.strong) 1.3f else 1f)
        }
        j.update(song.lengthSec)
        assertFalse(j.failed)
        val top = j.topMistakes()
        assertEquals(Mistake.LATE, top.first().first)
        assertTrue(top.any { it.first == Mistake.WRONG_DIRECTION })
    }

    @Test
    fun stageReactions() {
        val d = StageDirector()
        fun marked(g: Grade, r: MissReason = MissReason.NONE, combo: Int = 0, streak: Int = 0, aud: Float = 60f) =
            JudgeEvent.Marked(0, g, r, combo, streak, aud)
        assertEquals(listOf(Reaction.SQUEAK), d.react(marked(Grade.MISS, MissReason.WRONG_DIRECTION, streak = 1), 1.0))
        assertEquals(listOf(Reaction.STRING_SNAP), d.react(marked(Grade.MISS, MissReason.NO_STROKE, streak = 3), 2.0))
        assertEquals(listOf(Reaction.APPLAUSE), d.react(marked(Grade.PERFECT, combo = 10), 3.0))
        assertEquals(listOf(Reaction.BRAVO), d.react(marked(Grade.GOOD, combo = 30), 4.0))
        assertEquals(listOf(Reaction.THROW_SANDAL), d.react(marked(Grade.MISS, MissReason.NO_STROKE, streak = 1, aud = 20f), 5.0))
        // Cooldown, then a tomato.
        assertTrue(d.react(marked(Grade.MISS, MissReason.NO_STROKE, streak = 2, aud = 15f), 5.5).isEmpty())
        assertEquals(listOf(Reaction.THROW_TOMATO), d.react(marked(Grade.MISS, MissReason.NO_STROKE, streak = 4, aud = 10f), 7.0))
        assertEquals(listOf(Reaction.SCREECH), d.react(JudgeEvent.StrokeEnded(StrengthVerdict.TOO_HARD, 0, 0, 60f), 8.0))
        assertEquals(listOf(Reaction.WALKOUT), d.react(JudgeEvent.Failed(0, 0, 0f), 9.0))
    }

    @Test
    fun offsetLearnerMovesHalfwayAndIgnoresNoise() {
        assertEquals(20f, OffsetLearner.adjust(0f, 40f, hits = 30)!!, 1e-3f)
        assertEquals(-10f, OffsetLearner.adjust(10f, -40f, hits = 30)!!, 1e-3f)
        assertNull(OffsetLearner.adjust(0f, 5f, hits = 30))
        assertNull(OffsetLearner.adjust(0f, 40f, hits = 5))
        assertNull(OffsetLearner.adjust(0f, null, hits = 30))
        assertEquals(250f, OffsetLearner.adjust(240f, 100f, hits = 30)!!, 1e-3f)
    }
}
