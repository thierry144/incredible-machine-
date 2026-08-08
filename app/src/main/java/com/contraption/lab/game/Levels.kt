package com.contraption.lab.game

import kotlin.math.PI

/** The built-in puzzle set, ordered from gentle to fiendish. */
object Levels {

    private fun ball(x: Float, y: Float) =
        Part(PartType.BALL, Vec2(x, y), movable = false, rotatable = false)

    private fun goal(x: Float, y: Float) =
        Part(PartType.GOAL, Vec2(x, y), movable = false, rotatable = false)

    private fun wall(x: Float, y: Float, len: Float, angle: Float = 0f) =
        Part(PartType.WALL, Vec2(x, y), angle = angle, length = len, movable = false, rotatable = false)

    private fun peg(x: Float, y: Float) =
        Part(PartType.PEG, Vec2(x, y), movable = false, rotatable = false)

    val all: List<Level> = listOf(

        // ---------------------------------------------------------------
        Level(
            name = "1 · First Drop",
            hint = "Drop a plank to make a ramp and roll the marble into the cup.",
            fixedParts = listOf(
                ball(220f, 320f),
                wall(220f, 430f, 320f),          // little ledge under the marble
                goal(860f, 1640f)
            ),
            tray = listOf(
                TrayItem(PartType.PLANK, 3)
            )
        ),

        // ---------------------------------------------------------------
        Level(
            name = "2 · Over the Wall",
            hint = "A wall blocks the way. Bridge it, or bounce over it.",
            fixedParts = listOf(
                ball(200f, 300f),
                wall(200f, 400f, 300f),
                wall(560f, 1250f, 520f, angle = (PI / 2).toFloat()), // tall vertical wall
                goal(880f, 1660f)
            ),
            tray = listOf(
                TrayItem(PartType.PLANK, 3),
                TrayItem(PartType.TRAMPOLINE, 1)
            )
        ),

        // ---------------------------------------------------------------
        Level(
            name = "3 · Windfall",
            hint = "Gravity pulls left. Use the fan to push the marble across the gap.",
            fixedParts = listOf(
                ball(240f, 300f),
                wall(240f, 400f, 320f),
                peg(540f, 1000f),
                goal(880f, 1300f)
            ),
            tray = listOf(
                TrayItem(PartType.FAN, 1),
                TrayItem(PartType.PLANK, 2)
            )
        ),

        // ---------------------------------------------------------------
        Level(
            name = "4 · Seesaw",
            hint = "Land the marble on the seesaw to flip it toward the goal.",
            fixedParts = listOf(
                ball(200f, 260f),
                wall(200f, 360f, 300f),
                Part(PartType.SEESAW, Vec2(600f, 1180f), length = 520f,
                    movable = false, rotatable = false),
                wall(600f, 1300f, 60f),          // the axle post under the seesaw
                goal(940f, 1680f)
            ),
            tray = listOf(
                TrayItem(PartType.PLANK, 3)
            )
        ),

        // ---------------------------------------------------------------
        Level(
            name = "5 · Conveyor Line",
            hint = "The belt runs one way — angle your ramps so the marble reaches it.",
            fixedParts = listOf(
                ball(180f, 300f),
                wall(180f, 400f, 300f),
                Part(PartType.CONVEYOR, Vec2(560f, 900f), length = 640f,
                    movable = false, rotatable = false),
                peg(880f, 1200f),
                goal(300f, 1660f)
            ),
            tray = listOf(
                TrayItem(PartType.PLANK, 2),
                TrayItem(PartType.TRAMPOLINE, 1)
            )
        ),

        // ---------------------------------------------------------------
        Level(
            name = "6 · Grand Tour",
            hint = "Chain it all: ramp onto the seesaw, ride the belt, drop into the cup.",
            fixedParts = listOf(
                ball(170f, 260f),
                wall(170f, 360f, 300f),
                Part(PartType.SEESAW, Vec2(470f, 720f), length = 460f,
                    movable = false, rotatable = false),
                wall(470f, 840f, 60f),                     // seesaw axle post
                Part(PartType.CONVEYOR, Vec2(770f, 1140f), length = 520f,
                    movable = false, rotatable = false),   // belt runs to the right
                peg(300f, 980f),
                goal(940f, 1660f)
            ),
            tray = listOf(
                TrayItem(PartType.PLANK, 3),
                TrayItem(PartType.TRAMPOLINE, 1),
                TrayItem(PartType.BALLOON, 1)              // optional: a floating bumper
            )
        )
    )
}
