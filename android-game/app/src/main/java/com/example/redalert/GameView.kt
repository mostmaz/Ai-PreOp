package com.example.redalert

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs
import kotlin.math.max

/**
 * The whole game: a very basic Red Alert-style tug-of-war battle.
 *
 * Deploy soldiers and vehicles from your base on the left. They march right,
 * shoot the nearest enemy in range, and try to level the enemy base. The
 * enemy AI does the same from the right. First base destroyed loses.
 */
class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private var thread: GameThread? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Guards [units] (and the base/credit state it touches) because touch input
    // arrives on the UI thread while the game loop runs on its own thread.
    private val lock = Any()

    // --- world state ---
    private val units = ArrayList<GameUnit>()

    private var viewW = 0f
    private var viewH = 0f
    private var groundY = 0f
    private val baseMargin = 90f

    private val baseMaxHp = 500
    private val baseArmor = 5
    private var playerBaseHp = baseMaxHp
    private var enemyBaseHp = baseMaxHp

    private var playerCredits = 100f
    private var enemyCredits = 0f
    private val playerIncome = 26f   // credits per second
    private val enemyIncome = 22f
    private val maxCredits = 999f

    private var enemySpawnTimer = 0f

    private var gameOver = false
    private var playerWon = false

    // --- ui ---
    private val buttons = ArrayList<RectF>()
    private var barTop = 0f

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    // ------------------------------------------------------------------
    // Surface lifecycle
    // ------------------------------------------------------------------

    override fun surfaceCreated(holder: SurfaceHolder) {
        if (viewW == 0f) layout(width, height)
        thread = GameThread(holder, this).also {
            it.setRunning(true)
            it.start()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        layout(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        thread?.setRunning(false)
        var retry = true
        while (retry) {
            try {
                thread?.join()
                retry = false
            } catch (_: InterruptedException) {
            }
        }
        thread = null
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        layout(w, h)
    }

    /** Position the battlefield and the deploy buttons for the current size. */
    private fun layout(w: Int, h: Int) {
        if (w == 0 || h == 0) return
        viewW = w.toFloat()
        viewH = h.toFloat()
        groundY = viewH * 0.34f

        val barH = viewH * 0.30f
        barTop = viewH - barH

        buttons.clear()
        val n = Units.ALL.size
        val pad = viewW * 0.015f
        val bw = (viewW - pad * (n + 1)) / n
        val bh = barH * 0.74f
        val by = barTop + (barH - bh) / 2f
        for (i in 0 until n) {
            val bx = pad + i * (bw + pad)
            buttons.add(RectF(bx, by, bx + bw, by + bh))
        }
    }

    // ------------------------------------------------------------------
    // Simulation
    // ------------------------------------------------------------------

    fun update(dt: Float) {
        if (viewW == 0f || gameOver) return
        synchronized(lock) { updateLocked(dt) }
    }

    private fun updateLocked(dt: Float) {
        playerCredits = minOf(maxCredits, playerCredits + playerIncome * dt)
        enemyCredits = minOf(maxCredits, enemyCredits + enemyIncome * dt)

        // Simple enemy AI: periodically deploy the strongest unit it can afford.
        enemySpawnTimer -= dt
        if (enemySpawnTimer <= 0f) {
            val affordable = Units.ALL.filter { it.cost <= enemyCredits }
            if (affordable.isNotEmpty()) {
                val choice = affordable.last() // last affordable == most expensive it can buy
                enemyCredits -= choice.cost
                spawnUnit(choice, Side.ENEMY)
                enemySpawnTimer = 1.6f
            } else {
                enemySpawnTimer = 0.4f
            }
        }

        for (u in units) {
            if (!u.alive) continue
            u.cooldown -= dt

            val enemy = nearestEnemyInRange(u)
            if (enemy != null) {
                // Hold position and fire on the nearest enemy unit.
                if (u.cooldown <= 0f) {
                    enemy.takeDamage(u.type.power)
                    u.cooldown = u.type.cooldown
                }
            } else {
                val baseX = if (u.side == Side.PLAYER) viewW - baseMargin else baseMargin
                if (abs(baseX - u.x) <= u.type.range) {
                    // In range of the enemy base — bombard it.
                    if (u.cooldown <= 0f) {
                        val dmg = max(1, u.type.power - baseArmor)
                        if (u.side == Side.PLAYER) enemyBaseHp -= dmg else playerBaseHp -= dmg
                        u.cooldown = u.type.cooldown
                    }
                } else {
                    // March toward the enemy side.
                    val dir = if (u.side == Side.PLAYER) 1f else -1f
                    u.x += dir * u.type.speed * dt
                }
            }
        }

        units.removeAll { !it.alive }

        if (enemyBaseHp <= 0) {
            enemyBaseHp = 0; gameOver = true; playerWon = true
        } else if (playerBaseHp <= 0) {
            playerBaseHp = 0; gameOver = true; playerWon = false
        }
    }

    private fun nearestEnemyInRange(u: GameUnit): GameUnit? {
        var best: GameUnit? = null
        var bestDist = Float.MAX_VALUE
        for (o in units) {
            if (o.side == u.side || !o.alive) continue
            val d = abs(o.x - u.x)
            if (d <= u.type.range && d < bestDist) {
                bestDist = d
                best = o
            }
        }
        return best
    }

    private fun spawnUnit(type: UnitType, side: Side) {
        val x = if (side == Side.PLAYER) baseMargin + 20f else viewW - baseMargin - 20f
        val jitter = (fastRandom() - 0.5f) * 46f
        units.add(GameUnit(type, side, x, groundY + jitter))
    }

    private fun reset() {
        units.clear()
        playerBaseHp = baseMaxHp
        enemyBaseHp = baseMaxHp
        playerCredits = 100f
        enemyCredits = 0f
        enemySpawnTimer = 0f
        gameOver = false
        playerWon = false
    }

    // A tiny LCG so we don't depend on java.util.Random import noise; good enough for jitter.
    private var rngState = 0x2545F491L
    private fun fastRandom(): Float {
        rngState = rngState * 6364136223846793005L + 1442695040888963407L
        val bits = (rngState ushr 40).toInt() and 0xFFFFFF
        return bits / 16_777_216f
    }

    // ------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_DOWN) return true

        if (gameOver) {
            synchronized(lock) { reset() }
            performClick()
            return true
        }

        val x = event.x
        val y = event.y
        for (i in buttons.indices) {
            if (buttons[i].contains(x, y)) {
                val type = Units.ALL[i]
                synchronized(lock) {
                    if (playerCredits >= type.cost) {
                        playerCredits -= type.cost
                        spawnUnit(type, Side.PLAYER)
                    }
                }
                performClick()
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    fun render(canvas: Canvas) {
        if (viewW == 0f) return

        // Sky + battlefield.
        canvas.drawColor(Color.rgb(28, 30, 38))
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(58, 66, 52)
        canvas.drawRect(0f, groundY - viewH * 0.12f, viewW, barTop, paint)

        // Bases.
        drawBase(canvas, baseMargin, Color.rgb(70, 130, 230), playerBaseHp)
        drawBase(canvas, viewW - baseMargin, Color.rgb(225, 80, 66), enemyBaseHp)

        // Units.
        synchronized(lock) {
            for (u in units) drawUnit(canvas, u)
        }

        // HUD (credits + who's who).
        drawHud(canvas)

        // Deploy bar.
        paint.color = Color.rgb(18, 20, 28)
        canvas.drawRect(0f, barTop, viewW, viewH, paint)
        for (i in buttons.indices) drawButton(canvas, i)

        if (gameOver) drawGameOver(canvas)
    }

    private fun drawBase(canvas: Canvas, cx: Float, color: Int, hp: Int) {
        val w = 46f
        val h = 110f
        val top = groundY - h * 0.6f
        paint.color = color
        canvas.drawRect(cx - w / 2f, top, cx + w / 2f, top + h, paint)

        // HP bar above the base.
        drawBar(canvas, cx - w / 2f, top - 16f, w, 10f, hp.toFloat() / baseMaxHp)
    }

    private fun drawUnit(canvas: Canvas, u: GameUnit) {
        val w = if (u.type.isVehicle) 54f else 26f
        val h = if (u.type.isVehicle) 30f else 38f
        val top = u.y - h
        val left = u.x - w / 2f

        paint.color = if (u.side == Side.PLAYER) Color.rgb(90, 150, 245) else Color.rgb(235, 95, 80)
        canvas.drawRect(left, top, left + w, u.y, paint)

        // Barrel/rifle nub so direction is readable.
        paint.color = Color.rgb(40, 40, 48)
        val dir = if (u.side == Side.PLAYER) 1f else -1f
        val ny = if (u.type.isVehicle) top + h * 0.35f else top + h * 0.25f
        canvas.drawRect(u.x, ny, u.x + dir * (w * 0.5f), ny + 5f, paint)

        // HP bar.
        drawBar(canvas, left, top - 10f, w, 6f, u.hp.toFloat() / u.type.maxHp)
    }

    private fun drawBar(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float) {
        val f = frac.coerceIn(0f, 1f)
        paint.color = Color.rgb(60, 20, 20)
        canvas.drawRect(x, y, x + w, y + h, paint)
        paint.color = if (f > 0.4f) Color.rgb(70, 200, 90) else Color.rgb(220, 170, 40)
        canvas.drawRect(x, y, x + w * f, y + h, paint)
    }

    private fun drawHud(canvas: Canvas) {
        paint.color = Color.WHITE
        paint.textSize = viewH * 0.055f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("Credits: ${playerCredits.toInt()}", viewW * 0.02f, viewH * 0.08f, paint)

        paint.textAlign = Paint.Align.RIGHT
        paint.color = Color.rgb(255, 190, 180)
        canvas.drawText("Enemy base: $enemyBaseHp", viewW * 0.98f, viewH * 0.08f, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawButton(canvas: Canvas, i: Int) {
        val r = buttons[i]
        val type = Units.ALL[i]
        val affordable = playerCredits >= type.cost

        paint.color = if (affordable) Color.rgb(44, 60, 92) else Color.rgb(46, 46, 54)
        canvas.drawRoundRect(r, 14f, 14f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = if (affordable) Color.rgb(120, 180, 255) else Color.rgb(90, 90, 100)
        canvas.drawRoundRect(r, 14f, 14f, paint)
        paint.style = Paint.Style.FILL

        paint.textAlign = Paint.Align.CENTER
        val cx = r.centerX()
        val nameSize = r.height() * 0.20f
        val statSize = r.height() * 0.15f

        paint.color = if (affordable) Color.WHITE else Color.rgb(150, 150, 160)
        paint.textSize = nameSize
        canvas.drawText(type.name, cx, r.top + r.height() * 0.28f, paint)

        paint.textSize = statSize
        paint.color = Color.rgb(255, 215, 120)
        canvas.drawText("Cost ${type.cost}", cx, r.top + r.height() * 0.52f, paint)
        paint.color = Color.rgb(180, 220, 255)
        canvas.drawText("PWR ${type.power}  ARM ${type.armor}", cx, r.top + r.height() * 0.72f, paint)
        paint.color = Color.rgb(190, 190, 200)
        canvas.drawText("HP ${type.maxHp}", cx, r.top + r.height() * 0.90f, paint)

        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawGameOver(canvas: Canvas) {
        paint.color = Color.argb(190, 0, 0, 0)
        canvas.drawRect(0f, 0f, viewW, barTop, paint)

        paint.textAlign = Paint.Align.CENTER
        paint.color = if (playerWon) Color.rgb(120, 230, 130) else Color.rgb(240, 110, 100)
        paint.textSize = viewH * 0.16f
        canvas.drawText(
            if (playerWon) "VICTORY" else "DEFEAT",
            viewW / 2f, barTop * 0.5f, paint
        )

        paint.color = Color.WHITE
        paint.textSize = viewH * 0.06f
        canvas.drawText("Tap to play again", viewW / 2f, barTop * 0.72f, paint)
        paint.textAlign = Paint.Align.LEFT
    }
}
