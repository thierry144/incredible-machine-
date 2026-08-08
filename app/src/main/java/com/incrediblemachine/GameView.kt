package com.incrediblemachine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.incrediblemachine.engine.PhysicsWorld
import com.incrediblemachine.engine.Segment
import com.incrediblemachine.engine.Vec2
import com.incrediblemachine.model.Layout
import com.incrediblemachine.model.LevelBank
import com.incrediblemachine.model.Part
import com.incrediblemachine.model.PartType
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The whole game surface: renders the board in a fixed design space (1280x720),
 * lets the player drag pieces from the tray, and runs the physics simulation.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private enum class State { EDIT, RUN, SOLVED }

    private val levels = LevelBank.levels
    private var levelIndex = 0
    private var level = levels[0]

    private val userParts = ArrayList<Part>()
    private val remaining = HashMap<PartType, Int>()
    private var world: PhysicsWorld? = null
    private var state = State.EDIT
    private var runTime = 0f

    // View->design transform.
    private var scale = 1f
    private var ox = 0f
    private var oy = 0f

    // Drag state.
    private var dragging: Part? = null
    private var draggingFromTray = false
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var dragMoved = false

    private val lock = Any()
    private var thread: GameThread? = null

    // Paints (reused).
    private val pFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
    }

    // UI regions (design space).
    private val runBtn = RectF(1006f, 624f, 1266f, 706f)
    private val resetBtn = RectF(858f, 624f, 998f, 706f)
    private val prevBtn = RectF(724f, 624f, 784f, 706f)
    private val nextBtn = RectF(790f, 624f, 850f, 706f)
    private val winNextBtn = RectF(490f, 316f, 790f, 392f)

    init {
        holder.addCallback(this)
        isFocusable = true
        loadLevel(0)
    }

    // ---------------------------------------------------------------- lifecycle

    override fun surfaceCreated(holder: SurfaceHolder) {
        val t = GameThread(holder, this)
        t.running = true
        t.start()
        thread = t
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        scale = min(width / Layout.DESIGN_W, height / Layout.DESIGN_H)
        ox = (width - Layout.DESIGN_W * scale) / 2f
        oy = (height - Layout.DESIGN_H * scale) / 2f
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        val t = thread ?: return
        t.running = false
        var retry = true
        while (retry) {
            try {
                t.join()
                retry = false
            } catch (_: InterruptedException) {
            }
        }
        thread = null
    }

    // ---------------------------------------------------------------- game state

    private fun loadLevel(index: Int) = synchronized(lock) {
        levelIndex = ((index % levels.size) + levels.size) % levels.size
        level = levels[levelIndex]
        userParts.clear()
        remaining.clear()
        for (item in level.tray) remaining[item.type] = item.count
        world = null
        state = State.EDIT
        dragging = null
        runTime = 0f
    }

    private fun startRun() {
        world = level.buildWorld(userParts)
        state = State.RUN
        runTime = 0f
    }

    private fun stopRun() {
        world = null
        state = State.EDIT
        runTime = 0f
    }

    fun update(dt: Float) = synchronized(lock) {
        if (state == State.RUN) {
            world?.let { w ->
                w.step(dt)
                runTime += dt
                if (w.solved) state = State.SOLVED
            }
        }
    }

    // ---------------------------------------------------------------- input

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dx = (event.x - ox) / scale
        val dy = (event.y - oy) / scale
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> synchronized(lock) { onDown(dx, dy) }
            MotionEvent.ACTION_MOVE -> synchronized(lock) { onMove(dx, dy) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                synchronized(lock) { onUp(dx, dy) }
        }
        return true
    }

    private fun onDown(dx: Float, dy: Float) {
        if (state == State.SOLVED) {
            if (winNextBtn.contains(dx, dy)) loadLevel(levelIndex + 1)
            return
        }

        // Control buttons.
        if (runBtn.contains(dx, dy)) {
            if (state == State.EDIT) startRun() else stopRun()
            return
        }
        if (resetBtn.contains(dx, dy)) { stopRun(); return }
        if (prevBtn.contains(dx, dy)) { loadLevel(levelIndex - 1); return }
        if (nextBtn.contains(dx, dy)) { loadLevel(levelIndex + 1); return }

        if (state != State.EDIT) return

        // Tray items.
        val trayIndex = trayItemAt(dx, dy)
        if (trayIndex >= 0) {
            val item = level.tray[trayIndex]
            if ((remaining[item.type] ?: 0) > 0) {
                dragging = Part(item.type, dx, clampY(dy), initialAngle(item.type))
                draggingFromTray = true
                dragMoved = false
                dragStartX = dx; dragStartY = dy
            }
            return
        }

        // Existing user part (topmost first).
        for (i in userParts.indices.reversed()) {
            val p = userParts[i]
            if (p.contains(dx, dy)) {
                dragging = p
                draggingFromTray = false
                dragMoved = false
                dragStartX = dx; dragStartY = dy
                return
            }
        }
    }

    private fun onMove(dx: Float, dy: Float) {
        val d = dragging ?: return
        d.x = clampX(dx)
        d.y = clampY(dy)
        if (Vec2.dist(dx, dy, dragStartX, dragStartY) > 12f) dragMoved = true
    }

    private fun onUp(dx: Float, dy: Float) {
        val d = dragging ?: return
        val inTray = dy >= Layout.PLAY_BOTTOM

        if (draggingFromTray) {
            if (!inTray) {
                userParts.add(d)
                remaining[d.type] = (remaining[d.type] ?: 0) - 1
            }
        } else {
            if (inTray) {
                userParts.remove(d)
                remaining[d.type] = (remaining[d.type] ?: 0) + 1
            } else if (!dragMoved && d.type.rotatable) {
                d.angle += ROTATE_STEP
            }
        }
        dragging = null
    }

    private fun clampX(x: Float) = x.coerceIn(30f, Layout.DESIGN_W - 30f)
    private fun clampY(y: Float) = y.coerceIn(40f, Layout.PLAY_BOTTOM - 24f)

    private fun initialAngle(type: PartType): Float =
        if (type == PartType.RAMP) LevelBank.deg(22f) else 0f

    private fun trayItemAt(dx: Float, dy: Float): Int {
        if (dy < 616f) return -1
        for (i in level.tray.indices) {
            val r = trayItemRect(i)
            if (r.contains(dx, dy)) return i
        }
        return -1
    }

    private fun trayItemRect(i: Int): RectF {
        val x = 14f + i * 116f
        return RectF(x, 620f, x + 108f, 712f)
    }

    // ---------------------------------------------------------------- rendering

    fun render(canvas: Canvas) = synchronized(lock) {
        canvas.drawColor(0xFF12141F.toInt())
        canvas.save()
        canvas.translate(ox, oy)
        canvas.scale(scale, scale)

        drawPlayfield(canvas)

        val w = world
        if (state == State.EDIT) {
            for (p in level.scenery) drawPart(canvas, p, ghost = false)
            for (p in userParts) drawPart(canvas, p, ghost = false)
        } else if (w != null) {
            drawWorld(canvas, w)
        }

        dragging?.let { drawPart(canvas, it, ghost = true) }

        drawTray(canvas)
        drawControls(canvas)
        drawBanner(canvas)

        if (state == State.SOLVED) drawWinOverlay(canvas)

        canvas.restore()
    }

    private fun drawPlayfield(canvas: Canvas) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0xFF1B2233.toInt()
        canvas.drawRect(0f, 0f, Layout.DESIGN_W, Layout.PLAY_BOTTOM, pFill)

        // Grid.
        pStroke.color = 0x14FFFFFF
        pStroke.strokeWidth = 1.5f
        var gx = 0f
        while (gx <= Layout.DESIGN_W) {
            canvas.drawLine(gx, 0f, gx, Layout.PLAY_BOTTOM, pStroke)
            gx += 40f
        }
        var gy = 0f
        while (gy <= Layout.PLAY_BOTTOM) {
            canvas.drawLine(0f, gy, Layout.DESIGN_W, gy, pStroke)
            gy += 40f
        }
    }

    // -- world (running) --

    private fun drawWorld(canvas: Canvas, w: PhysicsWorld) {
        for (s in w.segments) {
            when {
                s.surfaceSpeed != 0f -> drawConveyorSeg(canvas, s)
                s.restitution > 1f -> drawTrampolineSeg(canvas, s.a, s.b)
                else -> drawSeg(canvas, s.a.x, s.a.y, s.b.x, s.b.y, s.thickness, s.color)
            }
        }
        for (p in w.pegs) drawBall(canvas, p.pos.x, p.pos.y, p.radius, p.color)
        for (s in w.seesaws) drawSeesaw(canvas, s.pivot.x, s.pivot.y, s.endA(), s.endB())
        for (f in w.fans) drawFan(canvas, f)
        for (g in w.goals) if (g.ring) drawTarget(canvas, g.cx, g.cy) else drawGoal(canvas, g.cx, g.cy)
        for (b in w.balls) if (b.alive) {
            if (b.label == "balloon") drawBalloon(canvas, b.pos.x, b.pos.y, b.radius)
            else drawBall(canvas, b.pos.x, b.pos.y, b.radius, b.color)
        }
    }

    // -- parts (editing) --

    private fun drawPart(canvas: Canvas, p: Part, ghost: Boolean) {
        if (ghost) {
            pStroke.color = 0x66FFFFFF
            pStroke.strokeWidth = 3f
            canvas.drawCircle(p.x, p.y, p.selectionRadius() + 4f, pStroke)
        }
        when (p.type) {
            PartType.WALL -> segPart(canvas, p, 90f, 16f, Part.COLOR_WALL)
            PartType.PLANK -> segPart(canvas, p, PartType.PLANK_HALF, 12f, Part.COLOR_WOOD)
            PartType.RAMP -> segPart(canvas, p, PartType.RAMP_HALF, 12f, Part.COLOR_WOOD)
            PartType.PEG -> drawBall(canvas, p.x, p.y, PartType.PEG_RADIUS, 0xFFB0BEC5.toInt())
            PartType.SEESAW -> {
                val d = Vec2(cos(p.angle), sin(p.angle)) * PartType.SEESAW_HALF
                drawSeesaw(canvas, p.x, p.y, Vec2(p.x, p.y) - d, Vec2(p.x, p.y) + d)
            }
            PartType.TRAMPOLINE -> {
                val d = Vec2(cos(p.angle), sin(p.angle)) * PartType.TRAMPOLINE_HALF
                drawTrampolineSeg(canvas, Vec2(p.x, p.y) - d, Vec2(p.x, p.y) + d)
            }
            PartType.CONVEYOR_LEFT ->
                drawConveyorPart(canvas, p, -1)
            PartType.CONVEYOR_RIGHT ->
                drawConveyorPart(canvas, p, 1)
            PartType.FAN_UP -> drawFanIcon(canvas, p.x, p.y, 0f, -1f)
            PartType.FAN_LEFT -> drawFanIcon(canvas, p.x, p.y, -1f, 0f)
            PartType.FAN_RIGHT -> drawFanIcon(canvas, p.x, p.y, 1f, 0f)
            PartType.BOWLING_BALL ->
                drawBall(canvas, p.x, p.y, PartType.BOWLING_RADIUS, Part.COLOR_BOWLING)
            PartType.TENNIS_BALL ->
                drawBall(canvas, p.x, p.y, PartType.TENNIS_RADIUS, Part.COLOR_TENNIS)
            PartType.BALLOON ->
                drawBalloon(canvas, p.x, p.y, PartType.BALLOON_RADIUS)
            PartType.GOAL -> drawGoal(canvas, p.x, p.y)
            PartType.TARGET -> drawTarget(canvas, p.x, p.y)
        }
    }

    private fun segPart(canvas: Canvas, p: Part, half: Float, thick: Float, color: Int) {
        val d = Vec2(cos(p.angle), sin(p.angle)) * half
        drawSeg(canvas, p.x - d.x, p.y - d.y, p.x + d.x, p.y + d.y, thick, color)
    }

    private fun drawConveyorPart(canvas: Canvas, p: Part, dir: Int) {
        val d = Vec2(cos(p.angle), sin(p.angle)) * PartType.CONVEYOR_HALF
        val a = Vec2(p.x, p.y) - d
        val b = Vec2(p.x, p.y) + d
        drawConveyorLine(canvas, a, b, dir)
    }

    // -- primitives --

    private fun drawSeg(canvas: Canvas, ax: Float, ay: Float, bx: Float, by: Float,
                        thick: Float, color: Int) {
        pStroke.color = color
        pStroke.strokeWidth = thick
        pStroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(ax, ay, bx, by, pStroke)
        // subtle top highlight
        pStroke.color = 0x33FFFFFF
        pStroke.strokeWidth = thick * 0.28f
        canvas.drawLine(ax, ay, bx, by, pStroke)
    }

    private fun drawBall(canvas: Canvas, x: Float, y: Float, r: Float, color: Int) {
        pFill.style = Paint.Style.FILL
        pFill.color = color
        canvas.drawCircle(x, y, r, pFill)
        pStroke.color = 0x55000000
        pStroke.strokeWidth = 2f
        canvas.drawCircle(x, y, r, pStroke)
        pFill.color = 0x66FFFFFF
        canvas.drawCircle(x - r * 0.32f, y - r * 0.32f, r * 0.32f, pFill)
    }

    private fun drawBalloon(canvas: Canvas, x: Float, y: Float, r: Float) {
        drawBall(canvas, x, y, r, Part.COLOR_BALLOON)
        pStroke.color = 0xAAFFFFFF.toInt()
        pStroke.strokeWidth = 1.5f
        canvas.drawLine(x, y + r, x, y + r + 22f, pStroke)
    }

    private fun drawSeesaw(canvas: Canvas, px: Float, py: Float, a: Vec2, b: Vec2) {
        // support triangle
        pFill.style = Paint.Style.FILL
        pFill.color = 0xFF6D4C41.toInt()
        val path = android.graphics.Path()
        path.moveTo(px, py)
        path.lineTo(px - 26f, py + 46f)
        path.lineTo(px + 26f, py + 46f)
        path.close()
        canvas.drawPath(path, pFill)
        drawSeg(canvas, a.x, a.y, b.x, b.y, 12f, 0xFFA1887F.toInt())
        pFill.color = 0xFF3E2723.toInt()
        canvas.drawCircle(px, py, 6f, pFill)
    }

    private fun drawTrampolineSeg(canvas: Canvas, a: Vec2, b: Vec2) {
        drawSeg(canvas, a.x, a.y, b.x, b.y, 12f, Part.COLOR_TRAMPOLINE)
        // little springs beneath
        pStroke.color = 0xFFB0BEC5.toInt()
        pStroke.strokeWidth = 2.5f
        val dir = (b - a).normalized()
        val n = dir.perp()
        for (t in listOf(0.25f, 0.5f, 0.75f)) {
            val m = Vec2.lerp(a, b, t)
            canvas.drawLine(m.x, m.y + 4f, m.x + n.x * 12f, m.y + 14f, pStroke)
        }
    }

    private fun drawConveyorSeg(canvas: Canvas, s: Segment) {
        drawConveyorLine(canvas, s.a, s.b, if (s.surfaceSpeed >= 0f) 1 else -1)
    }

    private fun drawConveyorLine(canvas: Canvas, a: Vec2, b: Vec2, dir: Int) {
        drawSeg(canvas, a.x, a.y, b.x, b.y, 16f, Part.COLOR_CONVEYOR)
        // rollers
        pFill.style = Paint.Style.FILL
        pFill.color = 0xFF90A4AE.toInt()
        canvas.drawCircle(a.x, a.y, 8f, pFill)
        canvas.drawCircle(b.x, b.y, 8f, pFill)
        // direction arrows
        pStroke.color = 0xFFECEFF1.toInt()
        pStroke.strokeWidth = 3f
        val d = (b - a).normalized() * (dir.toFloat())
        for (t in listOf(0.35f, 0.65f)) {
            val m = Vec2.lerp(a, b, t)
            val tip = m + d * 12f
            val n = d.perp()
            canvas.drawLine(tip.x, tip.y, tip.x - d.x * 10f + n.x * 7f, tip.y - d.y * 10f + n.y * 7f, pStroke)
            canvas.drawLine(tip.x, tip.y, tip.x - d.x * 10f - n.x * 7f, tip.y - d.y * 10f - n.y * 7f, pStroke)
        }
    }

    private fun drawFan(canvas: Canvas, f: com.incrediblemachine.engine.FanField) {
        val dir = f.force.normalized()
        // translucent field
        pFill.style = Paint.Style.FILL
        pFill.color = f.color
        canvas.drawRect(f.cx - f.width / 2f, f.cy - f.height / 2f,
            f.cx + f.width / 2f, f.cy + f.height / 2f, pFill)
        // fan body at the origin side
        val originX = f.cx - dir.x * f.height / 2f
        val originY = f.cy - dir.y * f.height / 2f
        drawFanIcon(canvas, originX, originY, dir.x, dir.y)
    }

    private fun drawFanIcon(canvas: Canvas, x: Float, y: Float, dxn: Float, dyn: Float) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0xFF37474F.toInt()
        canvas.drawCircle(x, y, 20f, pFill)
        pFill.color = 0xFF90CAF9.toInt()
        // blades
        for (k in 0 until 3) {
            val ang = (k * 120f) * Math.PI.toFloat() / 180f
            val bx = x + cos(ang) * 14f
            val by = y + sin(ang) * 14f
            canvas.drawCircle(bx, by, 7f, pFill)
        }
        pFill.color = 0xFF263238.toInt()
        canvas.drawCircle(x, y, 4f, pFill)
        // airflow arrow
        pStroke.color = 0xCC90CAF9.toInt()
        pStroke.strokeWidth = 3f
        val tipX = x + dxn * 34f
        val tipY = y + dyn * 34f
        canvas.drawLine(x + dxn * 22f, y + dyn * 22f, tipX, tipY, pStroke)
        val nx = -dyn; val ny = dxn
        canvas.drawLine(tipX, tipY, tipX - dxn * 9f + nx * 6f, tipY - dyn * 9f + ny * 6f, pStroke)
        canvas.drawLine(tipX, tipY, tipX - dxn * 9f - nx * 6f, tipY - dyn * 9f - ny * 6f, pStroke)
    }

    private fun drawGoal(canvas: Canvas, x: Float, y: Float) {
        // y is the bin floor line. Tall right wall, short left lip, sensor glow.
        val hw = PartType.GOAL_W / 2f
        // pocket glow
        pFill.style = Paint.Style.FILL
        pFill.color = 0x3366BB6A
        canvas.drawRect(x - hw, y - 88f, x + hw, y, pFill)
        pStroke.color = Part.COLOR_GOAL
        pStroke.strokeWidth = 9f
        pStroke.strokeCap = Paint.Cap.ROUND
        // floor
        canvas.drawLine(x - hw, y, x + hw, y, pStroke)
        // tall right wall
        canvas.drawLine(x + hw, y, x + hw, y - 92f, pStroke)
        // short left lip
        canvas.drawLine(x - hw, y, x - hw, y - 22f, pStroke)
        // flag on the right wall
        pStroke.color = 0xFFCFD8DC.toInt()
        pStroke.strokeWidth = 3f
        canvas.drawLine(x + hw, y - 92f, x + hw, y - 118f, pStroke)
        pFill.color = 0xFF66BB6A.toInt()
        val flag = android.graphics.Path()
        flag.moveTo(x + hw, y - 118f)
        flag.lineTo(x + hw + 26f, y - 112f)
        flag.lineTo(x + hw, y - 106f)
        flag.close()
        canvas.drawPath(flag, pFill)
    }

    private fun drawTarget(canvas: Canvas, x: Float, y: Float) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0x3366BB6A
        canvas.drawCircle(x, y, 46f, pFill)
        pStroke.strokeCap = Paint.Cap.ROUND
        val rings = listOf(44f to 0xFF66BB6A.toInt(), 30f to 0xFFFFFFFF.toInt(), 16f to 0xFF66BB6A.toInt())
        for ((rad, col) in rings) {
            pStroke.color = col
            pStroke.strokeWidth = 6f
            canvas.drawCircle(x, y, rad, pStroke)
        }
        pFill.color = 0xFF66BB6A.toInt()
        canvas.drawCircle(x, y, 7f, pFill)
    }

    // -- HUD --

    private fun drawTray(canvas: Canvas) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0xFF0E1018.toInt()
        canvas.drawRect(0f, Layout.PLAY_BOTTOM, Layout.DESIGN_W, Layout.DESIGN_H, pFill)

        for (i in level.tray.indices) {
            val item = level.tray[i]
            val r = trayItemRect(i)
            val count = remaining[item.type] ?: 0
            pFill.color = if (count > 0) 0xFF232838.toInt() else 0xFF181B26.toInt()
            canvas.drawRoundRect(r, 12f, 12f, pFill)
            pStroke.color = 0xFF3A4055.toInt()
            pStroke.strokeWidth = 2f
            canvas.drawRoundRect(r, 12f, 12f, pStroke)
            // icon
            drawTrayIcon(canvas, item.type, r.centerX(), r.top + 32f, count > 0)
            // label
            pText.color = if (count > 0) 0xFFECEFF1.toInt() else 0xFF5A6070.toInt()
            pText.textSize = 15f
            canvas.drawText(item.type.title, r.centerX(), r.bottom - 20f, pText)
            // count badge
            pText.textSize = 17f
            pText.color = if (count > 0) 0xFF4ECDC4.toInt() else 0xFF5A6070.toInt()
            canvas.drawText("x$count", r.centerX(), r.bottom - 4f, pText)
        }
    }

    private fun drawTrayIcon(canvas: Canvas, type: PartType, cx: Float, cy: Float, on: Boolean) {
        when (type) {
            PartType.RAMP, PartType.PLANK, PartType.WALL ->
                drawSeg(canvas, cx - 30f, cy + 8f, cx + 30f, cy - 8f, 10f, Part.COLOR_WOOD)
            PartType.TRAMPOLINE ->
                drawTrampolineSeg(canvas, Vec2(cx - 28f, cy), Vec2(cx + 28f, cy))
            PartType.CONVEYOR_LEFT ->
                drawConveyorLine(canvas, Vec2(cx - 30f, cy), Vec2(cx + 30f, cy), -1)
            PartType.CONVEYOR_RIGHT ->
                drawConveyorLine(canvas, Vec2(cx - 30f, cy), Vec2(cx + 30f, cy), 1)
            PartType.SEESAW ->
                drawSeesaw(canvas, cx, cy - 6f, Vec2(cx - 30f, cy - 12f), Vec2(cx + 30f, cy))
            PartType.PEG -> drawBall(canvas, cx, cy, 10f, 0xFFB0BEC5.toInt())
            PartType.FAN_UP -> drawFanIcon(canvas, cx, cy + 6f, 0f, -1f)
            PartType.FAN_LEFT -> drawFanIcon(canvas, cx, cy, -1f, 0f)
            PartType.FAN_RIGHT -> drawFanIcon(canvas, cx, cy, 1f, 0f)
            PartType.BOWLING_BALL -> drawBall(canvas, cx, cy, 16f, Part.COLOR_BOWLING)
            PartType.TENNIS_BALL -> drawBall(canvas, cx, cy, 13f, Part.COLOR_TENNIS)
            PartType.BALLOON -> drawBalloon(canvas, cx, cy - 4f, 15f)
            PartType.GOAL -> drawGoal(canvas, cx, cy)
            PartType.TARGET -> drawTarget(canvas, cx, cy)
        }
    }

    private fun drawControls(canvas: Canvas) {
        // Run / Stop
        val running = state == State.RUN
        drawButton(canvas, runBtn,
            if (running) "STOP ■" else "JOUER ▶",
            if (running) 0xFFE57373.toInt() else 0xFF43A047.toInt(), 26f)
        drawButton(canvas, resetBtn, "Reset", 0xFF37474F.toInt(), 20f)
        drawButton(canvas, prevBtn, "◀", 0xFF2A2F3F.toInt(), 22f)
        drawButton(canvas, nextBtn, "▶", 0xFF2A2F3F.toInt(), 22f)
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String, color: Int, textSize: Float) {
        pFill.style = Paint.Style.FILL
        pFill.color = color
        canvas.drawRoundRect(r, 14f, 14f, pFill)
        pText.color = Color.WHITE
        pText.textSize = textSize
        canvas.drawText(label, r.centerX(), r.centerY() + textSize * 0.35f, pText)
    }

    private fun drawBanner(canvas: Canvas) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0xCC0E1018.toInt()
        canvas.drawRect(0f, 0f, Layout.DESIGN_W, 44f, pFill)
        pText.textAlign = Paint.Align.LEFT
        pText.color = 0xFFFFC857.toInt()
        pText.textSize = 22f
        canvas.drawText(level.name, 16f, 30f, pText)
        pText.color = 0xFFCFD8DC.toInt()
        pText.textSize = 18f
        canvas.drawText(level.objective, 260f, 29f, pText)
        pText.textAlign = Paint.Align.CENTER
    }

    private fun drawWinOverlay(canvas: Canvas) {
        pFill.style = Paint.Style.FILL
        pFill.color = 0xCC000000.toInt()
        canvas.drawRect(0f, 0f, Layout.DESIGN_W, Layout.DESIGN_H, pFill)
        pText.color = 0xFF4ECDC4.toInt()
        pText.textSize = 64f
        canvas.drawText("BRAVO !", Layout.DESIGN_W / 2f, 250f, pText)
        pText.color = Color.WHITE
        pText.textSize = 24f
        canvas.drawText("Niveau résolu", Layout.DESIGN_W / 2f, 292f, pText)
        drawButton(canvas, winNextBtn, "Niveau suivant ▶", 0xFF43A047.toInt(), 26f)
    }

    companion object {
        private val ROTATE_STEP = (15.0 * Math.PI / 180.0).toFloat()
    }
}
