package com.hoangbinhan.violinsim.data

import android.content.Context
import com.hoangbinhan.violinsim.core.BowProfile
import com.hoangbinhan.violinsim.core.MotionSource
import com.hoangbinhan.violinsim.core.Vec3

/** Small local settings store (SharedPreferences). Nothing leaves the phone. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("violin_prefs", Context.MODE_PRIVATE)

    var strapWarningSeen: Boolean
        get() = sp.getBoolean("strap_seen", false)
        set(v) = sp.edit().putBoolean("strap_seen", v).apply()

    var cueTicks: Boolean
        get() = sp.getBoolean("cue_ticks", true)
        set(v) = sp.edit().putBoolean("cue_ticks", v).apply()

    /** Off: the audience never walks out (they still boo and throw things). */
    var audienceCanLeave: Boolean
        get() = sp.getBoolean("can_fail", true)
        set(v) = sp.edit().putBoolean("can_fail", v).apply()

    /** Mirrors arrows and labels: pull is drawn to the left. */
    var leftHanded: Boolean
        get() = sp.getBoolean("left_handed", false)
        set(v) = sp.edit().putBoolean("left_handed", v).apply()

    /** Where the timing offset came from. */
    enum class OffsetSource(val label: String) { NONE("chưa đo"), MEASURED("đã đo"), LEARNED("tự học sau bài") }

    var offsetSource: OffsetSource
        get() = runCatching { OffsetSource.valueOf(sp.getString("offset_source", "")!!) }.getOrDefault(OffsetSource.NONE)
        set(v) = sp.edit().putString("offset_source", v.name).apply()

    fun bestScore(songId: String): Int {
        // The prototype kept one best score, for Ode to Joy.
        if (songId == "ode" && !sp.contains("best_ode") && sp.contains("best_score")) return sp.getInt("best_score", 0)
        return sp.getInt("best_$songId", 0)
    }

    fun bestStars(songId: String): Int = sp.getInt("stars_$songId", 0)

    /** Saves a result; returns true when the score is a new best for that song. */
    fun saveResult(songId: String, score: Int, stars: Int): Boolean {
        val newBest = score > bestScore(songId)
        val e = sp.edit()
        if (newBest) e.putInt("best_$songId", score)
        if (stars > bestStars(songId)) e.putInt("stars_$songId", stars)
        e.apply()
        return newBest
    }

    fun loadProfile(source: MotionSource): BowProfile? {
        if (!sp.getBoolean("calibrated", false)) return null
        if (sp.getString("source", null) != source.name) return null
        return BowProfile(
            source,
            Vec3(sp.getFloat("ax", 0f), sp.getFloat("ay", -1f), sp.getFloat("az", 0f)),
            sp.getFloat("peak", 4f),
            sp.getFloat("offset", 0f),
        )
    }

    fun saveProfile(p: BowProfile) {
        sp.edit()
            .putBoolean("calibrated", true)
            .putString("source", p.source.name)
            .putFloat("ax", p.axis.x).putFloat("ay", p.axis.y).putFloat("az", p.axis.z)
            .putFloat("peak", p.typicalPeak)
            .putFloat("offset", p.offsetMs)
            .apply()
    }

    /** Last results + measurements, one line each, newest first (kept to 20). */
    fun addLog(line: String) {
        val old = sp.getString("log", "").orEmpty().lines().filter { it.isNotBlank() }
        sp.edit().putString("log", (listOf(line) + old).take(20).joinToString("\n")).apply()
    }

    val log: String get() = sp.getString("log", "").orEmpty()
}
