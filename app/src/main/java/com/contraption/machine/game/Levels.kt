package com.contraption.machine.game

import com.contraption.machine.engine.BallKind
import com.contraption.machine.engine.Vec2

data class PaletteItem(val type: PartType, val count: Int)

class Level(
    val index: Int,
    val name: String,
    val goal: String,
    val fixedParts: List<Part>,
    val palette: List<PaletteItem>,
)

/**
 * Hand-authored puzzles. The board is a sandbox: parts can be placed anywhere and
 * the player retries freely, so palettes are deliberately a little generous.
 * Coordinates are in world units (1600 x 900, y down; floor near y = 890).
 */
object Levels {

    private fun wall(x: Float, y: Float, w: Float, h: Float, angle: Float = 0f) =
        Part(PartType.WALL, Vec2(x, y), angle, movable = false, w = w, h = h)

    private fun goal(x: Float, y: Float, w: Float = 175f, h: Float = 150f) =
        Part(PartType.GOAL, Vec2(x, y), movable = false, w = w, h = h)

    private fun onLedge(ledge: Part, type: PartType, target: Boolean, kind: BallKind): Part {
        val ledgeTop = ledge.pos.y - ledge.h / 2f
        val r = PartSpec.ballRadius(PartSpec.kindOf(type, kind))
        return Part(type, Vec2(ledge.pos.x, ledgeTop - r - 5f), movable = false, target = target, kind = kind)
    }

    private fun pal(type: PartType, count: Int) = PaletteItem(type, count)

    val list: List<Level> by lazy { buildList() }

    private fun buildList(): List<Level> {
        val levels = ArrayList<Level>()

        // ---- Level 1 : ramps only ------------------------------------------
        run {
            val ledge = wall(260f, 200f, 240f, 26f)
            val ball = onLedge(ledge, PartType.BOWLING_BALL, target = true, kind = BallKind.BOWLING)
            levels += Level(
                index = 0,
                name = "1 · Premiers pas",
                goal = "Guide la boule jusqu'au seau avec des planches.",
                fixedParts = listOf(ledge, ball, goal(1250f, 800f)),
                palette = listOf(pal(PartType.LONG_PLANK, 3), pal(PartType.PLANK, 3)),
            )
        }

        // ---- Level 2 : trampoline over a pillar ----------------------------
        run {
            val ledge = wall(230f, 200f, 220f, 26f)
            val ball = onLedge(ledge, PartType.BOWLING_BALL, target = true, kind = BallKind.BOWLING)
            val pillar = wall(820f, 560f, 46f, 360f)
            levels += Level(
                index = 1,
                name = "2 · Par-dessus",
                goal = "Franchis le pilier grâce au trampoline.",
                fixedParts = listOf(ledge, ball, pillar, goal(1340f, 800f)),
                palette = listOf(
                    pal(PartType.LONG_PLANK, 2),
                    pal(PartType.PLANK, 3),
                    pal(PartType.TRAMPOLINE, 1),
                ),
            )
        }

        // ---- Level 3 : conveyor up a step ----------------------------------
        run {
            val ledge = wall(190f, 200f, 200f, 26f)
            val ball = onLedge(ledge, PartType.BOWLING_BALL, target = true, kind = BallKind.BOWLING)
            val platform = wall(1280f, 690f, 320f, 28f)
            levels += Level(
                index = 2,
                name = "3 · La montée",
                goal = "Fais grimper la boule sur la plateforme avec le tapis roulant.",
                fixedParts = listOf(ledge, ball, platform, goal(1290f, 585f, 160f, 150f)),
                palette = listOf(
                    pal(PartType.CONVEYOR, 2),
                    pal(PartType.LONG_PLANK, 2),
                    pal(PartType.PLANK, 2),
                ),
            )
        }

        // ---- Level 4 : fan pushes a light basketball -----------------------
        run {
            val ledge = wall(210f, 200f, 200f, 26f)
            val ball = onLedge(ledge, PartType.BASKETBALL, target = true, kind = BallKind.BASKET)
            val step = wall(560f, 720f, 40f, 340f)
            levels += Level(
                index = 3,
                name = "4 · Coup de vent",
                goal = "Le ballon est léger : sers-toi du ventilateur pour le pousser.",
                fixedParts = listOf(ledge, ball, step, goal(1360f, 800f)),
                palette = listOf(
                    pal(PartType.FAN, 1),
                    pal(PartType.PLANK, 3),
                    pal(PartType.LONG_PLANK, 1),
                ),
            )
        }

        // ---- Level 5 : bridge a gap with a seesaw --------------------------
        run {
            val ledge = wall(250f, 200f, 200f, 26f)
            val ball = onLedge(ledge, PartType.BOWLING_BALL, target = true, kind = BallKind.BOWLING)
            val leftPlat = wall(500f, 560f, 400f, 28f)
            val rightPlat = wall(1150f, 560f, 400f, 28f)
            levels += Level(
                index = 4,
                name = "5 · La passerelle",
                goal = "Comble le vide avec la bascule pour atteindre l'autre plateforme.",
                fixedParts = listOf(
                    ledge, ball, leftPlat, rightPlat, goal(1250f, 470f, 160f, 150f),
                ),
                palette = listOf(
                    pal(PartType.SEESAW, 1),
                    pal(PartType.LONG_PLANK, 1),
                    pal(PartType.PLANK, 2),
                ),
            )
        }

        // ---- Level 6 : the works -------------------------------------------
        run {
            val ledge = wall(200f, 190f, 180f, 26f)
            val ball = onLedge(ledge, PartType.BOWLING_BALL, target = true, kind = BallKind.BOWLING)
            val pillar = wall(760f, 620f, 42f, 320f)
            val bigWall = wall(1120f, 430f, 42f, 500f)
            val platform = wall(1400f, 520f, 300f, 28f)
            levels += Level(
                index = 5,
                name = "6 · Grand final",
                goal = "Combine tous les engins pour livrer la boule tout en haut à droite.",
                fixedParts = listOf(
                    ledge, ball, pillar, bigWall, platform, goal(1400f, 415f, 150f, 140f),
                ),
                palette = listOf(
                    pal(PartType.TRAMPOLINE, 1),
                    pal(PartType.CONVEYOR, 1),
                    pal(PartType.FAN, 1),
                    pal(PartType.LONG_PLANK, 2),
                    pal(PartType.PLANK, 3),
                ),
            )
        }

        return levels
    }
}
