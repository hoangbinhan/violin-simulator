package com.hoangbinhan.violinsim.core

/** Comic reactions on stage. The app maps each to a synthesized sound and a picture. */
enum class Reaction {
    /** Wrong bow direction: comic squeak. */
    SQUEAK,
    /** Bowed far too hard: the violin screeches. */
    SCREECH,
    /** Three misses in a row: a string snaps. */
    STRING_SNAP,
    /** Unhappy audience throws a sandal or a tomato. */
    THROW_SANDAL, THROW_TOMATO,
    /** Combo milestones. */
    APPLAUSE, BRAVO,
    /** Audience meter ran out: everyone leaves. */
    WALKOUT,
    /** Song finished with 3 stars. */
    OVATION,
}

/**
 * Decides which comic reactions a judge event triggers. Pure logic, no sound or drawing.
 * Not thread-safe on its own: the judge calls it inside its lock.
 */
class StageDirector(
    private val throwBelow: Float = 35f,
    private val throwCooldownSec: Double = 1.0,
) {
    private var lastThrow = Double.NEGATIVE_INFINITY
    private var throws = 0

    fun react(e: JudgeEvent, timeSec: Double): List<Reaction> {
        val out = ArrayList<Reaction>(2)
        when (e) {
            is JudgeEvent.Marked -> {
                if (e.grade == Grade.MISS) {
                    if (e.reason == MissReason.WRONG_DIRECTION) out += Reaction.SQUEAK
                    if (e.missStreak > 0 && e.missStreak % 3 == 0) out += Reaction.STRING_SNAP
                    if (e.audience < throwBelow) throwSomething(timeSec)?.let { out += it }
                } else if (e.combo > 0 && e.combo % 10 == 0) {
                    out += if (e.combo % 30 == 0) Reaction.BRAVO else Reaction.APPLAUSE
                }
            }
            is JudgeEvent.StrokeEnded -> if (e.verdict == StrengthVerdict.TOO_HARD) {
                out += Reaction.SCREECH
                if (e.audience < throwBelow) throwSomething(timeSec)?.let { out += it }
            }
            is JudgeEvent.Stray -> if (e.audience < throwBelow) throwSomething(timeSec)?.let { out += it }
            is JudgeEvent.Failed -> out += Reaction.WALKOUT
        }
        return out
    }

    private fun throwSomething(t: Double): Reaction? {
        if (t - lastThrow < throwCooldownSec) return null
        lastThrow = t
        return if (throws++ % 2 == 0) Reaction.THROW_SANDAL else Reaction.THROW_TOMATO
    }
}
