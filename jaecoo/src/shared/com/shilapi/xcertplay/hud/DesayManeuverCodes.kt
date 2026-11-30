package com.shilapi.xcertplay.hud

/**
 * Apple iAP2 RouteGuidanceManeuverType → Desay / AutoNavi ICON integers used by Jaecoo
 * CarLan VDB ([VDNaviRoadInfo.RoadIcon]) and `AUTONAVI_STANDARD_BROADCAST_SEND`.
 *
 * These are **not** BYD Gaode codes ([BydManeuverCodes]). Desay maps manoeuvre
 * names to this vocabulary (`left`→2, `right`→3, `straight`→9, `finish`→15).
 *
 * Roundabout glyphs (`qz_arhud/resource/images/turn/<n>.png`):
 * - Exits **1–4** (typical 4-way ring): directional RHD 22/23/21/24, LHD 25/27/26/28.
 * - Exits **5–10**: numbered rings RHD 29–38, LHD 39–48.
 * CarPlay does not send total exit count — exit ≤4 always uses directional glyphs.
 */
internal object DesayManeuverCodes {
    const val NONE = 0
    const val LEFT = 2
    const val RIGHT = 3
    const val SLIGHT_LEFT = 4
    const val SLIGHT_RIGHT = 5
    const val SHARP_LEFT = 6
    const val SHARP_RIGHT = 7
    const val U_TURN_LEFT = 8
    const val STRAIGHT = 9
    const val ROUNDABOUT_ENTER = 11
    const val ROUNDABOUT_EXIT = 12
    const val DESTINATION = 15
    const val U_TURN_RIGHT = 19

    /** 4-way RHD: exit1 right, exit2 straight, exit3 left, exit4 U-turn. */
    private val ROUNDABOUT_4WAY_RHD = intArrayOf(22, 23, 21, 24)
    /** 4-way LHD (CCW mirror set in the same asset pack). */
    private val ROUNDABOUT_4WAY_LHD = intArrayOf(25, 27, 26, 28)

    /** Numbered exit 5 → `turn/33.png` (RHD); exits 5..10 are consecutive. */
    private const val ROUNDABOUT_EXIT_5_RHD = 33
    private const val ROUNDABOUT_EXIT_5_LHD = 43
    private const val ROUNDABOUT_EXIT_MAX = 10

    /** [drivingSide] 1 is Apple's left-hand driving. */
    fun icon(appleType: Int, drivingSide: Int): Int {
        val leftHand = drivingSide == 1
        if (appleType in 28..46) {
            val exit = appleType - 27
            return roundaboutExitIcon(exit, leftHand)
        }
        return when (appleType) {
            1, 20 -> LEFT
            2, 21 -> RIGHT
            47 -> SHARP_LEFT
            48 -> SHARP_RIGHT
            13, 22, 49, 52 -> SLIGHT_LEFT
            14, 23, 50, 53 -> SLIGHT_RIGHT
            4, 18, 19, 26 -> if (leftHand) U_TURN_RIGHT else U_TURN_LEFT
            6 -> ROUNDABOUT_ENTER
            7 -> ROUNDABOUT_EXIT
            10, 12, 24, 25, 27 -> DESTINATION
            3, 5, 8, 9, 11, 15, 16, 17, 51 -> STRAIGHT
            else -> NONE
        }
    }

    private fun roundaboutExitIcon(exit: Int, leftHand: Boolean): Int = when {
        exit in 1..4 -> (if (leftHand) ROUNDABOUT_4WAY_LHD else ROUNDABOUT_4WAY_RHD)[exit - 1]
        exit in 5..ROUNDABOUT_EXIT_MAX ->
            (if (leftHand) ROUNDABOUT_EXIT_5_LHD else ROUNDABOUT_EXIT_5_RHD) + exit - 5
        // Apple allows up to exit 19; no dedicated glyph past 10.
        else -> ROUNDABOUT_EXIT
    }
}
