package com.contraption.machine.engine

import kotlin.math.sqrt

/**
 * Immutable 2D float vector. Y points DOWN (screen convention).
 * Kept dependency-free so the whole engine can be unit tested on the JVM.
 */
data class Vec2(@JvmField val x: Float, @JvmField val y: Float) {

    operator fun plus(o: Vec2) = Vec2(x + o.x, y + o.y)
    operator fun minus(o: Vec2) = Vec2(x - o.x, y - o.y)
    operator fun times(s: Float) = Vec2(x * s, y * s)
    operator fun unaryMinus() = Vec2(-x, -y)

    fun dot(o: Vec2): Float = x * o.x + y * o.y

    /** 2D scalar cross product (z component of the 3D cross). */
    fun cross(o: Vec2): Float = x * o.y - y * o.x

    val lengthSq: Float get() = x * x + y * y
    val length: Float get() = sqrt(lengthSq)

    fun normalized(): Vec2 {
        val l = length
        return if (l > 1e-6f) Vec2(x / l, y / l) else ZERO
    }

    /** Left-hand perpendicular. */
    fun perp(): Vec2 = Vec2(-y, x)

    companion object {
        val ZERO = Vec2(0f, 0f)
    }
}

/** Axis-aligned rectangle in world space. */
class Rect(
    @JvmField val minX: Float,
    @JvmField val minY: Float,
    @JvmField val maxX: Float,
    @JvmField val maxY: Float,
) {
    fun contains(p: Vec2): Boolean = p.x in minX..maxX && p.y in minY..maxY
    val cx: Float get() = (minX + maxX) * 0.5f
    val cy: Float get() = (minY + maxY) * 0.5f
    val width: Float get() = maxX - minX
    val height: Float get() = maxY - minY
}
