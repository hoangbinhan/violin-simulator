package com.hoangbinhan.violinsim.core

/**
 * Bow direction.
 * PULL = "kéo" (down-bow): the phone sweeps to the player's right.
 * PUSH = "đẩy" (up-bow): the phone sweeps to the player's left.
 */
enum class BowDir(val sign: Int, val label: String) {
    PULL(1, "KÉO"),
    PUSH(-1, "ĐẨY");

    val opposite: BowDir get() = if (this == PULL) PUSH else PULL

    companion object {
        fun ofSign(v: Float): BowDir = if (v >= 0f) PULL else PUSH
    }
}
