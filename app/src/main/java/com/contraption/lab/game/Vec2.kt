package com.contraption.lab.game

import kotlin.math.hypot
import kotlin.math.max

/**
 * Immutable 2D vector. World coordinates are in "design pixels" with +y pointing
 * DOWN (screen convention), so gravity is a positive y acceleration.
 */
data class Vec2(val x: Float, val y: Float) {

    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    operator fun unaryMinus() = Vec2(-x, -y)

    fun dot(o: Vec2): Float = x * o.x + y * o.y

    /** 2D scalar cross product (z component of the 3D cross). */
    fun cross(o: Vec2): Float = x * o.y - y * o.x

    fun length(): Float = hypot(x, y)
    fun lengthSq(): Float = x * x + y * y

    fun normalized(): Vec2 {
        val l = length()
        return if (l > 1e-6f) Vec2(x / l, y / l) else ZERO
    }

    /** Rotate 90° counter-clockwise (in screen space). */
    fun perp(): Vec2 = Vec2(-y, x)

    fun distanceTo(o: Vec2): Float = (this - o).length()

    companion object {
        val ZERO = Vec2(0f, 0f)

        /** Closest point to [p] on the segment [a]-[b]. */
        fun closestOnSegment(p: Vec2, a: Vec2, b: Vec2): Vec2 {
            val ab = b - a
            val denom = max(ab.lengthSq(), 1e-6f)
            val t = ((p - a).dot(ab) / denom).coerceIn(0f, 1f)
            return a + ab * t
        }
    }
}
