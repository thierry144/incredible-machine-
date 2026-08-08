package com.incrediblemachine.model

import kotlin.math.PI

/**
 * The built-in puzzles. Coordinates are in design space (0..1280 x 0..612 play
 * area). Each level ships with locked scenery and a tray of pieces to place.
 *
 * Design rule: a [PartType.GOAL] cup is open at the top and closed on the other
 * three sides, so a ball must drop into it from above. A [PartType.TARGET] ring
 * is a sensor with no walls, used when an object (e.g. a balloon) must pass
 * through from any direction.
 */
object LevelBank {

    private val GOAL_Y = Layout.PLAY_BOTTOM   // the goal bin sits on the play floor

    val levels: List<Level> = listOf(
        level1(), level2(), level3(), level4(), level5()
    )

    // Level 1 — teach ramps: lay a downhill track that rolls the ball into the cup.
    private fun level1(): Level {
        val scenery = listOf(
            Part(PartType.BOWLING_BALL, 150f, 90f, locked = true),
            Part(PartType.GOAL, 1050f, GOAL_Y, locked = true)
        )
        val tray = listOf(
            TrayItem(PartType.RAMP, 5),
            TrayItem(PartType.PLANK, 2)
        )
        return Level(
            "1 · Premiers pas",
            "Fabrique une pente de rampes pour rouler jusqu'au seau.",
            scenery, tray
        )
    }

    // Level 2 — trampoline: launch the ball over a wall barrier into the bin.
    private fun level2(): Level {
        val scenery = listOf(
            Part(PartType.BOWLING_BALL, 120f, 90f, locked = true),
            Part(PartType.WALL, 130f, 300f, locked = true),                 // landing shelf
            Part(PartType.WALL, 720f, 522f, deg(90f), locked = true),       // vertical barrier
            Part(PartType.GOAL, 1050f, GOAL_Y, locked = true)
        )
        val tray = listOf(
            TrayItem(PartType.RAMP, 4),
            TrayItem(PartType.TRAMPOLINE, 2),
            TrayItem(PartType.PLANK, 2)
        )
        return Level(
            "2 · Rebond",
            "Franchis le mur : lance la boule avec un trampoline.",
            scenery, tray
        )
    }

    // Level 3 — a long descent to a far bin (seesaw available as a helper).
    private fun level3(): Level {
        val scenery = listOf(
            Part(PartType.BOWLING_BALL, 150f, 90f, locked = true),
            Part(PartType.GOAL, 1110f, GOAL_Y, locked = true)
        )
        val tray = listOf(
            TrayItem(PartType.RAMP, 6),
            TrayItem(PartType.SEESAW, 1),
            TrayItem(PartType.PLANK, 2),
            TrayItem(PartType.TRAMPOLINE, 1)
        )
        return Level(
            "3 · Longue descente",
            "Construis une longue pente jusqu'au seau, tout au fond.",
            scenery, tray
        )
    }

    // Level 4 — conveyor: tip the ball off the shelf onto belts running to the bin.
    private fun level4(): Level {
        val scenery = listOf(
            Part(PartType.BOWLING_BALL, 140f, 90f, locked = true),
            Part(PartType.WALL, 150f, 300f, locked = true),
            Part(PartType.GOAL, 1120f, GOAL_Y, locked = true)
        )
        val tray = listOf(
            TrayItem(PartType.RAMP, 3),
            TrayItem(PartType.CONVEYOR_RIGHT, 5),
            TrayItem(PartType.PLANK, 2)
        )
        return Level(
            "4 · Tapis roulant",
            "Fais tomber la boule sur les tapis qui filent vers le seau.",
            scenery, tray
        )
    }

    // Level 5 — fan + balloon: steer the rising balloon through the high ring.
    private fun level5(): Level {
        val scenery = listOf(
            Part(PartType.BALLOON, 200f, 540f, locked = true),
            Part(PartType.WALL, 200f, 585f, locked = true),     // floor under the balloon
            Part(PartType.TARGET, 1040f, 150f, locked = true)
        )
        val tray = listOf(
            TrayItem(PartType.FAN_RIGHT, 4),
            TrayItem(PartType.PLANK, 4),
            TrayItem(PartType.RAMP, 2)
        )
        return Level(
            "5 · Envol",
            "Guide le ballon qui monte à travers la cible avec les ventilateurs.",
            scenery, tray
        )
    }

    // Convenience for callers wanting radians from degrees.
    fun deg(d: Float): Float = (d * PI / 180.0).toFloat()
}
