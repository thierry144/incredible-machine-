package com.incrediblemachine.model

import com.incrediblemachine.engine.Ball
import com.incrediblemachine.engine.FanField
import com.incrediblemachine.engine.Goal
import com.incrediblemachine.engine.Peg
import com.incrediblemachine.engine.PhysicsWorld
import com.incrediblemachine.engine.Seesaw
import com.incrediblemachine.engine.Segment
import com.incrediblemachine.engine.Vec2
import kotlin.math.cos
import kotlin.math.sin

/**
 * A concrete placed object on the board. Scenery parts are [locked]; pieces the
 * player positions are not. On simulation start every part is compiled into the
 * corresponding [PhysicsWorld] bodies by [addTo].
 */
class Part(
    val type: PartType,
    var x: Float,
    var y: Float,
    var angle: Float = 0f,
    val locked: Boolean = false
) {
    /** Rough radius used for touch selection and for keeping parts on-board. */
    fun selectionRadius(): Float = when (type) {
        PartType.PLANK -> PartType.PLANK_HALF
        PartType.RAMP -> PartType.RAMP_HALF
        PartType.SEESAW -> PartType.SEESAW_HALF
        PartType.TRAMPOLINE -> PartType.TRAMPOLINE_HALF
        PartType.CONVEYOR_LEFT, PartType.CONVEYOR_RIGHT -> PartType.CONVEYOR_HALF
        PartType.FAN_UP, PartType.FAN_LEFT, PartType.FAN_RIGHT -> 70f
        PartType.GOAL -> 55f
        PartType.BOWLING_BALL -> PartType.BOWLING_RADIUS + 10f
        PartType.TENNIS_BALL -> PartType.TENNIS_RADIUS + 12f
        PartType.BALLOON -> PartType.BALLOON_RADIUS + 12f
        else -> 40f
    }

    fun contains(px: Float, py: Float): Boolean {
        val r = selectionRadius()
        val dx = px - x
        val dy = py - y
        return dx * dx + dy * dy <= r * r
    }

    private fun segEnds(half: Float): Pair<Vec2, Vec2> {
        val d = Vec2(cos(angle), sin(angle)) * half
        val c = Vec2(x, y)
        return Pair(c - d, c + d)
    }

    fun addTo(world: PhysicsWorld) {
        when (type) {
            PartType.WALL -> {
                val (a, b) = segEnds(halfForWall())
                world.segments.add(
                    Segment(a, b, restitution = 0.12f, friction = 0.12f,
                        thickness = 16f, color = COLOR_WALL)
                )
            }
            PartType.PLANK -> {
                val (a, b) = segEnds(PartType.PLANK_HALF)
                world.segments.add(
                    Segment(a, b, restitution = 0.18f, friction = 0.1f,
                        thickness = 12f, color = COLOR_WOOD)
                )
            }
            PartType.RAMP -> {
                val (a, b) = segEnds(PartType.RAMP_HALF)
                world.segments.add(
                    Segment(a, b, restitution = 0.14f, friction = 0.07f,
                        thickness = 12f, color = COLOR_WOOD)
                )
            }
            PartType.PEG -> {
                world.pegs.add(Peg(Vec2(x, y), PartType.PEG_RADIUS))
            }
            PartType.SEESAW -> {
                world.seesaws.add(
                    Seesaw(Vec2(x, y), PartType.SEESAW_HALF, angle = angle, spring = false)
                )
            }
            PartType.TRAMPOLINE -> {
                val (a, b) = segEnds(PartType.TRAMPOLINE_HALF)
                world.segments.add(
                    Segment(a, b, restitution = 1.15f, friction = 0.2f,
                        thickness = 12f, color = COLOR_TRAMPOLINE)
                )
            }
            PartType.CONVEYOR_LEFT -> addConveyor(world, -650f)
            PartType.CONVEYOR_RIGHT -> addConveyor(world, 650f)
            PartType.FAN_UP -> world.fans.add(
                FanField(x, y - PartType.FAN_H / 2f, PartType.FAN_W, PartType.FAN_H,
                    Vec2(0f, -1_150_000f))
            )
            PartType.FAN_LEFT -> world.fans.add(
                FanField(x - PartType.FAN_H / 2f, y, PartType.FAN_H, PartType.FAN_W,
                    Vec2(-900_000f, 0f))
            )
            PartType.FAN_RIGHT -> world.fans.add(
                FanField(x + PartType.FAN_H / 2f, y, PartType.FAN_H, PartType.FAN_W,
                    Vec2(900_000f, 0f))
            )
            PartType.BOWLING_BALL -> world.balls.add(
                Ball(Vec2(x, y), PartType.BOWLING_RADIUS, mass = 6f,
                    restitution = 0.2f, friction = 0.06f, color = COLOR_BOWLING,
                    label = "bowling")
            )
            PartType.TENNIS_BALL -> world.balls.add(
                Ball(Vec2(x, y), PartType.TENNIS_RADIUS, mass = 1.2f,
                    restitution = 0.5f, friction = 0.05f, color = COLOR_TENNIS,
                    label = "tennis")
            )
            PartType.BALLOON -> world.balls.add(
                Ball(Vec2(x, y), PartType.BALLOON_RADIUS, mass = 0.5f,
                    restitution = 0.35f, friction = 0.04f, color = COLOR_BALLOON,
                    gravityScale = -0.55f, label = "balloon")
            )
            PartType.TARGET -> {
                // A sensor-only ring the balloon can rise into (no blocking walls).
                world.goals.add(Goal(x, y, 90f, 90f, ring = true))
            }
            PartType.GOAL -> {
                // A catch-bin sitting on the given floor line (y): a tall right wall
                // stops the ball, a short left lip lets a rolling ball enter, and a
                // sensor pocket sits just above the floor. Forgiving to solve.
                val hw = PartType.GOAL_W / 2f
                world.goals.add(Goal(x, y - 32f, PartType.GOAL_W - 8f, 60f))
                // floor patch (grippy so the ball settles)
                world.segments.add(Segment(Vec2(x - hw, y), Vec2(x + hw, y),
                    restitution = 0.02f, friction = 0.9f, thickness = 10f, color = COLOR_GOAL))
                // tall right wall
                world.segments.add(Segment(Vec2(x + hw, y), Vec2(x + hw, y - 92f),
                    restitution = 0.02f, friction = 0.7f, thickness = 10f, color = COLOR_GOAL))
                // short left lip
                world.segments.add(Segment(Vec2(x - hw, y), Vec2(x - hw, y - 22f),
                    restitution = 0.02f, friction = 0.7f, thickness = 10f, color = COLOR_GOAL))
            }
        }
    }

    private fun addConveyor(world: PhysicsWorld, speed: Float) {
        val (a, b) = segEnds(PartType.CONVEYOR_HALF)
        world.segments.add(
            Segment(a, b, restitution = 0.05f, friction = 0.5f, surfaceSpeed = speed,
                thickness = 16f, color = COLOR_CONVEYOR)
        )
    }

    private fun halfForWall(): Float = 90f

    companion object {
        const val COLOR_WALL = 0xFF5A5F73.toInt()
        const val COLOR_WOOD = 0xFFB07C4B.toInt()
        const val COLOR_TRAMPOLINE = 0xFFE94F64.toInt()
        const val COLOR_CONVEYOR = 0xFF455A64.toInt()
        const val COLOR_GOAL = 0xFF66BB6A.toInt()
        const val COLOR_BOWLING = 0xFF37474F.toInt()
        const val COLOR_TENNIS = 0xFFCFE83C.toInt()
        const val COLOR_BALLOON = 0xFFEF6FB4.toInt()
    }
}
