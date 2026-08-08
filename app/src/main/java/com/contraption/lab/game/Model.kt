package com.contraption.lab.game

/**
 * Logical design resolution. Everything (levels, physics) is authored in this
 * fixed portrait space and letter-boxed onto the real screen at render time.
 */
object World {
    const val W = 1080f
    const val H = 1920f
}

enum class PartType {
    BALL,        // dynamic marble, obeys gravity — the thing you usually must deliver
    BALLOON,     // dynamic, floats upward, can lift/push things
    PLANK,       // thin static bar, rotatable — the workhorse for building ramps
    WALL,        // thick static block
    PEG,         // small round static obstacle
    CONVEYOR,    // static bar whose surface drags objects along it
    FAN,         // blows a directional wind over a region
    SEESAW,      // a plank that pivots on a central axle
    TRAMPOLINE,  // static bar with very high bounce
    GOAL         // the target cup; deliver a BALL here to win
}

/**
 * A single placed object. The same class is used for level-authored parts and
 * for parts the player drags in from the tray.
 *
 * @param pos    centre of the object, in world units
 * @param angle  orientation in radians (planks, conveyors, fans, seesaws)
 * @param length long axis of bar-like parts, in world units
 * @param movable whether the player may reposition it in edit mode
 * @param rotatable whether the player may rotate it in edit mode
 * @param trayIndex if >= 0, the tray slot this part was drawn from (for refunds)
 */
class Part(
    val type: PartType,
    var pos: Vec2,
    var angle: Float = 0f,
    var length: Float = 240f,
    var movable: Boolean = true,
    var rotatable: Boolean = true,
    var trayIndex: Int = -1
) {
    fun copy(): Part =
        Part(type, pos, angle, length, movable, rotatable, trayIndex)
}

/** A tray slot: a part type the player may place a limited number of times. */
class TrayItem(val type: PartType, val total: Int) {
    var used: Int = 0
    val remaining: Int get() = total - used
}

/**
 * A puzzle. [fixedParts] are authored into the scene (some movable, some not);
 * [tray] is the palette of parts the player adds; the win condition is a BALL
 * reaching the single GOAL part.
 */
class Level(
    val name: String,
    val hint: String,
    val fixedParts: List<Part>,
    val tray: List<TrayItem>
)
