package com.incrediblemachine.engine

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A small custom 2D physics world tailored to marble-run puzzles: circular
 * dynamic bodies (balls) colliding with static segments, pegs and freely
 * pivoting seesaws, plus fan force-fields and goal sensors.
 *
 * The integrator is semi-implicit Euler run over several substeps per frame for
 * stability. Collisions are resolved with sequential impulses.
 */
class PhysicsWorld(
    var width: Float,
    var height: Float,
    val gravity: Vec2 = Vec2(0f, 2400f)
) {
    val balls = ArrayList<Ball>()
    val segments = ArrayList<Segment>()
    val pegs = ArrayList<Peg>()
    val seesaws = ArrayList<Seesaw>()
    val fans = ArrayList<FanField>()
    val goals = ArrayList<Goal>()

    private val substeps = 8
    private val maxSpeed = 5000f
    private val angularDamping = 1.2f

    /** Set true by [step] as soon as a ball reaches any goal. */
    var solved = false
        private set

    fun clearDynamics() {
        balls.clear()
        solved = false
    }

    fun step(dt: Float) {
        val h = dt / substeps
        repeat(substeps) { substep(h) }
    }

    private fun substep(h: Float) {
        // 1. Integrate forces + positions for balls.
        for (ball in balls) {
            if (!ball.alive) continue
            var acc = gravity * ball.gravityScale
            for (fan in fans) {
                if (fan.contains(ball.pos)) {
                    acc += fan.force * ball.invMass
                }
            }
            ball.vel += acc * h
            clampSpeed(ball)
            ball.pos += ball.vel * h
        }

        // 2. Integrate seesaw rotation (restoring spring + damping).
        for (s in seesaws) {
            s.angVel += s.restoringTorque() * s.invInertia * h
            s.angVel -= s.angVel * min(1f, angularDamping * h)
            s.angle += s.angVel * h
            s.clampAngle()
        }

        // 3. Resolve collisions.
        for (ball in balls) {
            if (!ball.alive) continue
            for (seg in segments) resolveBallSegment(ball, seg)
            for (peg in pegs) resolveBallPeg(ball, peg)
            for (s in seesaws) resolveBallSeesaw(ball, s)
        }
        resolveBallBall()

        // 4. World bounds cleanup + goal check.
        for (ball in balls) {
            if (!ball.alive) continue
            if (ball.pos.y > height + 400f || ball.pos.x < -400f || ball.pos.x > width + 400f) {
                ball.alive = false
                continue
            }
            for (goal in goals) {
                if (goal.contains(ball.pos)) solved = true
            }
        }
    }

    private fun clampSpeed(ball: Ball) {
        val sp = ball.vel.length()
        if (sp > maxSpeed) ball.vel = ball.vel * (maxSpeed / sp)
    }

    private fun resolveBallSegment(ball: Ball, seg: Segment) {
        val cp = seg.closestPoint(ball.pos)
        val delta = ball.pos - cp
        val dist = delta.length()
        if (dist >= ball.radius) return

        val n = if (dist > 1e-4f) delta / dist else seg.dir.perp()
        val penetration = ball.radius - dist
        ball.pos += n * penetration

        // Surface (belt) velocity along the segment.
        val surfVel = seg.dir * seg.surfaceSpeed
        val rv = ball.vel - surfVel
        val vn = rv.dot(n)
        if (vn < 0f) {
            val e = max(ball.restitution, seg.restitution)
            val jn = -(1f + e) * vn
            ball.vel += n * jn

            // Coulomb friction along the tangent.
            val t = n.perp()
            val vt = (ball.vel - surfVel).dot(t)
            val mu = (ball.friction + seg.friction) * 0.5f
            val jt = (-vt).coerceIn(-mu * abs(jn), mu * abs(jn))
            ball.vel += t * jt
        }

        // A conveyor belt carries a resting ball toward its surface speed.
        if (seg.surfaceSpeed != 0f) {
            val t = seg.dir
            val cur = ball.vel.dot(t)
            ball.vel += t * ((seg.surfaceSpeed - cur) * 0.18f)
        }
    }

    private fun resolveBallPeg(ball: Ball, peg: Peg) {
        val delta = ball.pos - peg.pos
        val dist = delta.length()
        val minDist = ball.radius + peg.radius
        if (dist >= minDist) return

        val n = if (dist > 1e-4f) delta / dist else Vec2(0f, -1f)
        val penetration = minDist - dist
        ball.pos += n * penetration

        val vn = ball.vel.dot(n)
        if (vn < 0f) {
            val e = max(ball.restitution, peg.restitution)
            val jn = -(1f + e) * vn
            ball.vel += n * jn
            val t = n.perp()
            val vt = ball.vel.dot(t)
            val mu = (ball.friction + peg.friction) * 0.5f
            val jt = (-vt).coerceIn(-mu * abs(jn), mu * abs(jn))
            ball.vel += t * jt
        }
    }

    private fun resolveBallSeesaw(ball: Ball, s: Seesaw) {
        val cp = s.closestPoint(ball.pos)
        val delta = ball.pos - cp
        val dist = delta.length()
        if (dist >= ball.radius) return

        val n = if (dist > 1e-4f) delta / dist else Vec2(0f, -1f)
        val penetration = ball.radius - dist
        ball.pos += n * penetration

        val r = cp - s.pivot
        val contactVel = s.pointVel(cp)
        val rv = ball.vel - contactVel
        val vn = rv.dot(n)
        if (vn >= 0f) return

        val e = max(ball.restitution, s.restitution)
        val rn = r.cross(n)
        val invMassEff = ball.invMass + s.invInertia * rn * rn
        if (invMassEff <= 0f) return
        val jn = -(1f + e) * vn / invMassEff

        ball.vel += n * (jn * ball.invMass)
        s.angVel += s.invInertia * r.cross(n * jn)

        // Friction / tangential coupling — this is what lets weight roll the plank.
        val t = n.perp()
        val vt = (ball.vel - contactVel).dot(t)
        val rt = r.cross(t)
        val invMassEffT = ball.invMass + s.invInertia * rt * rt
        val mu = (ball.friction + s.friction) * 0.5f
        var jt = -vt / invMassEffT
        jt = jt.coerceIn(-mu * abs(jn), mu * abs(jn))
        ball.vel += t * (jt * ball.invMass)
        s.angVel += s.invInertia * r.cross(t * jt)
    }

    private fun resolveBallBall() {
        val n = balls.size
        for (i in 0 until n) {
            val a = balls[i]
            if (!a.alive) continue
            for (j in i + 1 until n) {
                val b = balls[j]
                if (!b.alive) continue
                val delta = b.pos - a.pos
                val dist = delta.length()
                val minDist = a.radius + b.radius
                if (dist >= minDist || dist < 1e-4f) continue

                val normal = delta / dist
                val penetration = minDist - dist
                val totalInv = a.invMass + b.invMass
                if (totalInv <= 0f) continue
                val correction = normal * (penetration / totalInv)
                a.pos -= correction * a.invMass
                b.pos += correction * b.invMass

                val rv = b.vel - a.vel
                val vn = rv.dot(normal)
                if (vn < 0f) {
                    val e = min(a.restitution, b.restitution)
                    val jn = -(1f + e) * vn / totalInv
                    a.vel -= normal * (jn * a.invMass)
                    b.vel += normal * (jn * b.invMass)
                }
            }
        }
    }
}
