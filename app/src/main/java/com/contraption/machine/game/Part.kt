package com.contraption.machine.game

import com.contraption.machine.engine.BallKind
import com.contraption.machine.engine.Vec2

/** Every kind of object that can appear on the board. */
enum class PartType {
    // Player tools
    PLANK,          // short rotatable ramp
    LONG_PLANK,     // long rotatable ramp
    TRAMPOLINE,     // bouncy ramp
    CONVEYOR,       // motorised belt (direction via [Part.reversed])
    FAN,            // wind emitter (direction via [Part.angleDeg] in 90° steps)
    SEESAW,         // pivoting lever
    BOWLING_BALL,   // heavy ball
    BASKETBALL,     // bouncy ball
    BALLOON,        // rises

    // Level furniture (usually fixed)
    WALL,           // solid rectangle (uses w/h)
    GOAL,           // target bucket (uses w/h)
    START_BALL;     // a ball supplied by the level (kind via [Part.kind])

    val isBall: Boolean
        get() = this == BOWLING_BALL || this == BASKETBALL || this == BALLOON || this == START_BALL

    val isRotatable: Boolean
        get() = this == PLANK || this == LONG_PLANK || this == TRAMPOLINE ||
            this == CONVEYOR || this == FAN || this == SEESAW

    val label: String
        get() = when (this) {
            PLANK -> "Planche"
            LONG_PLANK -> "Longue planche"
            TRAMPOLINE -> "Trampoline"
            CONVEYOR -> "Tapis"
            FAN -> "Ventilo"
            SEESAW -> "Bascule"
            BOWLING_BALL -> "Boule"
            BASKETBALL -> "Ballon"
            BALLOON -> "Baudruche"
            WALL -> "Mur"
            GOAL -> "Objectif"
            START_BALL -> "Balle"
        }
}

/**
 * A single object placed on the board. Positions/angles here are the *build-time*
 * (authoring) state; the running simulation reads from these to spawn bodies and
 * writes live positions back to a separate runtime map (see Simulation).
 */
class Part(
    val type: PartType,
    var pos: Vec2,
    var angleDeg: Float = 0f,
    /** Whether the player may drag/rotate/delete this part during build. */
    val movable: Boolean = true,
    // Optional geometry (mainly for level furniture).
    val w: Float = 0f,
    val h: Float = 0f,
    /** Conveyor belt direction flip. */
    var reversed: Boolean = false,
    /** For balls: what kind of ball. */
    val kind: BallKind = BallKind.GENERIC,
    /** For balls: is this the one that must reach the goal? */
    val target: Boolean = false,
    val id: Int = nextId(),
) {
    companion object {
        private var counter = 0
        fun nextId(): Int = counter++
    }
}
