package com.example.redalert

import android.graphics.Canvas
import android.view.SurfaceHolder

/** Fixed-ish timestep game loop that ticks the world and redraws it. */
class GameThread(
    private val holder: SurfaceHolder,
    private val view: GameView
) : Thread() {

    @Volatile
    private var running = false

    fun setRunning(value: Boolean) {
        running = value
    }

    override fun run() {
        var last = System.nanoTime()
        while (running) {
            val now = System.nanoTime()
            var dt = (now - last) / 1_000_000_000f
            last = now
            // Clamp big pauses (e.g. app backgrounded) so nothing teleports.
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
                    } catch (_: IllegalStateException) {
                        // Surface went away mid-frame; loop will exit shortly.
                    }
                }
            }

            // Aim for ~60 fps.
            val frameMs = (System.nanoTime() - now) / 1_000_000L
            val sleepMs = 16L - frameMs
            if (sleepMs > 0) {
                try {
                    sleep(sleepMs)
                } catch (_: InterruptedException) {
                }
            }
        }
    }
}
