package com.contraption.machine.engine

/**
 * The physics simulation. Deliberately small and self-contained:
 *  - dynamic circles (balls)
 *  - static capsule segments (planks, walls, conveyors, trampolines)
 *  - pivoting beams (seesaws)
 *  - wind fields (fans)
 *  - a goal zone
 *
 * Integration is semi-implicit Euler with fixed sub-stepping for stability.
 */
class World(val gravity: Vec2 = Vec2(0f, 2000f)) {

    val balls = ArrayList<Ball>()
    val segments = ArrayList<Segment>()
    val seesaws = ArrayList<Seesaw>()
    val fans = ArrayList<FanField>()
    var goal: Goal? = null

    /** If true only [BallKind]-matching or [Ball.target] balls satisfy the goal. */
    var requireTargetBall: Boolean = true

    var solved: Boolean = false
        private set
    private var holdTimer: Float = 0f

    /** Balls below this y (plus margin) have left the play field; ignored for the goal. */
    var killY: Float = 4000f

    fun step(dt: Float) {
        val subSteps = 6
        val h = dt / subSteps
        repeat(subSteps) { integrate(h) }
        checkGoal(dt)
    }

    private fun integrate(h: Float) {
        // 1. Apply accelerations and advance positions.
        for (ball in balls) {
            if (ball.invMass == 0f) continue
            var acc = gravity
            if (ball.buoyancy != 0f) acc += Vec2(0f, -ball.buoyancy)
            for (f in fans) {
                if (f.region.contains(ball.pos)) acc += f.force * ball.invMass
            }
            ball.vel += acc * h
            if (ball.drag != 0f) {
                val k = (ball.drag * h).coerceIn(0f, 1f)
                ball.vel *= (1f - k)
            }
            ball.pos += ball.vel * h
        }

        // 2. Advance seesaws from the weight of resting balls.
        for (s in seesaws) updateSeesaw(s, h)

        // 3. Resolve contacts (a couple of relaxation iterations).
        repeat(2) {
            for (ball in balls) {
                if (ball.invMass == 0f) continue
                for (seg in segments) resolveBallSegment(ball, seg)
                for (s in seesaws) resolveBallSeesaw(ball, s)
            }
            for (i in balls.indices) {
                for (j in i + 1 until balls.size) resolveBallBall(balls[i], balls[j])
            }
        }
    }

    // ---- Collision handlers -------------------------------------------------

    private fun resolveBallSegment(ball: Ball, seg: Segment) {
        val c = closestOnSegment(ball.pos, seg.a, seg.b)
        val delta = ball.pos - c
        val dist = delta.length
        val rad = ball.radius + seg.halfThickness
        if (dist >= rad) return

        val n = if (dist > 1e-4f) delta * (1f / dist) else seg.tangent.perp()
        ball.pos += n * (rad - dist)

        val surfVel = seg.tangent * seg.beltSpeed
        val rel = ball.vel - surfVel
        val vn = rel.dot(n)
        if (vn < 0f) ball.vel += n * (-(1f + seg.restitution) * vn)

        // Friction drags the ball's tangential velocity toward the surface velocity,
        // which is what makes conveyors carry balls along.
        val rel2 = ball.vel - surfVel
        val vt = rel2 - n * rel2.dot(n)
        ball.vel -= vt * seg.friction.coerceIn(0f, 1f)
    }

    private fun resolveBallSeesaw(ball: Ball, s: Seesaw) {
        val (ea, eb) = s.endpoints()
        val c = closestOnSegment(ball.pos, ea, eb)
        val delta = ball.pos - c
        val dist = delta.length
        val rad = ball.radius + s.halfThickness
        if (dist >= rad) return

        val n = if (dist > 1e-4f) delta * (1f / dist) else Vec2(0f, -1f)
        ball.pos += n * (rad - dist)

        val surfVel = s.pointVelocity(c)
        val rel = ball.vel - surfVel
        val vn = rel.dot(n)
        if (vn < 0f) ball.vel += n * (-(1f + s.restitution) * vn)

        val rel2 = ball.vel - surfVel
        val vt = rel2 - n * rel2.dot(n)
        ball.vel -= vt * s.friction.coerceIn(0f, 1f)
    }

    private fun resolveBallBall(a: Ball, b: Ball) {
        val delta = b.pos - a.pos
        val dist = delta.length
        val rad = a.radius + b.radius
        if (dist >= rad || dist < 1e-5f) return

        val totalInv = a.invMass + b.invMass
        if (totalInv == 0f) return

        val n = delta * (1f / dist)
        val pen = rad - dist
        a.pos -= n * (pen * (a.invMass / totalInv))
        b.pos += n * (pen * (b.invMass / totalInv))

        val vn = (b.vel - a.vel).dot(n)
        if (vn > 0f) return
        val e = minOf(a.restitution, b.restitution)
        val j = -(1f + e) * vn / totalInv
        val imp = n * j
        a.vel -= imp * a.invMass
        b.vel += imp * b.invMass
    }

    private fun updateSeesaw(s: Seesaw, h: Float) {
        val (ea, eb) = s.endpoints()
        var torque = 0f
        for (ball in balls) {
            val c = closestOnSegment(ball.pos, ea, eb)
            val d = ball.pos - c
            if (d.length < ball.radius + s.halfThickness + 3f) {
                val r = c - s.pivot
                // torque = r x (m * g); gravity is (0, +g), so torque = r.x * m * g.
                torque += r.cross(gravity * ball.mass)
            }
        }
        s.angVel += (torque / s.inertia) * h
        s.angVel *= 0.86f // damping keeps it from oscillating forever
        s.angle += s.angVel * h
        if (s.angle < s.minAngle) {
            s.angle = s.minAngle
            if (s.angVel < 0f) s.angVel = 0f
        } else if (s.angle > s.maxAngle) {
            s.angle = s.maxAngle
            if (s.angVel > 0f) s.angVel = 0f
        }
    }

    private fun checkGoal(dt: Float) {
        if (solved) return
        val g = goal ?: return
        val inside = balls.any { ball ->
            (!requireTargetBall || ball.target) &&
                g.region.contains(ball.pos) &&
                ball.vel.length < 700f
        }
        if (inside) {
            holdTimer += dt
            if (holdTimer >= g.holdTime) solved = true
        } else {
            holdTimer = 0f
        }
    }

    companion object {
        fun closestOnSegment(p: Vec2, a: Vec2, b: Vec2): Vec2 {
            val ab = b - a
            val lenSq = ab.lengthSq
            if (lenSq < 1e-6f) return a
            val t = ((p - a).dot(ab) / lenSq).coerceIn(0f, 1f)
            return a + ab * t
        }
    }
}
