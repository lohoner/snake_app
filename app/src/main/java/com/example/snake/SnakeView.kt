package com.example.snake

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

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
        if (rows > 0) {
            if (useObstacles) placeObstacles()
            food = randomFree() ?: food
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
            newBest = Settings.addScore(context, Settings.Score(score, walls, speedLevel, useObstacles))
            beep(ToneGenerator.TONE_PROP_NACK, 300)
            vibrate(300)
            return
        }
        snake.addFirst(n)

        bonus?.let {
            if (--bonusLeft <= 0) bonus = null
        }
        if (eatingBonus) {
            score += 3
            bonus = null
        }
        if (eatingFood) {
            score++
            eaten++
            food = randomFree() ?: food
            if (eaten % bonusEvery == 0 && bonus == null) {
                bonus = randomFree()
                bonusLeft = bonusTicks
            }
        }
        if (grow) {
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

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.bg)
        paint.style = Paint.Style.FILL
        paint.color = theme.board
        canvas.drawRect(0f, boardTop, cols * cell, boardTop + rows * cell, paint)

        paint.color = Color.rgb(110, 110, 110)
        obstacles.forEach { drawCell(canvas, it) }

        paint.color = theme.food
        drawCell(canvas, food)
        bonus?.let {
            paint.color = if (bonusLeft % 10 < 5 || bonusLeft > 20) Color.YELLOW else Color.WHITE
            drawCell(canvas, it)
        }
        snake.forEachIndexed { i, c ->
            paint.color = if (i == 0) theme.head else theme.body
            drawCell(canvas, c)
        }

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
    }

    private fun drawButton(canvas: Canvas, r: RectF, label: String) {
        paint.color = Color.argb(120, 255, 255, 255)
        canvas.drawRoundRect(r, 12f, 12f, paint)
        paint.color = Color.WHITE
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = cell * 0.9f
        canvas.drawText(label, r.centerX(), r.centerY() + cell * 0.32f, paint)
    }

    private fun drawCell(canvas: Canvas, c: Cell) {
        val l = c.x * cell
        val t = boardTop + c.y * cell
        canvas.drawRect(l + 1, t + 1, l + cell - 1, t + cell - 1, paint)
    }
}
