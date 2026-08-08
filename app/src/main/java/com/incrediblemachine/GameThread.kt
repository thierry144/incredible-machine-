package com.incrediblemachine

import android.graphics.Canvas
import android.view.SurfaceHolder

/**
 * A classic fixed-timestep render/update loop driving a [GameView] through its
 * [SurfaceHolder]. Runs on its own thread; [running] gates the loop.
 */
class GameThread(
    private val holder: SurfaceHolder,
    private val view: GameView
) : Thread() {

    @Volatile
    var running: Boolean = false

    private val targetFps = 60
    private val frameTimeMs = 1000L / targetFps

    override fun run() {
        var last = System.nanoTime()
        while (running) {
            val start = System.currentTimeMillis()

            val now = System.nanoTime()
            var dt = (now - last) / 1_000_000_000f
            last = now
            // Guard against long stalls (e.g. after a pause) so physics stays stable.
            if (dt > 0.05f) dt = 0.05f

            view.update(dt)

            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) {
                    synchronized(holder) { view.render(canvas) }
                }
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (_: Exception) {
                    }
                }
            }

            val elapsed = System.currentTimeMillis() - start
            val sleep = frameTimeMs - elapsed
            if (sleep > 0) {
                try {
                    sleep(sleep)
                } catch (_: InterruptedException) {
                }
            }
        }
    }
}
