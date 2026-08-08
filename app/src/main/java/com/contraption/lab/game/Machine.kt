package com.contraption.lab.game

import kotlin.math.cos
import kotlin.math.sin

/** Tunable physics constants (all in world units / seconds). */
object Phys {
    const val DT = 1f / 240f          // fixed simulation step
    const val MAX_FRAME = 0.05f       // clamp huge frame gaps (e.g. after a stall)
    const val SOLVER_ITERS = 3        // collision passes per substep

    const val GRAVITY = 2600f
    const val BALLOON_BUOYANCY = 4300f // upward accel applied to balloons
    const val AIR_DRAG = 0.15f         // per-second velocity damping for balloons
    const val MAX_SPEED = 6200f        // clamp to keep the sim stable

    const val BALL_R = 34f
    const val BALLOON_R = 46f
    const val PEG_R = 24f
    const val PLANK_RAD = 13f          // half-thickness of a plank capsule
    const val WALL_RAD = 34f           // half-thickness of a wall capsule
    const val SEESAW_RAD = 15f

    const val GOAL_W = 230f
    const val GOAL_H = 210f
    const val GOAL_WALL_RAD = 16f

    const val CONVEYOR_SPEED = 900f    // surface speed dragged along a conveyor
    const val FAN_STRENGTH = 5200f     // wind acceleration inside a fan region
    const val FAN_LENGTH = 620f        // reach of the wind
    const val FAN_WIDTH = 300f

    const val WIN_DWELL = 0.15f        // seconds a ball must sit in the goal to win
}

/** A dynamic body: marble or balloon. Static circles (pegs) use invMass = 0. */
class Circle(
    var pos: Vec2,
    val r: Float,
    val invMass: Float,
    val restitution: Float,
    val buoyant: Boolean,
    val type: PartType
) {
    var vel: Vec2 = Vec2.ZERO
    val startPos: Vec2 = pos
}

/** A static rounded bar (capsule): planks, walls, pegs, conveyors, goal walls. */
class Capsule(
    val a: Vec2,
    val b: Vec2,
    val rad: Float,
    val restitution: Float,
    val friction: Float,
    /** Surface drag speed along (b - a); 0 for a plain bar, non-zero for conveyors. */
    val conveyor: Float = 0f
)

/** A plank that pivots about a central axle, coupled to ball impacts by torque. */
class Seesaw(
    val pivot: Vec2,
    val halfLen: Float,
    val rad: Float,
    val restAngle: Float,
    val restitution: Float,
    val friction: Float
) {
    var angle: Float = restAngle
    var angVel: Float = 0f
    // Moment of inertia of a thin rod about its centre: I = (1/12) m L^2, m ~ 6.
    val invI: Float = 12f / (6f * (2f * halfLen) * (2f * halfLen))
    val maxDeflect = 0.7f // radians away from rest before the axle stops it
}

class FanField(val pos: Vec2, val dir: Vec2, val width: Float, val length: Float, val strength: Float)

class GoalZone(val pos: Vec2, val w: Float, val h: Float)

/**
 * The physics world. Rebuilt from a list of [Part]s each time the player hits
 * Play, then advanced with [step] until a ball is delivered to the goal.
 */
class Machine {
    val circles = ArrayList<Circle>()
    val capsules = ArrayList<Capsule>()
    val seesaws = ArrayList<Seesaw>()
    val fans = ArrayList<FanField>()
    var goal: GoalZone? = null

    var won = false
        private set
    private var goalDwell = 0f
    private var accumulator = 0f

    /** Build the runtime world from the current scene. */
    fun build(parts: List<Part>) {
        circles.clear(); capsules.clear(); seesaws.clear(); fans.clear()
        goal = null
        won = false; goalDwell = 0f; accumulator = 0f

        // Bounding walls so nothing escapes the board.
        val m = Phys.WALL_RAD
        addWall(Vec2(-m, 0f), Vec2(-m, World.H))                 // left
        addWall(Vec2(World.W + m, 0f), Vec2(World.W + m, World.H)) // right
        addWall(Vec2(0f, World.H + m), Vec2(World.W, World.H + m)) // floor
        addWall(Vec2(0f, -m), Vec2(World.W, -m))                 // ceiling

        for (p in parts) {
            when (p.type) {
                PartType.BALL -> circles.add(
                    Circle(p.pos, Phys.BALL_R, 1f, 0.28f, false, PartType.BALL)
                )
                PartType.BALLOON -> circles.add(
                    Circle(p.pos, Phys.BALLOON_R, 1f, 0.2f, true, PartType.BALLOON)
                )
                PartType.PEG -> circles.add(
                    Circle(p.pos, Phys.PEG_R, 0f, 0.4f, false, PartType.PEG)
                )
                PartType.PLANK -> capsules.add(barCapsule(p, Phys.PLANK_RAD, 0.010f, 0.32f))
                PartType.WALL -> capsules.add(barCapsule(p, Phys.WALL_RAD, 0.030f, 0.22f))
                PartType.TRAMPOLINE -> capsules.add(barCapsule(p, Phys.PLANK_RAD, 0.008f, 1.35f))
                PartType.CONVEYOR -> capsules.add(
                    barCapsule(p, Phys.PLANK_RAD, 0.30f, 0.25f, Phys.CONVEYOR_SPEED)
                )
                PartType.SEESAW -> seesaws.add(
                    Seesaw(p.pos, p.length / 2f, Phys.SEESAW_RAD, p.angle, 0.35f, 0.45f)
                )
                PartType.FAN -> {
                    val dir = Vec2(cos(p.angle), sin(p.angle))
                    fans.add(FanField(p.pos, dir, Phys.FAN_WIDTH, Phys.FAN_LENGTH, Phys.FAN_STRENGTH))
                }
                PartType.GOAL -> buildGoal(p)
            }
        }
    }

    private fun addWall(a: Vec2, b: Vec2) =
        capsules.add(Capsule(a, b, Phys.WALL_RAD, 0.28f, 0.06f))

    private fun barCapsule(
        p: Part, rad: Float, friction: Float, restitution: Float, conveyor: Float = 0f
    ): Capsule {
        val dir = Vec2(cos(p.angle), sin(p.angle))
        val half = dir * (p.length / 2f)
        return Capsule(p.pos - half, p.pos + half, rad, restitution, friction, conveyor)
    }

    private fun buildGoal(p: Part) {
        val hw = Phys.GOAL_W / 2f
        val hh = Phys.GOAL_H / 2f
        val c = p.pos
        val r = Phys.GOAL_WALL_RAD
        // A U-shaped cup: left wall, right wall, floor. Open at the top.
        // Low restitution so a delivered marble settles instead of bouncing out.
        capsules.add(Capsule(Vec2(c.x - hw, c.y - hh), Vec2(c.x - hw, c.y + hh), r, 0.18f, 0.04f))
        capsules.add(Capsule(Vec2(c.x + hw, c.y - hh), Vec2(c.x + hw, c.y + hh), r, 0.18f, 0.04f))
        capsules.add(Capsule(Vec2(c.x - hw, c.y + hh), Vec2(c.x + hw, c.y + hh), r, 0.14f, 0.06f))
        goal = GoalZone(c, Phys.GOAL_W - 2 * r, Phys.GOAL_H)
    }

    /** Advance the world by a real frame delta, using a fixed-step accumulator. */
    fun step(frameDt: Float) {
        if (won) return
        accumulator += frameDt.coerceAtMost(Phys.MAX_FRAME)
        while (accumulator >= Phys.DT) {
            substep(Phys.DT)
            accumulator -= Phys.DT
        }
    }

    private fun substep(dt: Float) {
        // 1. Integrate dynamic bodies.
        for (c in circles) {
            if (c.invMass == 0f) continue
            var acc = Vec2(0f, Phys.GRAVITY)
            if (c.buoyant) acc = Vec2(0f, Phys.GRAVITY - Phys.BALLOON_BUOYANCY)
            for (f in fans) if (inFan(f, c.pos)) acc = acc + f.dir * f.strength
            var v = c.vel + acc * dt
            if (c.buoyant) v = v * (1f - Phys.AIR_DRAG * dt)
            val sp = v.length()
            if (sp > Phys.MAX_SPEED) v = v * (Phys.MAX_SPEED / sp)
            c.vel = v
            c.pos = c.pos + c.vel * dt
        }

        // 2. Collision response, applied ONCE (bounce + friction on each contact).
        //    Applying friction only once per substep is what lets marbles actually
        //    roll — repeating it every iteration would grind them to a halt.
        val n = circles.size
        for (c in circles) {
            if (c.invMass == 0f) continue
            for (cap in capsules) resolveCircleCapsule(c, cap, applyVelocity = true)
            for (s in seesaws) resolveCircleSeesaw(c, s)
        }
        for (i in 0 until n) for (j in i + 1 until n)
            resolveCirclePair(circles[i], circles[j], applyVelocity = true)

        // 3. Extra position-only relaxation passes for stable stacking/resting.
        repeat(Phys.SOLVER_ITERS) {
            for (c in circles) {
                if (c.invMass == 0f) continue
                for (cap in capsules) resolveCircleCapsule(c, cap, applyVelocity = false)
            }
            for (i in 0 until n) for (j in i + 1 until n)
                resolveCirclePair(circles[i], circles[j], applyVelocity = false)
        }

        // 4. Integrate seesaw rotation.
        for (s in seesaws) integrateSeesaw(s, dt)

        // 5. Win check.
        checkGoal(dt)
    }

    private fun inFan(f: FanField, p: Vec2): Boolean {
        val rel = p - f.pos
        val along = rel.dot(f.dir)
        val across = rel.dot(f.dir.perp())
        return along in 0f..f.length && across >= -f.width / 2f && across <= f.width / 2f
    }

    private fun resolveCircleCapsule(c: Circle, cap: Capsule, applyVelocity: Boolean) {
        val d = Vec2.closestOnSegment(c.pos, cap.a, cap.b)
        val delta = c.pos - d
        val dist = delta.length()
        val pen = c.r + cap.rad - dist
        if (pen <= 0f) return

        val n = if (dist > 1e-4f) delta * (1f / dist) else Vec2(0f, -1f)
        c.pos = c.pos + n * pen
        if (!applyVelocity) return

        val tang = (cap.b - cap.a).normalized()
        val surf = tang * cap.conveyor
        val rel = c.vel - surf
        val vn = rel.dot(n)
        if (vn < 0f) {
            // Normal bounce.
            c.vel = c.vel - n * ((1f + cap.restitution) * vn)
            // Friction / conveyor drag pulls tangential velocity toward the surface.
            val relT = (c.vel - surf).dot(tang)
            c.vel = c.vel - tang * (relT * cap.friction)
        }
    }

    private fun resolveCirclePair(a: Circle, b: Circle, applyVelocity: Boolean) {
        if (a.invMass == 0f && b.invMass == 0f) return
        val delta = b.pos - a.pos
        val dist = delta.length()
        val target = a.r + b.r
        if (dist >= target) return

        val n = if (dist > 1e-4f) delta * (1f / dist) else Vec2(0f, -1f)
        val pen = target - dist
        val invSum = a.invMass + b.invMass
        a.pos = a.pos - n * (pen * (a.invMass / invSum))
        b.pos = b.pos + n * (pen * (b.invMass / invSum))
        if (!applyVelocity) return

        val rv = b.vel - a.vel
        val vn = rv.dot(n)
        if (vn < 0f) {
            val e = minOf(a.restitution, b.restitution)
            val j = -(1f + e) * vn / invSum
            a.vel = a.vel - n * (j * a.invMass)
            b.vel = b.vel + n * (j * b.invMass)
        }
    }

    private fun resolveCircleSeesaw(c: Circle, s: Seesaw) {
        val dir = Vec2(cos(s.angle), sin(s.angle))
        val a = s.pivot - dir * s.halfLen
        val b = s.pivot + dir * s.halfLen
        val d = Vec2.closestOnSegment(c.pos, a, b)
        val delta = c.pos - d
        val dist = delta.length()
        val pen = c.r + s.rad - dist
        if (pen <= 0f) return

        val n = if (dist > 1e-4f) delta * (1f / dist) else Vec2(0f, -1f)
        c.pos = c.pos + n * pen // push the ball out; the axle carries the plank

        val rC = d - s.pivot
        val surfVel = Vec2(-s.angVel * rC.y, s.angVel * rC.x)
        val relN = (c.vel - surfVel).dot(n)
        if (relN < 0f) {
            val rn = rC.cross(n)
            val denom = c.invMass + rn * rn * s.invI
            if (denom <= 0f) return
            val jn = -(1f + s.restitution) * relN / denom
            c.vel = c.vel + n * (jn * c.invMass)
            s.angVel += rC.cross(n * jn) * s.invI

            // Friction along the plank surface.
            val t = n.perp()
            val relT = (c.vel - surfVel).dot(t)
            val rt = rC.cross(t)
            val denomT = c.invMass + rt * rt * s.invI
            if (denomT > 0f) {
                var jt = -relT / denomT
                val maxF = s.friction * kotlin.math.abs(jn)
                jt = jt.coerceIn(-maxF, maxF)
                c.vel = c.vel + t * (jt * c.invMass)
                s.angVel += rC.cross(t * jt) * s.invI
            }
        }
    }

    private fun integrateSeesaw(s: Seesaw, dt: Float) {
        // Mild restoring spring toward the rest angle + damping, so it settles.
        s.angVel += -3.5f * (s.angle - s.restAngle) * dt
        s.angVel *= (1f - 1.2f * dt)
        s.angle += s.angVel * dt
        val lo = s.restAngle - s.maxDeflect
        val hi = s.restAngle + s.maxDeflect
        if (s.angle < lo) { s.angle = lo; if (s.angVel < 0f) s.angVel = 0f }
        if (s.angle > hi) { s.angle = hi; if (s.angVel > 0f) s.angVel = 0f }
    }

    private fun checkGoal(dt: Float) {
        val g = goal ?: return
        var inside = false
        for (c in circles) {
            if (c.type != PartType.BALL) continue
            val dx = kotlin.math.abs(c.pos.x - g.pos.x)
            val dy = kotlin.math.abs(c.pos.y - g.pos.y)
            if (dx <= g.w / 2f && dy <= g.h / 2f) { inside = true; break }
        }
        if (inside) {
            goalDwell += dt
            if (goalDwell >= Phys.WIN_DWELL) won = true
        } else {
            goalDwell = 0f
        }
    }
}
