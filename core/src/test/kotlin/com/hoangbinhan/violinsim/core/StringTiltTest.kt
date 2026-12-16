package com.hoangbinhan.violinsim.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class StringTiltTest {
    private fun rad(d: Double) = Math.toRadians(d)

    /** Rotates [v] about the unit [axis] by [deg] (Rodrigues). */
    private fun rot(v: Vec3, axis: Vec3, deg: Double): Vec3 {
        val k = axis.normalized()
        val t = rad(deg)
        val c = cos(t).toFloat()
        val s = sin(t).toFloat()
        return v * c + (k cross v) * s + k * ((k dot v) * (1 - c))
    }

    // Phone held upright, bowing = swinging about its long axis (y), strings = tilting about x.
    private val bowAxis = Vec3(0f, 1f, 0f)
    private val tiltAxis = Vec3(1f, 0f, 0f)
    private val gAtG = rot(Vec3(0f, 0.3f, 0.95f).normalized(), tiltAxis, -25.0)
    private val gAtE = rot(gAtG, tiltAxis, 50.0)

    private fun tilt(): StringTilt = (StringTilt.create(gAtG, gAtE, bowAxis) as StringTilt.Result.Ok).tilt

    @Test
    fun calibrationEndsMapToZeroAndOne() {
        val t = tilt()
        assertEquals(0f, t.position(gAtG), 1e-3f)
        assertEquals(1f, t.position(gAtE), 1e-3f)
        assertTrue(t.spanDeg > 40f)
    }

    @Test
    fun fourPositionsGiveFourStrings() {
        val t = tilt()
        val sel = StringSelector()
        val strings = (0..3).map { i ->
            sel.reset()
            sel.feed(t.position(rot(gAtG, tiltAxis, t.spanDeg * i / 3.0)))
        }
        assertEquals(listOf(0, 1, 2, 3), strings)
    }

    @Test
    fun bowSwingDoesNotChangeTheString() {
        val t = tilt()
        for (i in 0..3) {
            val g = rot(gAtG, tiltAxis, t.spanDeg * i / 3.0)
            val sel = StringSelector()
            sel.feed(t.position(g))
            // A big push/pull swing: +-35 degrees about the bow axis.
            for (deg in -35..35 step 5) {
                assertEquals("string $i swing $deg", i, sel.feed(t.position(rot(g, bowAxis, deg.toDouble()))))
            }
        }
    }

    @Test
    fun hysteresisHoldsTheStringNearABorder() {
        val sel = StringSelector()
        assertEquals(0, sel.feed(0.10f))
        assertEquals(0, sel.feed(0.19f)) // just past the border at 1/6: still G
        assertEquals(1, sel.feed(0.25f)) // clearly past: D
        assertEquals(1, sel.feed(0.14f)) // back just under the border: still D
        assertEquals(0, sel.nearest(0.14f))
        assertEquals(0, sel.feed(0.05f))
        assertEquals(3, sel.feed(1.4f)) // past E stays E
        assertEquals(0, sel.feed(-0.5f)) // past G stays G
    }

    @Test
    fun rejectsTooSmallAndTiltAboutTheBowAxis() {
        val near = rot(gAtG, tiltAxis, 15.0)
        assertTrue(StringTilt.create(gAtG, near, bowAxis) is StringTilt.Result.TooSmall)
        val same = StringTilt.create(gAtG, gAtG, bowAxis)
        assertTrue(same is StringTilt.Result.TooSmall)
        // Tilting about the bow axis itself: bowing would change strings.
        val alongBow = rot(gAtG, bowAxis, 50.0)
        assertEquals(StringTilt.Result.AlongBowAxis, StringTilt.create(gAtG, alongBow, bowAxis))
    }

    @Test
    fun stringsForNotesAndShift() {
        assertEquals(ViolinString.G, ViolinString.forMidi(55))
        assertEquals(ViolinString.G, ViolinString.forMidi(61))
        assertEquals(ViolinString.D, ViolinString.forMidi(62))
        assertEquals(ViolinString.A, ViolinString.forMidi(74))
        assertEquals(ViolinString.E, ViolinString.forMidi(76))
        // B4 fingered on A, bowed on E instead: F#5.
        assertEquals(78, ViolinString.shiftedMidi(71, ViolinString.A, ViolinString.E))
        assertEquals(listOf(ViolinString.D, ViolinString.A), Songs.twinkle.strings)
        assertEquals(ViolinString.entries, Songs.openStrings.strings)
        assertEquals(ViolinString.entries, Songs.gScale.strings)
    }

    @Test
    fun judgeMarksWrongStringAsMiss() {
        val song = Songs.openStrings
        val j = Judge(song, checkStrings = true)
        val n0 = song.notes[0] // G string
        val r = j.onStroke(song.timeOf(n0), n0.dir, held = ViolinString.D, nearest = ViolinString.D)
        assertEquals(Grade.MISS, (r as JudgeResult.Hit).grade)
        assertEquals(MissReason.WRONG_STRING, r.reason)
        assertEquals(1, j.count(Mistake.WRONG_STRING))
        // Held string wrong but the nearest one right (at a border): counts.
        val n1 = song.notes[1]
        val r2 = j.onStroke(song.timeOf(n1), n1.dir, held = ViolinString.D, nearest = ViolinString.G) as JudgeResult.Hit
        assertEquals(Grade.PERFECT, r2.grade)
        // Without string checking the string is ignored.
        val j2 = Judge(song)
        val r3 = j2.onStroke(song.timeOf(n0), n0.dir, held = ViolinString.E, nearest = ViolinString.E) as JudgeResult.Hit
        assertEquals(Grade.PERFECT, r3.grade)
    }
}
