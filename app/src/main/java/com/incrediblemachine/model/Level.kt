package com.incrediblemachine.model

import com.incrediblemachine.engine.PhysicsWorld
import com.incrediblemachine.engine.Segment
import com.incrediblemachine.engine.Vec2

/**
 * A single puzzle. [scenery] holds the locked parts (walls, the goal cup, start
 * balls). [tray] is the inventory of pieces the player may place, each with a
 * count. [goal] describes what the player must achieve, shown as the objective.
 */
class Level(
    val name: String,
    val objective: String,
    val scenery: List<Part>,
    val tray: List<TrayItem>
) {
    /** Build a fresh physics world from the scenery plus the player's placed parts. */
    fun buildWorld(userParts: List<Part>): PhysicsWorld {
        val world = PhysicsWorld(Layout.DESIGN_W, Layout.DESIGN_H)
        addBorders(world)
        for (p in scenery) p.addTo(world)
        for (p in userParts) p.addTo(world)
        return world
    }

    private fun addBorders(world: PhysicsWorld) {
        val w = Layout.DESIGN_W
        val floor = Layout.PLAY_BOTTOM
        val wall = 0xFF3A3F52.toInt()
        // Top
        world.segments.add(Segment(Vec2(0f, 6f), Vec2(w, 6f),
            restitution = 0.1f, friction = 0.4f, thickness = 12f, color = wall))
        // Left
        world.segments.add(Segment(Vec2(6f, 0f), Vec2(6f, floor),
            restitution = 0.1f, friction = 0.4f, thickness = 12f, color = wall))
        // Right
        world.segments.add(Segment(Vec2(w - 6f, 0f), Vec2(w - 6f, floor),
            restitution = 0.1f, friction = 0.4f, thickness = 12f, color = wall))
        // Play-area floor (keeps balls out of the tray overlay). Low friction so a
        // ball rolls a long way toward the goal bin.
        world.segments.add(Segment(Vec2(0f, floor), Vec2(w, floor),
            restitution = 0.1f, friction = 0.05f, thickness = 12f, color = wall))
    }
}

/** An entry in the piece tray: a part type and how many are available. */
class TrayItem(val type: PartType, val count: Int)

/** Fixed design-space layout used everywhere; [GameView] scales it to the screen. */
object Layout {
    const val DESIGN_W = 1280f
    const val DESIGN_H = 720f
    const val TRAY_H = 108f
    const val PLAY_BOTTOM = DESIGN_H - TRAY_H   // 612
}
