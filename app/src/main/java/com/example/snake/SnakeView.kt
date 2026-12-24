package com.example.snake

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class SnakeView(context: Context) : View(context) {
    private data class Cell(val x: Int, val y: Int)

    private class Theme(val bg: Int, val board: Int, val head: Int, val body: Int, val food: Int)

    private val themes = listOf(
        Theme(Color.rgb(20, 24, 20), Color.rgb(35, 42, 35), Color.rgb(120, 255, 120), Color.rgb(60, 190, 60), Color.RED),
        Theme(Color.rgb(10, 20, 35), Color.rgb(20, 40, 65), Color.rgb(120, 220, 255), Color.rgb(50, 140, 220), Color.rgb(255, 170, 60)),
        Theme(Color.rgb(35, 15, 25), Color.rgb(60, 28, 40), Color.rgb(255, 220, 100), Color.rgb(240, 130, 60), Color.rgb(120, 220, 255))
    )

    private val walls = Settings.walls(context)
    private val useObstacles = Settings.obstacles(context)
    private val ramp = Settings.ramp(context)
    private val feedback = Settings.feedback(context)
    private val dpad = Settings.dpad(context)
    private val speedLevel = Settings.speed(context)
    private val theme = themes[Settings.theme(context)]

    private val cols = 20
    private val baseTick = 200L - (speedLevel - 1) * 35L
    private val minTick = 50L
    private val rampStep = 4L
    private val bonusEvery = 5
    private val bonusTicks = 60

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val snake = ArrayDeque<Cell>()
    private val obstacles = HashSet<Cell>()
    private var food = Cell(0, 0)
    private var bonus: Cell? = null
    private var bonusLeft = 0
    private var dx = 1
    private var dy = 0
    private var nextDx = 1
    private var nextDy = 0
    private var score = 0
    private var eaten = 0
    private var gameOver = false
    private var paused = false
    private var newBest = false
    private var running = false
    private var touchX = 0f
    private var touchY = 0f

    private var cell = 0f
    private var rows = 0
    private var headerH = 0f
    private var boardTop = 0f

    private val pauseBtn = RectF()
    private val menuBtn = RectF()
    private val dpadBtns = Array(4) { RectF() }
    private val dpadDirs = arrayOf(0 to -1, 0 to 1, -1 to 0, 1 to 0)
    private val dpadLabels = arrayOf("▲", "▼", "◀", "▶")

    private class Particle(val x: Float, val y: Float, val vx: Float, val vy: Float, val born: Long, val color: Int)
    private class FloatText(val x: Float, val y: Float, val text: String, val born: Long, val color: Int)

    private val particles = ArrayList<Particle>()
    private val texts = ArrayList<FloatText>()
    private var prev: List<Cell> = emptyList()
    private val bulges = ArrayList<Int>()
    private var lastStep = 0L
    private var foodBorn = 0L
    private var bonusBorn = 0L
    private var deathTime = 0L
    private val oval = RectF()

    private var tone: ToneGenerator? = null

    var onExit: (() -> Unit)? = null

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            if (!paused) step()
            invalidate()
            postDelayed(this, currentDelay())
        }
    }

    init {
        reset()
    }

    private fun currentDelay(): Long =
        if (ramp) maxOf(minTick, baseTick - eaten * rampStep) else baseTick

    fun resume() {
        running = true
        postDelayed(ticker, currentDelay())
    }

    fun pause() {
        running = false
        if (!gameOver) paused = true
        removeCallbacks(ticker)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        tone?.release()
        tone = null
    }

    private fun reset() {
        snake.clear()
        obstacles.clear()
        val y = rows / 2
        snake.addFirst(Cell(cols / 2, y))
        snake.addLast(Cell(cols / 2 - 1, y))
        snake.addLast(Cell(cols / 2 - 2, y))
        dx = 1; dy = 0; nextDx = 1; nextDy = 0
        score = 0
        eaten = 0
        bonus = null
        gameOver = false
        paused = false
        newBest = false
        particles.clear(); texts.clear(); bulges.clear()
        prev = snake.toList()
        lastStep = now()
        if (rows > 0) {
            if (useObstacles) placeObstacles()
            food = randomFree() ?: food
            foodBorn = now()
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cell = w.toFloat() / cols
        headerH = cell * 1.8f
        boardTop = headerH
        val bottom = if (dpad) cell * 7f else 0f
        rows = ((h - headerH - bottom) / cell).toInt()

        pauseBtn.set(w - cell * 2.6f, cell * 0.2f, w - cell * 0.3f, headerH - cell * 0.2f)
        val bw = cell * 8f
        val bh = cell * 1.8f
        menuBtn.set(w / 2f - bw / 2, h / 2f + cell * 5f, w / 2f + bw / 2, h / 2f + cell * 5f + bh)

        val cx = w / 2f
        val cy = h - cell * 3.5f
        val s = cell * 2.2f
        val centers = arrayOf(cx to cy - s, cx to cy + s, cx - s to cy, cx + s to cy)
        for (i in 0 until 4) {
            val (px, py) = centers[i]
            dpadBtns[i].set(px - s / 2 - 4, py - s / 2 - 4, px + s / 2 + 4, py + s / 2 + 4)
        }
        reset()
    }

    private fun randomFree(): Cell? {
        val free = ArrayList<Cell>()
        for (x in 0 until cols) for (y in 0 until rows) {
            val c = Cell(x, y)
            if (c !in snake && c !in obstacles && c != bonus && c != food) free.add(c)
        }
        return free.randomOrNull()
    }

    private fun placeObstacles() {
        val count = cols * rows / 60
        val safeRow = rows / 2
        var tries = 0
        while (obstacles.size < count && tries++ < 500) {
            val c = Cell((0 until cols).random(), (0 until rows).random())
            if (abs(c.y - safeRow) > 1 && c !in obstacles) obstacles.add(c)
        }
    }

    private fun beep(type: Int, ms: Int) {
        if (!feedback) return
        if (tone == null) tone = try { ToneGenerator(AudioManager.STREAM_MUSIC, 60) } catch (e: RuntimeException) { null }
        tone?.startTone(type, ms)
    }

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long) {
        if (!feedback) return
        (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)?.vibrate(ms)
    }

    private fun step() {
        if (gameOver || rows == 0) return
        dx = nextDx; dy = nextDy
        prev = snake.toList()
        lastStep = now()
        val head = snake.first()
        var nx = head.x + dx
        var ny = head.y + dy
        if (!walls) {
            nx = (nx + cols) % cols
            ny = (ny + rows) % rows
        }
        val n = Cell(nx, ny)

        val eatingFood = n == food
        val eatingBonus = n == bonus
        val grow = eatingFood || eatingBonus
        val body = if (grow) snake else snake.dropLast(1)
        if (n.x !in 0 until cols || n.y !in 0 until rows || n in body || n in obstacles) {
            gameOver = true
            deathTime = now()
            newBest = Settings.addScore(context, Settings.Score(score, walls, speedLevel, useObstacles))
            beep(ToneGenerator.TONE_PROP_NACK, 300)
            vibrate(300)
            return
        }
        snake.addFirst(n)

        bonus?.let {
            if (--bonusLeft <= 0) bonus = null
        }
        for (i in bulges.indices) bulges[i]++
        bulges.removeAll { it >= snake.size }
        if (eatingBonus) {
            score += 3
            burst(n, Color.rgb(255, 210, 60), 14)
            texts.add(FloatText(cx(n.x), cy(n.y), "+3", now(), Color.rgb(255, 210, 60)))
            bonus = null
        }
        if (eatingFood) {
            score++
            eaten++
            burst(n, Color.rgb(250, 245, 230), 9)
            texts.add(FloatText(cx(n.x), cy(n.y), "+1", now(), Color.WHITE))
            food = randomFree() ?: food
            foodBorn = now()
            if (eaten % bonusEvery == 0 && bonus == null) {
                bonus = randomFree()
                bonusLeft = bonusTicks
                bonusBorn = now()
            }
        }
        if (grow) {
            bulges.add(0)
            beep(ToneGenerator.TONE_PROP_BEEP, 60)
            vibrate(25)
        } else {
            snake.removeLast()
        }
    }

    private fun setDir(ndx: Int, ndy: Int) {
        if (ndx * dx + ndy * dy == 0) { nextDx = ndx; nextDy = ndy }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                touchX = e.x; touchY = e.y
                if (gameOver) {
                    if (menuBtn.contains(e.x, e.y)) onExit?.invoke() else { reset(); resumeTicker() }
                    invalidate()
                } else if (paused) {
                    if (menuBtn.contains(e.x, e.y)) onExit?.invoke() else { paused = false; resumeTicker() }
                    invalidate()
                } else if (pauseBtn.contains(e.x, e.y)) {
                    paused = true
                    invalidate()
                } else if (dpad) {
                    for (i in 0 until 4) if (dpadBtns[i].contains(e.x, e.y)) setDir(dpadDirs[i].first, dpadDirs[i].second)
                }
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (gameOver || paused) return true
                val mx = e.x - touchX
                val my = e.y - touchY
                if (maxOf(abs(mx), abs(my)) > 40f) {
                    if (abs(mx) > abs(my)) setDir(if (mx > 0) 1 else -1, 0)
                    else setDir(0, if (my > 0) 1 else -1)
                    touchX = e.x; touchY = e.y
                }
            }
        }
        return true
    }

    // Restarts the loop if the view was resumed while it was stopped.
    private fun resumeTicker() {
        if (running) {
            removeCallbacks(ticker)
            postDelayed(ticker, currentDelay())
        }
    }

    private fun now() = SystemClock.uptimeMillis()
    private fun cx(x: Int) = x * cell + cell / 2
    private fun cy(y: Int) = boardTop + y * cell + cell / 2

    private fun burst(c: Cell, color: Int, n: Int) {
        val t = now()
        repeat(n) {
            val a = Random.nextFloat() * 6.2832f
            val v = cell * (2.5f + Random.nextFloat() * 3f) / 1000f
            particles.add(Particle(cx(c.x), cy(c.y), cos(a) * v, sin(a) * v, t, color))
        }
    }

    private fun shade(color: Int, f: Float) =
        Color.rgb((Color.red(color) * f).toInt().coerceIn(0, 255),
            (Color.green(color) * f).toInt().coerceIn(0, 255),
            (Color.blue(color) * f).toInt().coerceIn(0, 255))

    override fun onDraw(canvas: Canvas) {
        val time = now()
        canvas.drawColor(theme.bg)
        paint.style = Paint.Style.FILL

        canvas.save()
        if (gameOver && time - deathTime < 400) {
            val k = 1f - (time - deathTime) / 400f
            canvas.translate((Random.nextFloat() - 0.5f) * cell * 0.7f * k, (Random.nextFloat() - 0.5f) * cell * 0.7f * k)
        }
        drawBoard(canvas)
        drawEggs(canvas, time)
        drawSnake(canvas, time)
        drawEffects(canvas, time)
        canvas.restore()

        paint.color = Color.WHITE
        paint.textSize = cell * 0.9f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("Score: $score", cell / 2, headerH * 0.7f, paint)
        drawButton(canvas, pauseBtn, "II")

        if (dpad) for (i in 0 until 4) drawButton(canvas, dpadBtns[i], dpadLabels[i])

        if (gameOver || paused) {
            paint.color = Color.argb(150, 0, 0, 0)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = cell * 1.8f
            canvas.drawText(if (gameOver) "Game Over" else "Paused", width / 2f, height / 2f, paint)
            paint.textSize = cell * 0.9f
            if (gameOver && newBest) canvas.drawText("New high score!", width / 2f, height / 2f + cell * 3f, paint)
            canvas.drawText(if (gameOver) "Tap to restart" else "Tap to resume", width / 2f, height / 2f + cell * 1.5f, paint)
            drawButton(canvas, menuBtn, "Menu")
        }

        if (running) postInvalidateOnAnimation()
    }

    private fun drawBoard(canvas: Canvas) {
        val light = shade(theme.board, 1.12f)
        for (x in 0 until cols) for (y in 0 until rows) {
            paint.color = if ((x + y) % 2 == 0) theme.board else light
            canvas.drawRect(x * cell, boardTop + y * cell, (x + 1) * cell, boardTop + (y + 1) * cell, paint)
        }
        obstacles.forEach {
            paint.color = Color.rgb(90, 90, 95)
            oval.set(it.x * cell + 2, boardTop + it.y * cell + 2, (it.x + 1) * cell - 2, boardTop + (it.y + 1) * cell - 2)
            canvas.drawRoundRect(oval, cell * 0.3f, cell * 0.3f, paint)
            paint.color = Color.rgb(130, 130, 135)
            canvas.drawCircle(oval.centerX() - cell * 0.12f, oval.centerY() - cell * 0.12f, cell * 0.12f, paint)
        }
    }

    private fun drawEgg(canvas: Canvas, c: Cell, time: Long, born: Long, shell: Int, speck: Int) {
        val grow = ((time - born) / 250f).coerceIn(0f, 1f)
        val pulse = 1f + 0.05f * sin(time / 180.0).toFloat()
        val wobble = 7f * sin(time / 260.0 + c.x).toFloat()
        canvas.save()
        canvas.translate(cx(c.x), cy(c.y))
        canvas.rotate(wobble)
        canvas.scale(grow * pulse, grow * pulse)
        paint.color = Color.argb(70, 0, 0, 0)
        oval.set(-cell * 0.3f, -cell * 0.36f + 3, cell * 0.3f, cell * 0.4f + 3)
        canvas.drawOval(oval, paint)
        paint.color = shell
        oval.set(-cell * 0.3f, -cell * 0.4f, cell * 0.3f, cell * 0.4f)
        canvas.drawOval(oval, paint)
        paint.color = speck
        canvas.drawCircle(-cell * 0.08f, cell * 0.05f, cell * 0.045f, paint)
        canvas.drawCircle(cell * 0.1f, -cell * 0.08f, cell * 0.04f, paint)
        canvas.drawCircle(cell * 0.06f, cell * 0.18f, cell * 0.04f, paint)
        paint.color = Color.argb(160, 255, 255, 255)
        oval.set(-cell * 0.18f, -cell * 0.3f, -cell * 0.05f, -cell * 0.1f)
        canvas.drawOval(oval, paint)
        canvas.restore()
    }

    private fun drawEggs(canvas: Canvas, time: Long) {
        drawEgg(canvas, food, time, foodBorn, Color.rgb(250, 245, 230), theme.food)
        bonus?.let {
            // Glow ring that shrinks as the bonus egg runs out of time.
            val frac = bonusLeft.toFloat() / bonusTicks
            val blink = bonusLeft > 20 || (time / 120) % 2 == 0L
            if (blink) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                paint.color = Color.argb(160, 255, 220, 80)
                canvas.drawCircle(cx(it.x), cy(it.y), cell * (0.45f + 0.15f * sin(time / 150.0).toFloat()), paint)
                paint.style = Paint.Style.FILL
                drawEgg(canvas, it, time, bonusBorn, Color.rgb(255, 205, 50), Color.rgb(200, 120, 0))
                paint.style = Paint.Style.STROKE
                paint.color = Color.argb(200, 255, 255, 255)
                oval.set(cx(it.x) - cell * 0.5f, cy(it.y) - cell * 0.5f, cx(it.x) + cell * 0.5f, cy(it.y) + cell * 0.5f)
                canvas.drawArc(oval, -90f, 360f * frac, false, paint)
                paint.style = Paint.Style.FILL
            }
        }
    }

    private fun drawSnake(canvas: Canvas, time: Long) {
        val n = snake.size
        if (n == 0 || rows == 0) return
        val t = if (gameOver || paused || !running) 1f
        else ((time - lastStep).toFloat() / currentDelay()).coerceIn(0f, 1f)

        val xs = FloatArray(n)
        val ys = FloatArray(n)
        for (i in 0 until n) {
            val p = snake[i]
            val q = prev.getOrElse(i) { prev.lastOrNull() ?: p }
            val moved = abs(p.x - q.x) + abs(p.y - q.y) <= 1
            val k = if (moved) t else 1f
            xs[i] = cx(q.x) + (cx(p.x) - cx(q.x)) * k
            ys[i] = cy(q.y) + (cy(p.y) - cy(q.y)) * k
        }

        val dead = gameOver
        val flash = dead && ((time - deathTime) / 140) % 2 == 0L && time - deathTime < 900
        val bodyCol = if (flash) Color.rgb(230, 60, 60) else theme.body
        val headCol = if (flash) Color.rgb(255, 110, 110) else theme.head

        fun radius(i: Int): Float {
            val taper = 1f - 0.55f * maxOf(0f, (i - n * 0.5f) / (n * 0.5f))
            var mult = 1f
            for (b in bulges) {
                val pos = maxOf(0f, b - 1 + t)
                val d = abs(i - pos)
                if (d < 1.5f) mult = maxOf(mult, 1f + 0.4f * (1f - d / 1.5f))
            }
            return cell * 0.4f * taper * mult
        }

        paint.style = Paint.Style.FILL
        for (i in n - 1 downTo 1) {
            val col = if (i % 2 == 0) bodyCol else shade(bodyCol, 0.88f)
            paint.color = col
            if (hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1]) < cell * 1.5f) {
                paint.style = Paint.Style.STROKE
                paint.strokeCap = Paint.Cap.ROUND
                paint.strokeWidth = radius(i) * 2
                canvas.drawLine(xs[i], ys[i], xs[i - 1], ys[i - 1], paint)
                paint.style = Paint.Style.FILL
            }
            canvas.drawCircle(xs[i], ys[i], radius(i), paint)
            paint.color = shade(col, 0.7f)
            canvas.drawCircle(xs[i], ys[i], radius(i) * 0.35f, paint)
        }

        val hx = xs[0]
        val hy = ys[0]
        val fx = dx.toFloat()
        val fy = dy.toFloat()
        val px = -fy
        val py = fx
        val hr = cell * 0.5f

        val ahead = snake.first().let { Cell(it.x + dx, it.y + dy) }
        val mouthOpen = !dead && (ahead == food || ahead == bonus)
        if (!dead && !mouthOpen && (time / 250) % 4 == 0L) {
            paint.color = Color.rgb(230, 40, 60)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f
            paint.strokeCap = Paint.Cap.ROUND
            val tx = hx + fx * hr * 1.7f
            val ty = hy + fy * hr * 1.7f
            canvas.drawLine(hx + fx * hr * 0.8f, hy + fy * hr * 0.8f, tx, ty, paint)
            canvas.drawLine(tx, ty, tx + (fx + px) * hr * 0.4f, ty + (fy + py) * hr * 0.4f, paint)
            canvas.drawLine(tx, ty, tx + (fx - px) * hr * 0.4f, ty + (fy - py) * hr * 0.4f, paint)
            paint.style = Paint.Style.FILL
        }

        paint.color = headCol
        canvas.drawCircle(hx, hy, hr, paint)
        if (mouthOpen) {
            paint.color = Color.rgb(120, 15, 30)
            canvas.drawCircle(hx + fx * hr * 0.55f, hy + fy * hr * 0.55f, hr * 0.5f, paint)
        }

        for (side in intArrayOf(-1, 1)) {
            val ex = hx + fx * hr * 0.2f + px * side * hr * 0.55f
            val ey = hy + fy * hr * 0.2f + py * side * hr * 0.55f
            if (dead) {
                paint.color = Color.BLACK
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 3f
                val r = hr * 0.22f
                canvas.drawLine(ex - r, ey - r, ex + r, ey + r, paint)
                canvas.drawLine(ex - r, ey + r, ex + r, ey - r, paint)
                paint.style = Paint.Style.FILL
            } else {
                paint.color = Color.WHITE
                canvas.drawCircle(ex, ey, hr * 0.3f, paint)
                paint.color = Color.BLACK
                canvas.drawCircle(ex + fx * hr * 0.1f, ey + fy * hr * 0.1f, hr * 0.15f, paint)
            }
        }
    }

    private fun drawEffects(canvas: Canvas, time: Long) {
        paint.style = Paint.Style.FILL
        particles.removeAll { time - it.born > 500 }
        for (p in particles) {
            val age = (time - p.born).toFloat()
            paint.color = p.color
            paint.alpha = (255 * (1f - age / 500f)).toInt().coerceIn(0, 255)
            canvas.drawCircle(p.x + p.vx * age, p.y + p.vy * age + 0.0006f * cell * age * age / 100f, cell * 0.1f, paint)
        }
        paint.alpha = 255

        texts.removeAll { time - it.born > 700 }
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = cell * 0.8f
        for (f in texts) {
            val age = (time - f.born).toFloat()
            paint.color = f.color
            paint.alpha = (255 * (1f - age / 700f)).toInt().coerceIn(0, 255)
            canvas.drawText(f.text, f.x, f.y - cell * 0.5f - age * cell / 600f, paint)
        }
        paint.alpha = 255
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String) {
        paint.color = Color.argb(120, 255, 255, 255)
        canvas.drawRoundRect(r, 12f, 12f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = cell * 0.9f
        canvas.drawText(label, r.centerX(), r.centerY() + cell * 0.32f, paint)
    }
}
