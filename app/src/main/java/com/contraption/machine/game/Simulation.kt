package com.contraption.machine.game

import com.contraption.machine.engine.Ball
import com.contraption.machine.engine.FanField
import com.contraption.machine.engine.Goal
import com.contraption.machine.engine.Rect
import com.contraption.machine.engine.Seesaw
import com.contraption.machine.engine.Segment
import com.contraption.machine.engine.SurfaceKind
import com.contraption.machine.engine.Vec2
import com.contraption.machine.engine.World
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Bridges the authoring model ([Part] list) to the physics [World].
 * Build once when the player presses Play; discard when they reset.
 */
class Simulation(parts: List<Part>) {

    val world = World()

    private val ballByPart = HashMap<Int, Ball>()
    private val seesawByPart = HashMap<Int, Seesaw>()

    val solved: Boolean get() = world.solved

    init {
        addBorders()

        var anyTarget = false
        for (p in parts) {
            when (p.type) {
                PartType.PLANK, PartType.LONG_PLANK -> addPlank(p)
                PartType.TRAMPOLINE -> addTrampoline(p)
                PartType.CONVEYOR -> addConveyor(p)
                PartType.SEESAW -> addSeesaw(p)
                PartType.FAN -> addFan(p)
                PartType.WALL -> addWall(p)
                PartType.GOAL -> addGoal(p)
                PartType.BOWLING_BALL, PartType.BASKETBALL,
                PartType.BALLOON, PartType.START_BALL -> {
                    if (addBall(p)) anyTarget = true
                }
            }
        }
        // If the level tagged a specific target ball, only that ball wins.
        world.requireTargetBall = anyTarget
    }

    fun step(dt: Float) = world.step(dt)

    // ---- Render bridge ------------------------------------------------------

    fun renderPos(part: Part): Vec2 = ballByPart[part.id]?.pos ?: part.pos

    fun renderAngleDeg(part: Part): Float {
        val s = seesawByPart[part.id] ?: return part.angleDeg
        return Math.toDegrees(s.angle.toDouble()).toFloat()
    }

    // ---- Builders -----------------------------------------------------------

    private fun addBorders() {
        val w = PartSpec.WORLD_W
        val h = PartSpec.WORLD_H
        val t = 10f
        fun ground(a: Vec2, b: Vec2) = world.segments.add(
            Segment(a, b, restitution = 0.2f, friction = 0.6f, halfThickness = t, kind = SurfaceKind.GROUND)
        )
        ground(Vec2(0f, h), Vec2(w, h))   // floor
        ground(Vec2(0f, 0f), Vec2(0f, h)) // left
        ground(Vec2(w, 0f), Vec2(w, h))   // right
        ground(Vec2(0f, 0f), Vec2(w, 0f)) // ceiling
    }

    private fun dirOf(part: Part): Vec2 {
        val r = Math.toRadians(part.angleDeg.toDouble())
        return Vec2(cos(r).toFloat(), sin(r).toFloat())
    }

    private fun addBeam(part: Part, half: Float, thick: Float, rest: Float, fric: Float,
                        belt: Float, kind: SurfaceKind) {
        val d = dirOf(part)
        val a = part.pos - d * half
        val b = part.pos + d * half
        world.segments.add(Segment(a, b, rest, fric, thick, belt, kind))
    }

    private fun addPlank(part: Part) {
        val half = if (part.type == PartType.LONG_PLANK) PartSpec.LONG_PLANK_HALF else PartSpec.PLANK_HALF
        addBeam(part, half, PartSpec.PLANK_THICK, 0.25f, 0.55f, 0f, SurfaceKind.PLANK)
    }

    private fun addTrampoline(part: Part) {
        addBeam(part, PartSpec.TRAMPOLINE_HALF, PartSpec.TRAMPOLINE_THICK, 1.5f, 0.3f, 0f, SurfaceKind.TRAMPOLINE)
    }

    private fun addConveyor(part: Part) {
        val speed = if (part.reversed) -PartSpec.CONVEYOR_SPEED else PartSpec.CONVEYOR_SPEED
        addBeam(part, PartSpec.CONVEYOR_HALF, PartSpec.CONVEYOR_THICK, 0.1f, 0.95f, speed, SurfaceKind.CONVEYOR)
    }

    private fun addSeesaw(part: Part) {
        val angle = Math.toRadians(part.angleDeg.toDouble()).toFloat()
        val s = Seesaw(
            pivot = part.pos,
            angle = angle,
            halfLength = PartSpec.SEESAW_HALF,
            minAngle = angle - PartSpec.SEESAW_LIMIT,
            maxAngle = angle + PartSpec.SEESAW_LIMIT,
            halfThickness = PartSpec.SEESAW_THICK,
        )
        world.seesaws.add(s)
        seesawByPart[part.id] = s
    }

    private fun addFan(part: Part) {
        // angleDeg: 0 = blow up, 90 = right, 180 = down, 270 = left.
        val r = Math.toRadians(part.angleDeg.toDouble())
        val dir = Vec2(sin(r).toFloat(), -cos(r).toFloat())
        val perp = dir.perp()
        val hw = PartSpec.FAN_WIDTH * 0.5f
        val depth = PartSpec.FAN_DEPTH
        val c0 = part.pos + perp * hw
        val c1 = part.pos - perp * hw
        val c2 = c0 + dir * depth
        val c3 = c1 + dir * depth
        val minX = min(min(c0.x, c1.x), min(c2.x, c3.x))
        val maxX = max(max(c0.x, c1.x), max(c2.x, c3.x))
        val minY = min(min(c0.y, c1.y), min(c2.y, c3.y))
        val maxY = max(max(c0.y, c1.y), max(c2.y, c3.y))
        world.fans.add(FanField(Rect(minX, minY, maxX, maxY), dir * PartSpec.FAN_FORCE))
    }

    private fun addWall(part: Part) {
        val hw = part.w * 0.5f
        val hh = part.h * 0.5f
        val r = Math.toRadians(part.angleDeg.toDouble())
        val cs = cos(r).toFloat()
        val sn = sin(r).toFloat()
        fun corner(sx: Float, sy: Float): Vec2 {
            val lx = sx * hw
            val ly = sy * hh
            return Vec2(part.pos.x + lx * cs - ly * sn, part.pos.y + lx * sn + ly * cs)
        }
        val tl = corner(-1f, -1f)
        val tr = corner(1f, -1f)
        val br = corner(1f, 1f)
        val bl = corner(-1f, 1f)
        fun edge(a: Vec2, b: Vec2) = world.segments.add(
            Segment(a, b, restitution = 0.2f, friction = 0.6f, halfThickness = 4f, kind = SurfaceKind.WALL)
        )
        edge(tl, tr); edge(tr, br); edge(br, bl); edge(bl, tl)
    }

    private fun addGoal(part: Part) {
        val hw = part.w * 0.5f
        val hh = part.h * 0.5f
        val region = Rect(part.pos.x - hw, part.pos.y - hh, part.pos.x + hw, part.pos.y + hh)
        world.goal = Goal(region)
        // Bucket walls: open top, solid bottom + sides.
        val t = 6f
        val bl = Vec2(part.pos.x - hw, part.pos.y + hh)
        val br = Vec2(part.pos.x + hw, part.pos.y + hh)
        val tl = Vec2(part.pos.x - hw, part.pos.y - hh)
        val tr = Vec2(part.pos.x + hw, part.pos.y - hh)
        fun bucket(a: Vec2, b: Vec2) = world.segments.add(
            Segment(a, b, restitution = 0.1f, friction = 0.7f, halfThickness = t, kind = SurfaceKind.BUCKET)
        )
        bucket(bl, br) // bottom
        bucket(tl, bl) // left
        bucket(tr, br) // right
    }

    /** Returns true if this ball is a required target. */
    private fun addBall(part: Part): Boolean {
        val kind = PartSpec.kindOf(part.type, part.kind)
        val buoy = if (kind == com.contraption.machine.engine.BallKind.BALLOON) 4200f else 0f
        val drag = if (kind == com.contraption.machine.engine.BallKind.BALLOON) 2.4f else 0f
        val ball = Ball(
            pos = part.pos,
            radius = PartSpec.ballRadius(kind),
            mass = PartSpec.ballMass(kind),
            restitution = PartSpec.ballRestitution(kind),
            friction = PartSpec.ballFriction(kind),
            kind = kind,
            buoyancy = buoy,
            drag = drag,
            target = part.target,
        )
        world.balls.add(ball)
        ballByPart[part.id] = ball
        return part.target
    }
}
