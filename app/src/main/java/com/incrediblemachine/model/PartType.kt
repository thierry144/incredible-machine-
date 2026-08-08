package com.incrediblemachine.model

/**
 * Every kind of object that can exist on the board — both the locked scenery
 * defined by a level and the pieces the player drags from the tray.
 *
 * All geometry is expressed in the fixed design space (1280 x 720); [GameView]
 * scales that to the physical screen.
 */
enum class PartType(
    val title: String,
    val rotatable: Boolean,
    val isBall: Boolean
) {
    // --- Structural (static) ---
    WALL("Mur", rotatable = false, isBall = false),
    PLANK("Planche", rotatable = true, isBall = false),
    RAMP("Rampe", rotatable = true, isBall = false),
    PEG("Plot", rotatable = false, isBall = false),

    // --- Mechanisms ---
    SEESAW("Bascule", rotatable = false, isBall = false),
    CONVEYOR_LEFT("Tapis ←", rotatable = false, isBall = false),
    CONVEYOR_RIGHT("Tapis →", rotatable = false, isBall = false),
    TRAMPOLINE("Trampoline", rotatable = true, isBall = false),
    FAN_UP("Ventilo ↑", rotatable = false, isBall = false),
    FAN_LEFT("Ventilo ←", rotatable = false, isBall = false),
    FAN_RIGHT("Ventilo →", rotatable = false, isBall = false),

    // --- Dynamic bodies ---
    BOWLING_BALL("Boule lourde", rotatable = false, isBall = true),
    TENNIS_BALL("Balle", rotatable = false, isBall = true),
    BALLOON("Ballon", rotatable = false, isBall = true),

    // --- Objective ---
    GOAL("Objectif", rotatable = false, isBall = false),
    TARGET("Cible", rotatable = false, isBall = false);

    companion object {
        // Shared geometry constants (design units).
        const val PLANK_HALF = 70f
        const val RAMP_HALF = 82f
        const val SEESAW_HALF = 95f
        const val TRAMPOLINE_HALF = 55f
        const val CONVEYOR_HALF = 80f
        const val PEG_RADIUS = 12f

        const val BOWLING_RADIUS = 22f
        const val TENNIS_RADIUS = 15f
        const val BALLOON_RADIUS = 20f

        const val FAN_W = 90f
        const val FAN_H = 150f
        const val GOAL_W = 90f
        const val GOAL_H = 70f
    }
}
