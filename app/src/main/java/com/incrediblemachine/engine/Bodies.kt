package com.incrediblemachine.engine

import kotlin.math.cos
import kotlin.math.sin

/**
 * A dynamic circular body. Balls are the only translating dynamic bodies in the
 * world; everything else is either static or a pivoting seesaw.
 */
class Ball(
    var pos: Vec2,
    val radius: Float,
    val mass: Float,
    val restitution: Float = 0.35f,
    val friction: Float = 0.25f,
    val color: Int,
    /** A balloon-style ball has negative gravity scale so it floats up. */
    val gravityScale: Float = 1f,
    val label: String = ""
) {
    var vel: Vec2 = Vec2.ZERO
    val invMass: Float = if (mass > 0f) 1f / mass else 0f
    var alive: Boolean = true

    /** Snapshot of the spawn state so the world can be reset cheaply. */
    val spawnPos: Vec2 = pos
}

/**
 * A static straight-segment collider. Also used to model conveyor belts
 * (surfaceSpeed != 0) and trampolines (high restitution).
 */
class Segment(
    val a: Vec2,
    val b: Vec2,
    val restitution: Float = 0.2f,
    val friction: Float = 0.4f,
    /** Tangential surface speed, positive along (b - a). Conveyors use this. */
    val surfaceSpeed: Float = 0f,
    val thickness: Float = 8f,
    val color: Int = 0xFF8D6E63.toInt()
) {
    val dir: Vec2 = (b - a).normalized()
    val length: Float = (b - a).length()

    /** Closest point on the segment to p. */
    fun closestPoint(p: Vec2): Vec2 {
        val ab = b - a
        val t = ((p - a).dot(ab) / ab.lengthSq()).coerceIn(0f, 1f)
        return a + ab * t
    }
}

/** A static circular collider, useful as a peg / bumper for pachinko deflection. */
class Peg(
    val pos: Vec2,
    val radius: Float,
    val restitution: Float = 0.5f,
    val friction: Float = 0.2f,
    val color: Int = 0xFFB0BEC5.toInt()
)

/**
 * A rigid plank that pivots freely about a fixed point. Weight from resting
 * balls creates reaction torque that tips it — the classic see-saw / lever.
 */
class Seesaw(
    val pivot: Vec2,
    val halfLength: Float,
    var angle: Float = 0f,
    val maxAngle: Float = 0.8f,
    val restitution: Float = 0.15f,
    val friction: Float = 0.5f,
    val thickness: Float = 12f,
    val color: Int = 0xFFA1887F.toInt(),
    /** If true the plank is spring-centred (a springboard); if false it free-pivots. */
    val spring: Boolean = false
) {
    var angVel: Float = 0f
    private val restAngle = angle
    private val spawnAngle = angle

    /** Moment of inertia of a thin rod about its centre. */
    val inertia: Float = (halfLength * halfLength) / 3f * 4f
    val invInertia: Float = 1f / inertia

    fun endA(): Vec2 {
        val d = Vec2(cos(angle), sin(angle)) * halfLength
        return pivot - d
    }

    fun endB(): Vec2 {
        val d = Vec2(cos(angle), sin(angle)) * halfLength
        return pivot + d
    }

    fun closestPoint(p: Vec2): Vec2 {
        val a = endA(); val b = endB()
        val ab = b - a
        val t = ((p - a).dot(ab) / ab.lengthSq()).coerceIn(0f, 1f)
        return a + ab * t
    }

    /** Velocity of the plank surface at world point (from rotation about pivot). */
    fun pointVel(p: Vec2): Vec2 {
        val r = p - pivot
        // angular velocity omega about z: v = omega x r  ->  (-omega*r.y, omega*r.x)
        return Vec2(-angVel * r.y, angVel * r.x)
    }

    fun restoringTorque(): Float {
        if (!spring) return 0f
        val k = 40f
        return -k * (angle - restAngle)
    }

    fun clampAngle() {
        if (angle > maxAngle) { angle = maxAngle; if (angVel > 0f) angVel = 0f }
        if (angle < -maxAngle) { angle = -maxAngle; if (angVel < 0f) angVel = 0f }
    }

    fun reset() {
        angle = spawnAngle
        angVel = 0f
    }
}

/**
 * A rectangular region that applies a constant force to any ball inside it,
 * modelling a fan / air-jet.
 */
class FanField(
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    val force: Vec2,
    val color: Int = 0x5590CAF9.toInt()
) {
    private val left = cx - width / 2f
    private val right = cx + width / 2f
    private val top = cy - height / 2f
    private val bottom = cy + height / 2f

    fun contains(p: Vec2): Boolean =
        p.x in left..right && p.y in top..bottom
}

/** The target zone. When a ball's centre enters, the level is solved. */
class Goal(
    val cx: Float,
    val cy: Float,
    val width: Float,
    val height: Float,
    /** A ring target (sensor only) rather than a solid-walled cup. */
    val ring: Boolean = false
) {
    private val left = cx - width / 2f
    private val right = cx + width / 2f
    private val top = cy - height / 2f
    private val bottom = cy + height / 2f

    fun contains(p: Vec2): Boolean =
        p.x in left..right && p.y in top..bottom
}
