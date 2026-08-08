package com.contraption.machine.engine

import kotlin.math.cos
import kotlin.math.sin

/** Visual/behaviour tag so the renderer can colour bodies without re-deriving type. */
enum class BallKind { GENERIC, BOWLING, BASKET, TENNIS, BALLOON }

enum class SurfaceKind { PLANK, WALL, TRAMPOLINE, CONVEYOR, GROUND, BUCKET }

/** A dynamic circle: bowling balls, basketballs, balloons, ... */
class Ball(
    var pos: Vec2,
    val radius: Float,
    val mass: Float,
    val restitution: Float,
    val friction: Float,
    @JvmField val kind: BallKind = BallKind.GENERIC,
    /** Upward acceleration (world units/s^2). > gravity for balloons. */
    @JvmField val buoyancy: Float = 0f,
    /** Linear air drag coefficient (per second). */
    @JvmField val drag: Float = 0f,
    /** True for the ball(s) that must reach the goal. */
    @JvmField val target: Boolean = false,
) {
    var vel: Vec2 = Vec2.ZERO
    val invMass: Float get() = if (mass <= 0f) 0f else 1f / mass
}

/**
 * Static line segment treated as a capsule of half-thickness [halfThickness].
 * A non-zero [beltSpeed] turns it into a conveyor whose surface moves along (b - a).
 */
class Segment(
    val a: Vec2,
    val b: Vec2,
    val restitution: Float = 0.25f,
    val friction: Float = 0.5f,
    @JvmField val halfThickness: Float = 6f,
    @JvmField val beltSpeed: Float = 0f,
    @JvmField val kind: SurfaceKind = SurfaceKind.PLANK,
) {
    val tangent: Vec2 = (b - a).normalized()
}

/** A rectangular wind region pushing balls along [force] (a force, so lighter balls move more). */
class FanField(
    val region: Rect,
    val force: Vec2,
)

/**
 * A rigid beam pivoting about [pivot]. Balls resting on it create weight-torque;
 * the beam integrates its own angle and carries balls along its surface.
 */
class Seesaw(
    val pivot: Vec2,
    var angle: Float,
    val halfLength: Float,
    val minAngle: Float,
    val maxAngle: Float,
    val restitution: Float = 0.2f,
    val friction: Float = 0.6f,
    @JvmField val halfThickness: Float = 9f,
) {
    var angVel: Float = 0f

    /** Rotational inertia of the beam. Larger = heavier / slower to tip. */
    val inertia: Float = 90f * halfLength * halfLength

    fun endpoints(): Pair<Vec2, Vec2> {
        val d = Vec2(cos(angle), sin(angle))
        return (pivot - d * halfLength) to (pivot + d * halfLength)
    }

    /** Linear velocity of the beam surface at world point [p] (omega x r). */
    fun pointVelocity(p: Vec2): Vec2 {
        val r = p - pivot
        return Vec2(-angVel * r.y, angVel * r.x)
    }
}

/** Target zone. Winning requires a qualifying ball to dwell inside for [holdTime] seconds. */
class Goal(
    val region: Rect,
    val holdTime: Float = 0.4f,
)
