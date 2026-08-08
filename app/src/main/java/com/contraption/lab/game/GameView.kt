package com.contraption.lab.game

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * The whole game lives in this single custom View: it owns the scene, the
 * physics [Machine], the on-canvas UI, touch handling and the frame loop.
 */
class GameView(context: Context) : View(context), Choreographer.FrameCallback {

    private enum class Mode { EDIT, RUN }
    private enum class Overlay { NONE, MENU, WIN }

    // ---- Scene state ---------------------------------------------------
    private val parts = ArrayList<Part>()
    private var tray: List<TrayItem> = emptyList()
    private val machine = Machine()
    private var levelIndex = 0
    private var mode = Mode.EDIT
    private var overlay = Overlay.NONE

    // ---- Interaction state --------------------------------------------
    private var selected: Part? = null
    private var draggingNew: Part? = null
    private var draggingExisting: Part? = null
    private var grabOffset = Vec2.ZERO

    // ---- Layout --------------------------------------------------------
    private var scale = 1f
    private var offX = 0f
    private var offY = 0f
    private var topBarH = 0f
    private var trayH = 0f
    private val btnPlay = RectF()
    private val btnClear = RectF()
    private val btnMenu = RectF()
    private val toolRot = RectF()
    private val toolRotR = RectF()
    private val toolDel = RectF()
    private val btnOverlay = RectF()
    private val menuRows = ArrayList<RectF>()

    // ---- Loop ----------------------------------------------------------
    private var looping = false
    private var lastNs = 0L

    // ---- Paints --------------------------------------------------------
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER
    }
    private val textL = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

    init {
        isFocusable = true
        loadLevel(0)
    }

    // =====================================================================
    // Level / lifecycle
    // =====================================================================

    private fun loadLevel(index: Int) {
        levelIndex = ((index % Levels.all.size) + Levels.all.size) % Levels.all.size
        val level = Levels.all[levelIndex]
        parts.clear()
        for (p in level.fixedParts) parts.add(p.copy())
        tray = level.tray.map { TrayItem(it.type, it.total) }
        selected = null
        draggingNew = null
        draggingExisting = null
        mode = Mode.EDIT
        overlay = Overlay.NONE
        invalidate()
    }

    private fun startRun() {
        selected = null
        machine.build(parts)
        mode = Mode.RUN
        invalidate()
    }

    private fun stopRun() {
        mode = Mode.EDIT
        overlay = Overlay.NONE
        invalidate()
    }

    private fun clearPlaced() {
        parts.removeAll { it.trayIndex >= 0 }
        tray.forEach { it.used = 0 }
        selected = null
        invalidate()
    }

    fun onBack(): Boolean {
        return when {
            overlay == Overlay.MENU -> { overlay = Overlay.NONE; invalidate(); true }
            mode == Mode.RUN -> { stopRun(); true }
            else -> false
        }
    }

    // =====================================================================
    // Frame loop
    // =====================================================================

    fun resume() {
        if (!looping) {
            looping = true
            lastNs = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun pause() {
        looping = false
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!looping) return
        val dt = if (lastNs == 0L) 0f else (frameTimeNanos - lastNs) / 1_000_000_000f
        lastNs = frameTimeNanos

        if (mode == Mode.RUN && overlay == Overlay.NONE) {
            machine.step(dt)
            if (machine.won) overlay = Overlay.WIN
        }
        invalidate()
        Choreographer.getInstance().postFrameCallback(this)
    }

    // =====================================================================
    // Layout
    // =====================================================================

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        topBarH = h * 0.085f
        trayH = h * 0.14f
        val boardW = w.toFloat()
        val boardH = h - topBarH - trayH
        scale = min(boardW / World.W, boardH / World.H)
        offX = (boardW - World.W * scale) / 2f
        offY = topBarH + (boardH - World.H * scale) / 2f

        // Top-bar buttons.
        val bw = w * 0.24f
        val bh = topBarH * 0.66f
        val by = (topBarH - bh) / 2f
        btnPlay.set(w - bw - 16f, by, w - 16f, by + bh)
        btnClear.set(w - bw * 2 - 28f, by, w - bw - 28f, by + bh)
        btnMenu.set(16f, by, 16f + bw * 0.8f, by + bh)

        text.textSize = topBarH * 0.34f
        textL.textSize = topBarH * 0.30f
    }

    // =====================================================================
    // Coordinate transforms
    // =====================================================================

    private fun worldToScreenX(x: Float) = offX + x * scale
    private fun worldToScreenY(y: Float) = offY + y * scale
    private fun s(len: Float) = len * scale
    private fun screenToWorld(px: Float, py: Float) = Vec2((px - offX) / scale, (py - offY) / scale)

    // =====================================================================
    // Rendering
    // =====================================================================

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(15, 18, 28))

        // Board backdrop.
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(30, 38, 58)
        canvas.drawRect(offX, offY, offX + s(World.W), offY + s(World.H), paint)

        drawStructure(canvas)
        drawMovers(canvas)
        if (mode == Mode.EDIT) drawSelection(canvas)
        draggingNew?.let { drawPart(canvas, it, it.angle, ghost = true) }

        drawTopBar(canvas)
        drawTray(canvas)
        drawHint(canvas)

        when (overlay) {
            Overlay.MENU -> drawMenu(canvas)
            Overlay.WIN -> drawWin(canvas)
            Overlay.NONE -> {}
        }
    }

    /** Static scene pieces (everything except balls, balloons and the seesaw arm). */
    private fun drawStructure(canvas: Canvas) {
        for (p in parts) {
            when (p.type) {
                PartType.PLANK, PartType.WALL, PartType.CONVEYOR, PartType.TRAMPOLINE,
                PartType.PEG, PartType.FAN, PartType.GOAL -> drawPart(canvas, p, p.angle)
                else -> {}
            }
        }
    }

    /** Balls, balloons and the seesaw arm — animated during a run. */
    private fun drawMovers(canvas: Canvas) {
        if (mode == Mode.RUN) {
            for (s in machine.seesaws) drawSeesawArm(canvas, s.pivot, s.halfLen * 2f, s.angle)
            for (c in machine.circles) {
                when (c.type) {
                    PartType.BALL -> drawMarble(canvas, c.pos, c.r)
                    PartType.BALLOON -> drawBalloon(canvas, c.pos, c.r)
                    else -> {}
                }
            }
        } else {
            for (p in parts) {
                when (p.type) {
                    PartType.SEESAW -> drawSeesawArm(canvas, p.pos, p.length, p.angle)
                    PartType.BALL -> drawMarble(canvas, p.pos, Phys.BALL_R)
                    PartType.BALLOON -> drawBalloon(canvas, p.pos, Phys.BALLOON_R)
                    else -> {}
                }
            }
        }
    }

    private fun drawPart(canvas: Canvas, p: Part, angle: Float, ghost: Boolean = false) {
        val a = if (ghost) 150 else 255
        when (p.type) {
            PartType.PLANK -> drawBar(canvas, p.pos, p.length, angle, Phys.PLANK_RAD,
                Color.argb(a, 196, 150, 92), Color.argb(a, 120, 86, 48))
            PartType.WALL -> drawBar(canvas, p.pos, p.length, angle, Phys.WALL_RAD,
                Color.argb(a, 90, 100, 120), Color.argb(a, 55, 63, 80))
            PartType.CONVEYOR -> drawConveyor(canvas, p.pos, p.length, angle, a)
            PartType.TRAMPOLINE -> drawBar(canvas, p.pos, p.length, angle, Phys.PLANK_RAD,
                Color.argb(a, 90, 200, 130), Color.argb(a, 40, 130, 80))
            PartType.PEG -> drawCircleShape(canvas, p.pos, Phys.PEG_R,
                Color.argb(a, 150, 160, 180), Color.argb(a, 90, 100, 120))
            PartType.SEESAW -> drawSeesawArm(canvas, p.pos, p.length, angle)
            PartType.BALL -> drawMarble(canvas, p.pos, Phys.BALL_R)
            PartType.BALLOON -> drawBalloon(canvas, p.pos, Phys.BALLOON_R)
            PartType.FAN -> drawFan(canvas, p.pos, angle, a)
            PartType.GOAL -> drawGoal(canvas, p.pos)
        }
    }

    private fun drawBar(canvas: Canvas, c: Vec2, len: Float, angle: Float, rad: Float,
                        fill: Int, edge: Int) {
        canvas.save()
        canvas.translate(worldToScreenX(c.x), worldToScreenY(c.y))
        canvas.rotate((angle * 180f / PI).toFloat())
        val hl = s(len / 2f)
        val r = s(rad)
        val rect = RectF(-hl - r, -r, hl + r, r)
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawRoundRect(rect, r, r, paint)
        stroke.color = edge
        stroke.strokeWidth = s(3f)
        canvas.drawRoundRect(rect, r, r, stroke)
        canvas.restore()
    }

    private fun drawConveyor(canvas: Canvas, c: Vec2, len: Float, angle: Float, a: Int) {
        drawBar(canvas, c, len, angle, Phys.PLANK_RAD,
            Color.argb(a, 60, 66, 82), Color.argb(a, 35, 40, 52))
        canvas.save()
        canvas.translate(worldToScreenX(c.x), worldToScreenY(c.y))
        canvas.rotate((angle * 180f / PI).toFloat())
        val hl = s(len / 2f)
        paint.color = Color.argb(a, 230, 200, 70)
        paint.style = Paint.Style.FILL
        // Chevrons indicating travel direction (a -> b, i.e. +x).
        var x = -hl + s(30f)
        while (x < hl - s(30f)) {
            val path = Path()
            path.moveTo(x, -s(6f)); path.lineTo(x + s(16f), 0f); path.lineTo(x, s(6f))
            canvas.drawPath(path, paint)
            x += s(46f)
        }
        canvas.restore()
    }

    private fun drawSeesawArm(canvas: Canvas, pivot: Vec2, len: Float, angle: Float) {
        drawBar(canvas, pivot, len, angle, Phys.SEESAW_RAD,
            Color.rgb(210, 120, 90), Color.rgb(140, 70, 50))
        // Axle hub.
        drawCircleShape(canvas, pivot, 26f, Color.rgb(70, 78, 96), Color.rgb(40, 46, 60))
    }

    private fun drawFan(canvas: Canvas, c: Vec2, angle: Float, a: Int) {
        // Wind region.
        canvas.save()
        canvas.translate(worldToScreenX(c.x), worldToScreenY(c.y))
        canvas.rotate((angle * 180f / PI).toFloat())
        paint.style = Paint.Style.FILL
        paint.color = Color.argb((a * 0.18f).toInt(), 120, 200, 255)
        val w = s(Phys.FAN_WIDTH / 2f)
        canvas.drawRect(0f, -w, s(Phys.FAN_LENGTH), w, paint)
        canvas.restore()
        // Housing.
        drawCircleShape(canvas, c, 52f, Color.argb(a, 80, 90, 110), Color.argb(a, 45, 52, 68))
        canvas.save()
        canvas.translate(worldToScreenX(c.x), worldToScreenY(c.y))
        canvas.rotate((angle * 180f / PI).toFloat())
        paint.color = Color.argb(a, 200, 210, 230)
        for (k in 0 until 4) {
            canvas.save()
            canvas.rotate(90f * k)
            val path = Path()
            path.moveTo(0f, 0f)
            path.quadTo(s(40f), -s(14f), s(44f), 0f)
            path.quadTo(s(40f), s(14f), 0f, 0f)
            canvas.drawPath(path, paint)
            canvas.restore()
        }
        canvas.restore()
    }

    private fun drawGoal(canvas: Canvas, c: Vec2) {
        val hw = s(Phys.GOAL_W / 2f)
        val hh = s(Phys.GOAL_H / 2f)
        val cx = worldToScreenX(c.x)
        val cy = worldToScreenY(c.y)
        paint.style = Paint.Style.FILL
        // Glow.
        paint.color = Color.argb(60, 90, 230, 140)
        canvas.drawRoundRect(cx - hw - 10, cy - hh - 10, cx + hw + 10, cy + hh + 10, 24f, 24f, paint)
        // Cup body (open top).
        val t = s(Phys.GOAL_WALL_RAD)
        paint.color = Color.rgb(60, 180, 110)
        canvas.drawRect(cx - hw, cy - hh, cx - hw + t, cy + hh, paint) // left wall
        canvas.drawRect(cx + hw - t, cy - hh, cx + hw, cy + hh, paint) // right wall
        canvas.drawRect(cx - hw, cy + hh - t, cx + hw, cy + hh, paint) // floor
        // Inner shade.
        paint.color = Color.argb(90, 30, 90, 55)
        canvas.drawRect(cx - hw + t, cy - hh, cx + hw - t, cy + hh - t, paint)
        // Flag.
        stroke.color = Color.rgb(230, 240, 235); stroke.strokeWidth = s(4f)
        canvas.drawLine(cx, cy - hh, cx, cy - hh - s(60f), stroke)
        paint.color = Color.rgb(230, 90, 90)
        val fp = Path()
        fp.moveTo(cx, cy - hh - s(60f)); fp.lineTo(cx + s(46f), cy - hh - s(46f))
        fp.lineTo(cx, cy - hh - s(32f)); fp.close()
        canvas.drawPath(fp, paint)
    }

    private fun drawCircleShape(canvas: Canvas, c: Vec2, r: Float, fill: Int, edge: Int) {
        paint.style = Paint.Style.FILL
        paint.color = fill
        canvas.drawCircle(worldToScreenX(c.x), worldToScreenY(c.y), s(r), paint)
        stroke.color = edge; stroke.strokeWidth = s(3f)
        canvas.drawCircle(worldToScreenX(c.x), worldToScreenY(c.y), s(r), stroke)
    }

    private fun drawMarble(canvas: Canvas, c: Vec2, r: Float) {
        val cx = worldToScreenX(c.x); val cy = worldToScreenY(c.y); val rr = s(r)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(90, 200, 224)
        canvas.drawCircle(cx, cy, rr, paint)
        paint.color = Color.rgb(185, 238, 247)
        canvas.drawCircle(cx - rr * 0.32f, cy - rr * 0.32f, rr * 0.34f, paint)
        stroke.color = Color.rgb(40, 120, 150); stroke.strokeWidth = s(3f)
        canvas.drawCircle(cx, cy, rr, stroke)
    }

    private fun drawBalloon(canvas: Canvas, c: Vec2, r: Float) {
        val cx = worldToScreenX(c.x); val cy = worldToScreenY(c.y); val rr = s(r)
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(230, 96, 120)
        canvas.drawCircle(cx, cy, rr, paint)
        paint.color = Color.rgb(250, 180, 195)
        canvas.drawCircle(cx - rr * 0.3f, cy - rr * 0.35f, rr * 0.28f, paint)
        stroke.color = Color.rgb(150, 50, 70); stroke.strokeWidth = s(3f)
        canvas.drawCircle(cx, cy, rr, stroke)
        // Knot + string.
        stroke.strokeWidth = s(2f)
        canvas.drawLine(cx, cy + rr, cx, cy + rr + s(26f), stroke)
    }

    private fun drawSelection(canvas: Canvas) {
        val p = selected ?: return
        val cx = worldToScreenX(p.pos.x)
        val cy = worldToScreenY(p.pos.y)
        stroke.color = Color.rgb(255, 214, 90); stroke.strokeWidth = s(3f)
        canvas.drawCircle(cx, cy, s(90f), stroke)

        // Tool buttons above the part.
        val size = topBarH * 0.62f
        val gap = size * 0.25f
        val ty = (cy - s(120f) - size).coerceAtLeast(topBarH + 8f)
        toolRot.set(cx - size * 1.5f - gap, ty, cx - size * 0.5f - gap, ty + size)
        toolDel.set(cx - size * 0.5f, ty, cx + size * 0.5f, ty + size)
        toolRotR.set(cx + size * 0.5f + gap, ty, cx + size * 1.5f + gap, ty + size)

        if (p.rotatable) {
            drawToolBtn(canvas, toolRot, "⟲", Color.rgb(70, 110, 170))
            drawToolBtn(canvas, toolRotR, "⟳", Color.rgb(70, 110, 170))
        }
        drawToolBtn(canvas, toolDel, "✕", Color.rgb(180, 70, 70))
    }

    private fun drawToolBtn(canvas: Canvas, r: RectF, label: String, color: Int) {
        paint.style = Paint.Style.FILL; paint.color = color
        canvas.drawRoundRect(r, r.height() * 0.25f, r.height() * 0.25f, paint)
        text.textSize = r.height() * 0.5f
        canvas.drawText(label, r.centerX(), r.centerY() + r.height() * 0.18f, text)
    }

    private fun drawTopBar(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(22, 26, 38)
        canvas.drawRect(0f, 0f, width.toFloat(), topBarH, paint)

        drawButton(canvas, btnMenu, "Levels", Color.rgb(70, 78, 96))
        drawButton(canvas, btnClear, "Clear", Color.rgb(120, 80, 60))
        if (mode == Mode.EDIT)
            drawButton(canvas, btnPlay, "▶ Play", Color.rgb(60, 160, 90))
        else
            drawButton(canvas, btnPlay, "■ Stop", Color.rgb(170, 80, 70))
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String, color: Int) {
        paint.style = Paint.Style.FILL; paint.color = color
        canvas.drawRoundRect(r, r.height() * 0.28f, r.height() * 0.28f, paint)
        text.textSize = r.height() * 0.42f
        canvas.drawText(label, r.centerX(), r.centerY() + r.height() * 0.15f, text)
    }

    private fun drawHint(canvas: Canvas) {
        if (mode != Mode.EDIT) return
        val level = Levels.all[levelIndex]
        textL.textSize = topBarH * 0.26f
        textL.color = Color.argb(210, 235, 235, 245)
        textL.textAlign = Paint.Align.CENTER
        val y = offY + s(40f)
        canvas.drawText(level.hint, width / 2f, y, textL)
        textL.textAlign = Paint.Align.LEFT
    }

    private fun drawTray(canvas: Canvas) {
        val top = height - trayH
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(22, 26, 38)
        canvas.drawRect(0f, top, width.toFloat(), height.toFloat(), paint)

        if (tray.isEmpty()) return
        val n = tray.size
        val slotW = width.toFloat() / n
        val pad = trayH * 0.14f
        for (i in 0 until n) {
            val item = tray[i]
            val cx = slotW * i + slotW / 2f
            val cy = top + trayH / 2f
            val r = (min(slotW, trayH) / 2f - pad)
            paint.color = if (item.remaining > 0) Color.rgb(40, 48, 66) else Color.rgb(30, 34, 44)
            canvas.drawRoundRect(cx - r, cy - r, cx + r, cy + r, r * 0.25f, r * 0.25f, paint)
            drawPartIcon(canvas, item.type, cx, cy, r * 1.1f, item.remaining > 0)
            // Remaining count badge.
            text.textSize = trayH * 0.24f
            text.color = if (item.remaining > 0) Color.WHITE else Color.rgb(120, 120, 130)
            canvas.drawText("×${item.remaining}", cx + r * 0.55f, cy + r * 0.85f, text)
            text.color = Color.WHITE
        }
    }

    /** Small schematic icon for the tray, drawn in screen space. */
    private fun drawPartIcon(canvas: Canvas, type: PartType, cx: Float, cy: Float, r: Float, on: Boolean) {
        val a = if (on) 255 else 110
        paint.style = Paint.Style.FILL
        when (type) {
            PartType.PLANK -> {
                paint.color = Color.argb(a, 196, 150, 92)
                canvas.save(); canvas.translate(cx, cy); canvas.rotate(-20f)
                canvas.drawRoundRect(-r * 0.8f, -r * 0.14f, r * 0.8f, r * 0.14f, r * 0.14f, r * 0.14f, paint)
                canvas.restore()
            }
            PartType.WALL -> {
                paint.color = Color.argb(a, 90, 100, 120)
                canvas.drawRoundRect(cx - r * 0.7f, cy - r * 0.3f, cx + r * 0.7f, cy + r * 0.3f, r * 0.2f, r * 0.2f, paint)
            }
            PartType.TRAMPOLINE -> {
                paint.color = Color.argb(a, 90, 200, 130)
                canvas.save(); canvas.translate(cx, cy); canvas.rotate(-12f)
                canvas.drawRoundRect(-r * 0.8f, -r * 0.14f, r * 0.8f, r * 0.14f, r * 0.14f, r * 0.14f, paint)
                canvas.restore()
            }
            PartType.CONVEYOR -> {
                paint.color = Color.argb(a, 60, 66, 82)
                canvas.drawRoundRect(cx - r * 0.8f, cy - r * 0.16f, cx + r * 0.8f, cy + r * 0.16f, r * 0.16f, r * 0.16f, paint)
                paint.color = Color.argb(a, 230, 200, 70)
                val p = Path(); p.moveTo(cx - r * 0.2f, cy - r * 0.1f); p.lineTo(cx + r * 0.1f, cy); p.lineTo(cx - r * 0.2f, cy + r * 0.1f)
                canvas.drawPath(p, paint)
            }
            PartType.PEG -> {
                paint.color = Color.argb(a, 150, 160, 180)
                canvas.drawCircle(cx, cy, r * 0.4f, paint)
            }
            PartType.SEESAW -> {
                paint.color = Color.argb(a, 210, 120, 90)
                canvas.save(); canvas.translate(cx, cy); canvas.rotate(-14f)
                canvas.drawRoundRect(-r * 0.8f, -r * 0.13f, r * 0.8f, r * 0.13f, r * 0.13f, r * 0.13f, paint)
                canvas.restore()
                paint.color = Color.argb(a, 70, 78, 96)
                canvas.drawCircle(cx, cy, r * 0.2f, paint)
            }
            PartType.FAN -> {
                paint.color = Color.argb(a, 80, 90, 110)
                canvas.drawCircle(cx, cy, r * 0.5f, paint)
                paint.color = Color.argb(a, 200, 210, 230)
                for (k in 0 until 4) {
                    canvas.save(); canvas.translate(cx, cy); canvas.rotate(90f * k)
                    val p = Path(); p.moveTo(0f, 0f); p.quadTo(r * 0.4f, -r * 0.14f, r * 0.44f, 0f); p.quadTo(r * 0.4f, r * 0.14f, 0f, 0f)
                    canvas.drawPath(p, paint); canvas.restore()
                }
            }
            PartType.BALLOON -> {
                paint.color = Color.argb(a, 230, 96, 120)
                canvas.drawCircle(cx, cy - r * 0.1f, r * 0.42f, paint)
            }
            PartType.BALL -> {
                paint.color = Color.argb(a, 90, 200, 224)
                canvas.drawCircle(cx, cy, r * 0.4f, paint)
            }
            PartType.GOAL -> {
                paint.color = Color.argb(a, 60, 180, 110)
                canvas.drawRect(cx - r * 0.5f, cy - r * 0.4f, cx + r * 0.5f, cy + r * 0.4f, paint)
            }
        }
    }

    private fun drawMenu(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(220, 10, 12, 20)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        text.textSize = topBarH * 0.5f
        text.color = Color.WHITE
        canvas.drawText("Select a Level", width / 2f, topBarH * 1.4f, text)

        menuRows.clear()
        val rowH = height * 0.09f
        var y = topBarH * 2f
        val mw = width * 0.86f
        val mx = (width - mw) / 2f
        for (i in Levels.all.indices) {
            val r = RectF(mx, y, mx + mw, y + rowH * 0.82f)
            menuRows.add(r)
            paint.color = if (i == levelIndex) Color.rgb(50, 80, 60) else Color.rgb(38, 44, 60)
            canvas.drawRoundRect(r, rowH * 0.2f, rowH * 0.2f, paint)
            textL.textSize = rowH * 0.34f
            textL.color = Color.WHITE
            canvas.drawText(Levels.all[i].name, r.left + 28f, r.centerY() + rowH * 0.12f, textL)
            y += rowH
        }
    }

    private fun drawWin(canvas: Canvas) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(210, 8, 20, 12)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
        text.color = Color.rgb(140, 240, 170)
        text.textSize = topBarH * 0.7f
        canvas.drawText("Level Complete!", width / 2f, height * 0.42f, text)
        val bw = width * 0.5f; val bh = topBarH * 0.9f
        btnOverlay.set(width / 2f - bw / 2f, height * 0.52f, width / 2f + bw / 2f, height * 0.52f + bh)
        drawButton(canvas, btnOverlay, "Next Level ▶", Color.rgb(60, 160, 90))
    }

    // =====================================================================
    // Input
    // =====================================================================

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return onDown(x, y)
            MotionEvent.ACTION_MOVE -> return onMove(x, y)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return onUp(y)
        }
        return true
    }

    private fun onDown(x: Float, y: Float): Boolean {
        // Overlays intercept everything.
        if (overlay == Overlay.WIN) {
            if (btnOverlay.contains(x, y)) loadLevel(levelIndex + 1)
            return true
        }
        if (overlay == Overlay.MENU) {
            for (i in menuRows.indices) if (menuRows[i].contains(x, y)) { loadLevel(i); return true }
            overlay = Overlay.NONE; invalidate(); return true
        }

        // Global buttons.
        if (btnMenu.contains(x, y)) { overlay = Overlay.MENU; invalidate(); return true }
        if (btnPlay.contains(x, y)) { if (mode == Mode.EDIT) startRun() else stopRun(); return true }
        if (mode == Mode.EDIT && btnClear.contains(x, y)) { clearPlaced(); return true }

        if (mode == Mode.RUN) return true // no editing while running

        // Selection tool buttons.
        selected?.let { sel ->
            if (sel.rotatable && toolRot.contains(x, y)) { sel.angle -= (PI / 12).toFloat(); invalidate(); return true }
            if (sel.rotatable && toolRotR.contains(x, y)) { sel.angle += (PI / 12).toFloat(); invalidate(); return true }
            if (toolDel.contains(x, y)) { deletePart(sel); return true }
        }

        // Tray → start dragging a new part.
        val ti = trayHitTest(x, y)
        if (ti >= 0 && tray[ti].remaining > 0) {
            val w = clampToBoard(screenToWorld(x, y))
            draggingNew = Part(tray[ti].type, w, angle = defaultAngle(tray[ti].type),
                length = defaultLength(tray[ti].type), trayIndex = ti)
            selected = null
            invalidate()
            return true
        }

        // Grab an existing movable part.
        if (y > topBarH && y < height - trayH) {
            val w = screenToWorld(x, y)
            val hit = partHitTest(w)
            if (hit != null && hit.movable) {
                selected = hit
                draggingExisting = hit
                grabOffset = hit.pos - w
                invalidate()
                return true
            }
            selected = null
            invalidate()
        }
        return true
    }

    private fun onMove(x: Float, y: Float): Boolean {
        draggingNew?.let {
            it.pos = clampToBoard(screenToWorld(x, y))
            invalidate(); return true
        }
        draggingExisting?.let {
            it.pos = clampToBoard(screenToWorld(x, y) + grabOffset)
            invalidate(); return true
        }
        return true
    }

    private fun onUp(y: Float): Boolean {
        draggingNew?.let { np ->
            val onBoard = y > topBarH && y < height - trayH
            if (onBoard) {
                parts.add(np)
                tray[np.trayIndex].used++
                selected = np
            }
            draggingNew = null
            invalidate()
        }
        draggingExisting = null
        return true
    }

    private fun deletePart(p: Part) {
        if (p.trayIndex in tray.indices) tray[p.trayIndex].used--
        parts.remove(p)
        if (selected === p) selected = null
        invalidate()
    }

    private fun trayHitTest(x: Float, y: Float): Int {
        if (y < height - trayH) return -1
        if (tray.isEmpty()) return -1
        val slotW = width.toFloat() / tray.size
        val idx = (x / slotW).toInt()
        return if (idx in tray.indices) idx else -1
    }

    /** Topmost part under [w], player-placed parts taking priority. */
    private fun partHitTest(w: Vec2): Part? {
        var best: Part? = null
        var bestScore = -1
        for (p in parts) {
            if (!hitsPart(p, w)) continue
            val score = if (p.trayIndex >= 0) 2 else if (p.movable) 1 else 0
            if (score >= bestScore) { best = p; bestScore = score }
        }
        return best
    }

    private fun hitsPart(p: Part, w: Vec2): Boolean {
        val tol = 26f
        return when (p.type) {
            PartType.BALL -> p.pos.distanceTo(w) <= Phys.BALL_R + tol
            PartType.BALLOON -> p.pos.distanceTo(w) <= Phys.BALLOON_R + tol
            PartType.PEG -> p.pos.distanceTo(w) <= Phys.PEG_R + tol
            PartType.FAN -> p.pos.distanceTo(w) <= 70f
            PartType.GOAL -> {
                val dx = kotlin.math.abs(p.pos.x - w.x); val dy = kotlin.math.abs(p.pos.y - w.y)
                dx <= Phys.GOAL_W / 2f && dy <= Phys.GOAL_H / 2f
            }
            else -> { // bar-like
                val dir = Vec2(cos(p.angle), sin(p.angle))
                val half = dir * (p.length / 2f)
                val d = Vec2.closestOnSegment(w, p.pos - half, p.pos + half)
                d.distanceTo(w) <= Phys.WALL_RAD + tol
            }
        }
    }

    private fun defaultLength(type: PartType): Float = when (type) {
        PartType.CONVEYOR, PartType.SEESAW -> 420f
        PartType.WALL -> 300f
        else -> 260f
    }

    private fun defaultAngle(type: PartType): Float =
        if (type == PartType.PLANK || type == PartType.TRAMPOLINE) (-PI / 8).toFloat() else 0f

    private fun clampToBoard(w: Vec2): Vec2 {
        val m = 20f
        return Vec2(w.x.coerceIn(m, World.W - m), w.y.coerceIn(m, World.H - m))
    }
}
