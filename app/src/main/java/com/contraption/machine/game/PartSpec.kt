package com.contraption.machine.game

import com.contraption.machine.engine.BallKind

/**
 * Central table of sizes, physical constants and colours for every part type.
 * Colours are plain ARGB ints so this file stays free of Android imports and
 * the whole game layer remains JVM-testable.
 */
object PartSpec {

    // Canonical world dimensions (virtual units). The view letterboxes to fit.
    const val WORLD_W = 1600f
    const val WORLD_H = 900f

    // Plank-family half lengths / thickness.
    const val PLANK_HALF = 85f
    const val LONG_PLANK_HALF = 155f
    const val TRAMPOLINE_HALF = 78f
    const val CONVEYOR_HALF = 105f
    const val SEESAW_HALF = 130f

    const val PLANK_THICK = 11f
    const val TRAMPOLINE_THICK = 13f
    const val CONVEYOR_THICK = 15f
    const val SEESAW_THICK = 10f

    const val CONVEYOR_SPEED = 430f
    const val SEESAW_LIMIT = 0.5f

    // Fan wind field.
    const val FAN_DEPTH = 300f
    const val FAN_WIDTH = 150f
    const val FAN_FORCE = 3200f

    fun ballRadius(kind: BallKind): Float = when (kind) {
        BallKind.BOWLING -> 25f
        BallKind.BASKET -> 22f
        BallKind.TENNIS -> 15f
        BallKind.BALLOON -> 27f
        BallKind.GENERIC -> 22f
    }

    fun ballMass(kind: BallKind): Float = when (kind) {
        BallKind.BOWLING -> 8f
        BallKind.BASKET -> 2f
        BallKind.TENNIS -> 0.8f
        BallKind.BALLOON -> 0.4f
        BallKind.GENERIC -> 2f
    }

    fun ballRestitution(kind: BallKind): Float = when (kind) {
        BallKind.BOWLING -> 0.16f
        BallKind.BASKET -> 0.72f
        BallKind.TENNIS -> 0.6f
        BallKind.BALLOON -> 0.5f
        BallKind.GENERIC -> 0.4f
    }

    fun ballFriction(kind: BallKind): Float = when (kind) {
        BallKind.BOWLING -> 0.45f
        BallKind.BASKET -> 0.3f
        BallKind.TENNIS -> 0.35f
        BallKind.BALLOON -> 0.2f
        BallKind.GENERIC -> 0.35f
    }

    /** Maps a placeable ball part type to its ball kind. */
    fun kindOf(type: PartType, explicit: BallKind): BallKind = when (type) {
        PartType.BOWLING_BALL -> BallKind.BOWLING
        PartType.BASKETBALL -> BallKind.BASKET
        PartType.BALLOON -> BallKind.BALLOON
        PartType.START_BALL -> explicit
        else -> BallKind.GENERIC
    }

    // ---- Colours (ARGB) -----------------------------------------------------

    const val COL_PLANK = 0xFF9C6B3E.toInt()
    const val COL_PLANK_EDGE = 0xFF6E4A29.toInt()
    const val COL_TRAMPOLINE = 0xFF2ECC71.toInt()
    const val COL_CONVEYOR = 0xFF34495E.toInt()
    const val COL_CONVEYOR_BELT = 0xFFECC94B.toInt()
    const val COL_SEESAW = 0xFFB0855B.toInt()
    const val COL_SEESAW_PIVOT = 0xFF3A2A1A.toInt()
    const val COL_FAN = 0xFF7FB3D5.toInt()
    const val COL_WALL = 0xFF5D6D7E.toInt()
    const val COL_WALL_EDGE = 0xFF34404D.toInt()
    const val COL_GOAL = 0xFFF2A65A.toInt()

    fun ballColor(kind: BallKind): Int = when (kind) {
        BallKind.BOWLING -> 0xFF2C3E50.toInt()
        BallKind.BASKET -> 0xFFE67E22.toInt()
        BallKind.TENNIS -> 0xFFCDDC39.toInt()
        BallKind.BALLOON -> 0xFFE74C3C.toInt()
        BallKind.GENERIC -> 0xFF95A5A6.toInt()
    }
}
