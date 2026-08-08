package com.contraption.machine.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.contraption.machine.engine.BallKind
import com.contraption.machine.engine.Vec2
import com.contraption.machine.game.Level
import com.contraption.machine.game.Levels
import com.contraption.machine.game.Part
import com.contraption.machine.game.PartSpec
import com.contraption.machine.game.PartType
import com.contraption.machine.game.Simulation
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The interactive board. Owns build/run state, the render thread, and all touch
 * handling. Rendering uses a virtual world (PartSpec.WORLD_W x WORLD_H) letterboxed
 * into the available space above a palette strip.
 */
class GameView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    // ---- Public callbacks (wired by the Activity) --------------------------
    var onLevelChanged: ((Level) -> Unit)? = null
    var onRunningChanged: ((Boolean) -> Unit)? = null
    var onSolved: (() -> Unit)? = null

    // ---- State --------------------------------------------------------------
    private val lock = Any()
    private var level: Level = Levels.list[0]
    private val placed = ArrayList<Part>()
    private val remaining = HashMap<PartType, Int>()
    private var selected: Part? = null

    private var sim: Simulation? = null
    private var running = false
    private var solvedNotified = false

    // Drag from palette.
    private var ghostType: PartType? = null
    private var ghostPos = Vec2.ZERO
    // Drag a placed part.
    private var dragPart: Part? = null
    private var dragDx = 0f
    private var dragDy = 0f

    // ---- View / transform ---------------------------------------------------
    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val paletteH get() = dp(92f)

    private var scale = 1f
    private var offX = 0f
    private var offY = 0f

    private var thread: RenderThread? = null

    // ---- Paints -------------------------------------------------------------
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }

    init {
        holder.addCallback(this)
        isFocusable = true
        loadLevel(0)
    }

    // ---- Level / run control -----------------------------------------------

    fun loadLevel(index: Int) {
        synchronized(lock) {
            val i = ((index % Levels.list.size) + Levels.list.size) % Levels.list.size
            level = Levels.list[i]
            placed.clear()
            remaining.clear()
            for (item in level.palette) remaining[item.type] = (remaining[item.type] ?: 0) + item.count
            selected = null
            sim = null
            running = false
            solvedNotified = false
            ghostType = null
            dragPart = null
        }
        onLevelChanged?.invoke(level)
        onRunningChanged?.invoke(false)
    }

    fun nextLevel() = loadLevel(level.index + 1)
    fun prevLevel() = loadLevel(level.index - 1)

    fun restartLevel() = loadLevel(level.index)

    val isRunning: Boolean get() = running

    fun togglePlay() {
        synchronized(lock) {
            if (running) {
                running = false
            } else {
                if (sim == null) {
                    sim = Simulation(allParts())
                    solvedNotified = false
                }
                running = true
            }
        }
        onRunningChanged?.invoke(running)
    }

    fun resetToBuild() {
        synchronized(lock) {
            running = false
            sim = null
            solvedNotified = false
        }
        onRunningChanged?.invoke(false)
    }

    private val editable: Boolean get() = sim == null

    fun rotateSelected() {
        synchronized(lock) {
            val p = selected ?: return
            if (!editable || !p.movable || !p.type.isRotatable) return
            val step = if (p.type == PartType.FAN) 90f else 15f
            p.angleDeg = (p.angleDeg + step) % 360f
        }
    }

    fun deleteSelected() {
        synchronized(lock) {
            val p = selected ?: return
            if (!editable || !p.movable) return
            if (placed.remove(p)) {
                remaining[p.type] = (remaining[p.type] ?: 0) + 1
                selected = null
            }
        }
    }

    private fun allParts(): List<Part> = level.fixedParts + placed

    // ---- Surface lifecycle --------------------------------------------------

    override fun surfaceCreated(holder: SurfaceHolder) {
        thread = RenderThread(holder).also { it.running = true; it.start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        recomputeTransform(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        thread?.let {
            it.running = false
            try { it.join(500) } catch (_: InterruptedException) {}
        }
        thread = null
    }

    private fun recomputeTransform(w: Int, h: Int) {
        val playH = h - paletteH
        scale = min(w / PartSpec.WORLD_W, playH / PartSpec.WORLD_H)
        offX = (w - PartSpec.WORLD_W * scale) / 2f
        offY = (playH - PartSpec.WORLD_H * scale) / 2f
    }

    private fun toScreenX(x: Float) = offX + x * scale
    private fun toScreenY(y: Float) = offY + y * scale
    private fun toWorld(px: Float, py: Float) = Vec2((px - offX) / scale, (py - offY) / scale)

    // ---- Input --------------------------------------------------------------

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> onDown(event.x, event.y)
            MotionEvent.ACTION_MOVE -> onMove(event.x, event.y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onUp(event.x, event.y)
        }
        return true
    }

    private fun paletteTop() = height - paletteH

    private fun onDown(px: Float, py: Float) {
        if (!editable) return
        synchronized(lock) {
            if (py >= paletteTop()) {
                // Grab a new part from the palette.
                val type = paletteHitTest(px)
                if (type != null && (remaining[type] ?: 0) > 0) {
                    ghostType = type
                    ghostPos = clampToWorld(toWorld(px, py - paletteH * 0.6f))
                }
                selected = null
                return
            }
            // Select / start moving a placed part.
            val w = toWorld(px, py)
            val hit = hitTestPlaced(w)
            selected = hit
            if (hit != null) {
                dragPart = hit
                dragDx = hit.pos.x - w.x
                dragDy = hit.pos.y - w.y
            }
        }
    }

    private fun onMove(px: Float, py: Float) {
        if (!editable) return
        synchronized(lock) {
            ghostType?.let {
                ghostPos = clampToWorld(toWorld(px, py - paletteH * 0.6f))
                return
            }
            val p = dragPart ?: return
            val w = toWorld(px, py)
            p.pos = clampToWorld(Vec2(w.x + dragDx, w.y + dragDy))
        }
    }

    private fun onUp(px: Float, py: Float) {
        synchronized(lock) {
            val type = ghostType
            if (type != null) {
                // Drop only if released above the palette (i.e. onto the board).
                if (py < paletteTop() && (remaining[type] ?: 0) > 0) {
                    val p = Part(type, clampToWorld(toWorld(px, py - paletteH * 0.6f)))
                    placed.add(p)
                    remaining[type] = (remaining[type] ?: 0) - 1
                    selected = p
                }
                ghostType = null
            }
            dragPart = null
        }
    }

    private fun clampToWorld(v: Vec2): Vec2 {
        val m = 30f
        return Vec2(
            v.x.coerceIn(m, PartSpec.WORLD_W - m),
            v.y.coerceIn(m, PartSpec.WORLD_H - m),
        )
    }

    private fun hitTestPlaced(w: Vec2): Part? {
        // Topmost first.
        for (i in placed.indices.reversed()) {
            val p = placed[i]
            if (p.movable && (w - p.pos).length <= hitRadius(p.type)) return p
        }
        return null
    }

    private fun hitRadius(type: PartType): Float = when (type) {
        PartType.LONG_PLANK -> PartSpec.LONG_PLANK_HALF
        PartType.PLANK -> PartSpec.PLANK_HALF
        PartType.TRAMPOLINE -> PartSpec.TRAMPOLINE_HALF
        PartType.CONVEYOR -> PartSpec.CONVEYOR_HALF
        PartType.SEESAW -> PartSpec.SEESAW_HALF
        PartType.FAN -> 70f
        else -> 40f
    }

    private val paletteTypes: List<PartType>
        get() = level.palette.map { it.type }

    private fun paletteCellWidth(): Float {
        val n = max(1, paletteTypes.size)
        return min(dp(96f), width.toFloat() / n)
    }

    private fun paletteHitTest(px: Float): PartType? {
        val cw = paletteCellWidth()
        val idx = (px / cw).toInt()
        return paletteTypes.getOrNull(idx)
    }

    // ---- Render thread ------------------------------------------------------

    private inner class RenderThread(val holder: SurfaceHolder) : Thread() {
        @Volatile var running = true
        override fun run() {
            var last = System.nanoTime()
            while (running) {
                val now = System.nanoTime()
                var dt = (now - last) / 1_000_000_000f
                last = now
                if (dt > 0.033f) dt = 0.033f

                val canvas = holder.lockCanvas() ?: continue
                try {
                    synchronized(lock) {
                        sim?.let { s ->
                            if (this@GameView.running) {
                                s.step(dt)
                                if (s.solved && !solvedNotified) {
                                    solvedNotified = true
                                    post { onSolved?.invoke() }
                                }
                            }
                        }
                        draw(canvas)
                    }
                } finally {
                    holder.unlockCanvasAndPost(canvas)
                }

                // Cap to ~60 fps to save battery.
                val frameMs = (System.nanoTime() - now) / 1_000_000
                val sleepMs = 16L - frameMs
                if (sleepMs > 0) {
                    try { Thread.sleep(sleepMs) } catch (_: InterruptedException) {}
                }
            }
        }
    }

    // ---- Drawing ------------------------------------------------------------

    private fun draw(canvas: Canvas) {
        canvas.drawColor(0xFF0E1726.toInt())
        drawPlayfieldFrame(canvas)

        val s = sim
        val parts = allParts()
        // Draw non-ball furniture / tools first, balls last so they sit on top.
        for (p in parts) if (!p.type.isBall) {
            val pos = s?.renderPos(p) ?: p.pos
            val ang = s?.renderAngleDeg(p) ?: p.angleDeg
            drawPart(canvas, p.type, pos, ang, p, 1f)
        }
        for (p in parts) if (p.type.isBall) {
            val pos = s?.renderPos(p) ?: p.pos
            drawBall(canvas, PartSpec.kindOf(p.type, p.kind), pos, p.target)
        }

        // Ghost being dragged from palette.
        ghostType?.let { drawPart(canvas, it, ghostPos, 0f, null, 0.55f) }

        drawPalette(canvas)

        if (s?.solved == true) drawBanner(canvas)
    }

    private fun drawPlayfieldFrame(canvas: Canvas) {
        val l = toScreenX(0f); val t = toScreenY(0f)
        val r = toScreenX(PartSpec.WORLD_W); val b = toScreenY(PartSpec.WORLD_H)
        fill.color = 0xFF17233A.toInt()
        canvas.drawRect(l, t, r, b, fill)
        // subtle grid
        stroke.color = 0x22FFFFFF
        stroke.strokeWidth = dp(1f)
        var gx = 0f
        while (gx <= PartSpec.WORLD_W) {
            canvas.drawLine(toScreenX(gx), t, toScreenX(gx), b, stroke)
            gx += 100f
        }
        var gy = 0f
        while (gy <= PartSpec.WORLD_H) {
            canvas.drawLine(l, toScreenY(gy), r, toScreenY(gy), stroke)
            gy += 100f
        }
        stroke.color = 0xFF3A4A66.toInt()
        stroke.strokeWidth = dp(2f)
        canvas.drawRect(l, t, r, b, stroke)
    }

    private fun drawPart(canvas: Canvas, type: PartType, pos: Vec2, angleDeg: Float, part: Part?, alpha: Float) {
        val a = (alpha * 255).toInt()
        when (type) {
            PartType.PLANK -> beam(canvas, pos, angleDeg, PartSpec.PLANK_HALF, PartSpec.PLANK_THICK,
                PartSpec.COL_PLANK, PartSpec.COL_PLANK_EDGE, a)
            PartType.LONG_PLANK -> beam(canvas, pos, angleDeg, PartSpec.LONG_PLANK_HALF, PartSpec.PLANK_THICK,
                PartSpec.COL_PLANK, PartSpec.COL_PLANK_EDGE, a)
            PartType.TRAMPOLINE -> drawTrampoline(canvas, pos, angleDeg, a)
            PartType.CONVEYOR -> drawConveyor(canvas, pos, angleDeg, a)
            PartType.SEESAW -> drawSeesaw(canvas, pos, angleDeg, a)
            PartType.FAN -> drawFan(canvas, pos, angleDeg, a)
            PartType.WALL -> drawWall(canvas, pos, angleDeg, part)
            PartType.GOAL -> drawGoal(canvas, pos, part)
            PartType.BOWLING_BALL, PartType.BASKETBALL, PartType.BALLOON, PartType.START_BALL ->
                drawBall(canvas, PartSpec.kindOf(type, part?.kind ?: BallKind.GENERIC), pos, part?.target ?: false)
        }
        if (part != null && part == selected && editable) drawSelection(canvas, type, pos, angleDeg)
    }

    private fun withTransform(canvas: Canvas, pos: Vec2, angleDeg: Float, body: () -> Unit) {
        canvas.save()
        canvas.translate(toScreenX(pos.x), toScreenY(pos.y))
        canvas.rotate(angleDeg)
        body()
        canvas.restore()
    }

    private fun beam(canvas: Canvas, pos: Vec2, angleDeg: Float, half: Float, thick: Float,
                     colFill: Int, colEdge: Int, alpha: Int) {
        withTransform(canvas, pos, angleDeg) {
            val hl = half * scale
            val ht = thick * scale
            val r = RectF(-hl, -ht, hl, ht)
            fill.color = withAlpha(colFill, alpha)
            canvas.drawRoundRect(r, ht, ht, fill)
            stroke.color = withAlpha(colEdge, alpha)
            stroke.strokeWidth = dp(2f)
            canvas.drawRoundRect(r, ht, ht, stroke)
        }
    }

    private fun drawTrampoline(canvas: Canvas, pos: Vec2, angleDeg: Float, alpha: Int) {
        beam(canvas, pos, angleDeg, PartSpec.TRAMPOLINE_HALF, PartSpec.TRAMPOLINE_THICK,
            PartSpec.COL_TRAMPOLINE, 0xFF1E8449.toInt(), alpha)
        withTransform(canvas, pos, angleDeg) {
            val hl = PartSpec.TRAMPOLINE_HALF * scale
            val ht = PartSpec.TRAMPOLINE_THICK * scale
            stroke.color = withAlpha(0xFF145A32.toInt(), alpha)
            stroke.strokeWidth = dp(1.5f)
            var x = -hl + hl * 0.25f
            while (x < hl) {
                canvas.drawLine(x, ht, x - hl * 0.12f, ht + ht * 1.6f, stroke)
                x += hl * 0.25f
            }
        }
    }

    private fun drawConveyor(canvas: Canvas, pos: Vec2, angleDeg: Float, alpha: Int) {
        beam(canvas, pos, angleDeg, PartSpec.CONVEYOR_HALF, PartSpec.CONVEYOR_THICK,
            PartSpec.COL_CONVEYOR, 0xFF1B2631.toInt(), alpha)
        withTransform(canvas, pos, angleDeg) {
            val hl = PartSpec.CONVEYOR_HALF * scale
            fill.color = withAlpha(PartSpec.COL_CONVEYOR_BELT, alpha)
            // Direction chevrons point along +tangent (belt pushes that way).
            var x = -hl + hl * 0.3f
            while (x < hl) {
                val p = Path()
                p.moveTo(x, -dp(3f))
                p.lineTo(x + dp(7f), 0f)
                p.lineTo(x, dp(3f))
                canvas.drawPath(p, fill)
                x += hl * 0.3f
            }
        }
    }

    private fun drawSeesaw(canvas: Canvas, pos: Vec2, angleDeg: Float, alpha: Int) {
        beam(canvas, pos, angleDeg, PartSpec.SEESAW_HALF, PartSpec.SEESAW_THICK,
            PartSpec.COL_SEESAW, 0xFF6E4A29.toInt(), alpha)
        // Pivot triangle at the (unrotated) centre.
        val cx = toScreenX(pos.x)
        val cy = toScreenY(pos.y)
        val s = dp(14f)
        val p = Path()
        p.moveTo(cx, cy)
        p.lineTo(cx - s, cy + s * 1.4f)
        p.lineTo(cx + s, cy + s * 1.4f)
        p.close()
        fill.color = withAlpha(PartSpec.COL_SEESAW_PIVOT, alpha)
        canvas.drawPath(p, fill)
    }

    private fun drawFan(canvas: Canvas, pos: Vec2, angleDeg: Float, alpha: Int) {
        // Wind region (angleDeg: 0 up, 90 right, 180 down, 270 left).
        val r = Math.toRadians(angleDeg.toDouble())
        val dir = Vec2(sin(r).toFloat(), -cos(r).toFloat())
        val perp = dir.perp()
        val hw = PartSpec.FAN_WIDTH * 0.5f
        val depth = PartSpec.FAN_DEPTH
        val c0 = pos + perp * hw
        val c1 = pos - perp * hw
        val c2 = c0 + dir * depth
        val c3 = c1 + dir * depth
        val path = Path()
        path.moveTo(toScreenX(c0.x), toScreenY(c0.y))
        path.lineTo(toScreenX(c1.x), toScreenY(c1.y))
        path.lineTo(toScreenX(c3.x), toScreenY(c3.y))
        path.lineTo(toScreenX(c2.x), toScreenY(c2.y))
        path.close()
        fill.color = withAlpha(0x557FB3D5, min(alpha, 130))
        canvas.drawPath(path, fill)

        // Fan body.
        withTransform(canvas, pos, angleDeg) {
            val bw = 46f * scale
            val bh = 22f * scale
            fill.color = withAlpha(PartSpec.COL_FAN, alpha)
            canvas.drawRoundRect(RectF(-bw, -bh, bw, bh), dp(4f), dp(4f), fill)
            stroke.color = withAlpha(0xFF2E5A75.toInt(), alpha)
            stroke.strokeWidth = dp(2f)
            canvas.drawRoundRect(RectF(-bw, -bh, bw, bh), dp(4f), dp(4f), stroke)
            // blades
            fill.color = withAlpha(0xFF2E5A75.toInt(), alpha)
            canvas.drawCircle(0f, 0f, bh * 0.55f, fill)
        }
    }

    private fun drawWall(canvas: Canvas, pos: Vec2, angleDeg: Float, part: Part?) {
        val w = (part?.w ?: 60f)
        val h = (part?.h ?: 60f)
        withTransform(canvas, pos, angleDeg) {
            val r = RectF(-w * 0.5f * scale, -h * 0.5f * scale, w * 0.5f * scale, h * 0.5f * scale)
            fill.color = PartSpec.COL_WALL
            canvas.drawRect(r, fill)
            stroke.color = PartSpec.COL_WALL_EDGE
            stroke.strokeWidth = dp(2f)
            canvas.drawRect(r, stroke)
        }
    }

    private fun drawGoal(canvas: Canvas, pos: Vec2, part: Part?) {
        val w = (part?.w ?: 170f)
        val h = (part?.h ?: 150f)
        val hw = w * 0.5f * scale
        val hh = h * 0.5f * scale
        val cx = toScreenX(pos.x)
        val cy = toScreenY(pos.y)
        // Glow
        fill.color = 0x33F2A65A
        canvas.drawRect(cx - hw, cy - hh, cx + hw, cy + hh, fill)
        // Bucket: open top, solid bottom + sides.
        stroke.color = PartSpec.COL_GOAL
        stroke.strokeWidth = dp(5f)
        val p = Path()
        p.moveTo(cx - hw, cy - hh)
        p.lineTo(cx - hw, cy + hh)
        p.lineTo(cx + hw, cy + hh)
        p.lineTo(cx + hw, cy - hh)
        canvas.drawPath(p, stroke)
        text.textSize = dp(14f)
        text.color = PartSpec.COL_GOAL
        canvas.drawText("BUT", cx, cy - hh - dp(6f), text)
    }

    private fun drawBall(canvas: Canvas, kind: BallKind, pos: Vec2, target: Boolean) {
        val r = PartSpec.ballRadius(kind) * scale
        val cx = toScreenX(pos.x)
        val cy = toScreenY(pos.y)
        if (target) {
            fill.color = 0x66F2A65A
            canvas.drawCircle(cx, cy, r + dp(6f), fill)
        }
        fill.color = PartSpec.ballColor(kind)
        canvas.drawCircle(cx, cy, r, fill)
        // Highlight
        fill.color = 0x55FFFFFF
        canvas.drawCircle(cx - r * 0.3f, cy - r * 0.3f, r * 0.28f, fill)
        stroke.color = 0x66000000
        stroke.strokeWidth = dp(1.5f)
        canvas.drawCircle(cx, cy, r, stroke)
        if (kind == BallKind.BALLOON) {
            stroke.color = PartSpec.ballColor(kind)
            stroke.strokeWidth = dp(1.5f)
            canvas.drawLine(cx, cy + r, cx, cy + r + dp(14f), stroke)
        }
    }

    private fun drawSelection(canvas: Canvas, type: PartType, pos: Vec2, angleDeg: Float) {
        val r = hitRadius(type) * scale + dp(8f)
        val cx = toScreenX(pos.x)
        val cy = toScreenY(pos.y)
        stroke.color = 0xFFF2A65A.toInt()
        stroke.strokeWidth = dp(2.5f)
        canvas.drawCircle(cx, cy, r, stroke)
    }

    // ---- Palette ------------------------------------------------------------

    private fun drawPalette(canvas: Canvas) {
        val top = paletteTop()
        fill.color = 0xFF0F1626.toInt()
        canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), fill)
        stroke.color = 0xFF2A3A56.toInt()
        stroke.strokeWidth = dp(1.5f)
        canvas.drawLine(0f, top, width.toFloat(), top, stroke)

        val cw = paletteCellWidth()
        val types = paletteTypes
        for (i in types.indices) {
            val type = types[i]
            val cx = cw * i + cw / 2f
            val cy = top + paletteH / 2f - dp(8f)
            drawPaletteIcon(canvas, type, cx, cy, min(cw, paletteH) * 0.42f)
            val count = remaining[type] ?: 0
            text.textSize = dp(12f)
            text.color = if (count > 0) Color.WHITE else 0xFF6B7A94.toInt()
            canvas.drawText("${type.label}  x$count", cx, height - dp(8f), text)
            if (i > 0) {
                stroke.color = 0x22FFFFFF
                stroke.strokeWidth = dp(1f)
                canvas.drawLine(cw * i, top + dp(8f), cw * i, height - dp(20f), stroke)
            }
        }
    }

    private fun drawPaletteIcon(canvas: Canvas, type: PartType, cx: Float, cy: Float, s: Float) {
        when (type) {
            PartType.PLANK, PartType.LONG_PLANK -> {
                fill.color = PartSpec.COL_PLANK
                canvas.save(); canvas.translate(cx, cy); canvas.rotate(-18f)
                canvas.drawRoundRect(RectF(-s, -s * 0.18f, s, s * 0.18f), s * 0.18f, s * 0.18f, fill)
                canvas.restore()
            }
            PartType.TRAMPOLINE -> {
                fill.color = PartSpec.COL_TRAMPOLINE
                canvas.drawRoundRect(RectF(cx - s, cy - s * 0.2f, cx + s, cy + s * 0.2f), s * 0.2f, s * 0.2f, fill)
            }
            PartType.CONVEYOR -> {
                fill.color = PartSpec.COL_CONVEYOR
                canvas.drawRoundRect(RectF(cx - s, cy - s * 0.24f, cx + s, cy + s * 0.24f), s * 0.24f, s * 0.24f, fill)
                fill.color = PartSpec.COL_CONVEYOR_BELT
                val p = Path(); p.moveTo(cx - s * 0.3f, cy - dp(3f)); p.lineTo(cx - s * 0.3f + dp(7f), cy); p.lineTo(cx - s * 0.3f, cy + dp(3f)); canvas.drawPath(p, fill)
            }
            PartType.SEESAW -> {
                fill.color = PartSpec.COL_SEESAW
                canvas.save(); canvas.translate(cx, cy); canvas.rotate(-12f)
                canvas.drawRoundRect(RectF(-s, -s * 0.16f, s, s * 0.16f), s * 0.16f, s * 0.16f, fill)
                canvas.restore()
                val tri = Path(); tri.moveTo(cx, cy + s * 0.1f); tri.lineTo(cx - s * 0.28f, cy + s * 0.55f); tri.lineTo(cx + s * 0.28f, cy + s * 0.55f); tri.close()
                fill.color = PartSpec.COL_SEESAW_PIVOT; canvas.drawPath(tri, fill)
            }
            PartType.FAN -> {
                fill.color = PartSpec.COL_FAN
                canvas.drawRoundRect(RectF(cx - s, cy - s * 0.5f, cx + s, cy + s * 0.5f), dp(4f), dp(4f), fill)
                fill.color = 0xFF2E5A75.toInt(); canvas.drawCircle(cx, cy, s * 0.34f, fill)
            }
            PartType.BOWLING_BALL, PartType.BASKETBALL, PartType.BALLOON, PartType.START_BALL -> {
                fill.color = PartSpec.ballColor(when (type) {
                    PartType.BOWLING_BALL -> BallKind.BOWLING
                    PartType.BASKETBALL -> BallKind.BASKET
                    PartType.BALLOON -> BallKind.BALLOON
                    else -> BallKind.GENERIC
                })
                canvas.drawCircle(cx, cy, s * 0.75f, fill)
                fill.color = 0x55FFFFFF
                canvas.drawCircle(cx - s * 0.22f, cy - s * 0.22f, s * 0.2f, fill)
            }
            else -> {
                fill.color = PartSpec.COL_WALL
                canvas.drawRect(cx - s * 0.7f, cy - s * 0.7f, cx + s * 0.7f, cy + s * 0.7f, fill)
            }
        }
    }

    private fun drawBanner(canvas: Canvas) {
        fill.color = 0xAA0E1726.toInt()
        canvas.drawRect(0f, 0f, width.toFloat(), paletteTop(), fill)
        text.color = 0xFFF2A65A.toInt()
        text.textSize = dp(44f)
        canvas.drawText("Résolu ! 🎉", width / 2f, paletteTop() / 2f, text)
        text.color = Color.WHITE
        text.textSize = dp(16f)
        canvas.drawText("Appuie sur ▶ (niveau suivant) ou ↺ pour rejouer",
            width / 2f, paletteTop() / 2f + dp(36f), text)
    }

    private fun withAlpha(color: Int, alpha: Int): Int {
        if (alpha >= 255) return color
        return (color and 0x00FFFFFF) or (alpha shl 24)
    }
}
