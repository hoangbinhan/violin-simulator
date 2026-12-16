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

    var bestScore: Int
        get() = sp.getInt("best_score", 0)
        set(v) = sp.edit().putInt("best_score", v).apply()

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

    /** Last tester answers + measurements, one line each, newest first (kept to 20). */
    fun addLog(line: String) {
        val old = sp.getString("log", "").orEmpty().lines().filter { it.isNotBlank() }
        sp.edit().putString("log", (listOf(line) + old).take(20).joinToString("\n")).apply()
    }

    val log: String get() = sp.getString("log", "").orEmpty()
}
