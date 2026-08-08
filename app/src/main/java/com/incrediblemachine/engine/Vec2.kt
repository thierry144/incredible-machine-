package com.incrediblemachine.engine

import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * A minimal 2D vector. Instances are immutable; operations return new vectors.
 * The world uses a screen-like coordinate system: +x to the right, +y downward,
 * so gravity points toward +y.
 */
data class Vec2(val x: Float, val y: Float) {

    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    operator fun div(s: Float) = Vec2(x / s, y / s)
    operator fun unaryMinus() = Vec2(-x, -y)

    fun dot(o: Vec2): Float = x * o.x + y * o.y

    /** Z component of the 2D cross product (this x o). */
    fun cross(o: Vec2): Float = x * o.y - y * o.x

    fun length(): Float = hypot(x, y)
    fun lengthSq(): Float = x * x + y * y

    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-6f) Vec2(x / len, y / len) else ZERO
    }

    /** Perpendicular vector (rotated +90 degrees in screen space). */
    fun perp(): Vec2 = Vec2(-y, x)

    fun distanceTo(o: Vec2): Float = hypot(x - o.x, y - o.y)

    companion object {
        val ZERO = Vec2(0f, 0f)

        fun lerp(a: Vec2, b: Vec2, t: Float): Vec2 =
            Vec2(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)

        /** Rotate a vector by a given angle (radians). */
        fun rotate(v: Vec2, cos: Float, sin: Float): Vec2 =
            Vec2(v.x * cos - v.y * sin, v.x * sin + v.y * cos)

        fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float =
            sqrt((ax - bx) * (ax - bx) + (ay - by) * (ay - by))
    }
}
