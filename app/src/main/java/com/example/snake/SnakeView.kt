package com.example.snake

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

class SnakeView(context: Context, private val walls: Boolean, speed: Int) : View(context) {
    private data class Cell(val x: Int, val y: Int)

    private val cols = 20
    private val tickMs = 200L - (speed - 1) * 35L
    private val speedLevel = speed
    private var newBest = false
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val snake = ArrayDeque<Cell>()
    private var food = Cell(0, 0)
    private var dx = 1
    private var dy = 0
    private var nextDx = 1
    private var nextDy = 0
    private var score = 0
    private var gameOver = false
    private var running = false
    private var touchX = 0f
    private var touchY = 0f

    private var cell = 0f
    private var rows = 0
    private var offX = 0f
    private var offY = 0f

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            step()
            invalidate()
            postDelayed(this, tickMs)
        }
    }

    init {
        reset()
    }

    fun resume() {
        running = true
        postDelayed(ticker, tickMs)
    }

    fun pause() {
        running = false
        removeCallbacks(ticker)
    }

    private fun reset() {
        snake.clear()
        snake.addFirst(Cell(cols / 2, 10))
        snake.addLast(Cell(cols / 2 - 1, 10))
        snake.addLast(Cell(cols / 2 - 2, 10))
        dx = 1; dy = 0; nextDx = 1; nextDy = 0
        score = 0
        gameOver = false
        newBest = false
        if (rows > 0) placeFood()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        cell = w.toFloat() / cols
        rows = (h / cell).toInt()
        offX = 0f
        offY = (h - rows * cell) / 2
        reset()
    }

    private fun placeFood() {
        val free = ArrayList<Cell>()
        for (x in 0 until cols) for (y in 0 until rows) {
            val c = Cell(x, y)
            if (c !in snake) free.add(c)
        }
        if (free.isNotEmpty()) food = free.random()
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
        val eating = n == food
        val body = if (eating) snake else snake.dropLast(1)
        if (n.x !in 0 until cols || n.y !in 0 until rows || n in body) {
            gameOver = true
            newBest = Settings.addScore(context, Settings.Score(score, walls, speedLevel))
            return
        }
        snake.addFirst(n)
        if (eating) {
            score++
            placeFood()
        } else {
            snake.removeLast()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.action) {
            MotionEvent.ACTION_DOWN -> {
                touchX = e.x; touchY = e.y
                if (gameOver) { reset(); invalidate() }
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val mx = e.x - touchX
                val my = e.y - touchY
                if (maxOf(abs(mx), abs(my)) > 40f) {
                    if (abs(mx) > abs(my)) {
                        if (dx == 0) { nextDx = if (mx > 0) 1 else -1; nextDy = 0 }
                    } else {
                        if (dy == 0) { nextDy = if (my > 0) 1 else -1; nextDx = 0 }
                    }
                    touchX = e.x; touchY = e.y
                }
            }
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(Color.rgb(20, 24, 20))
        paint.style = Paint.Style.FILL
        paint.color = Color.rgb(35, 42, 35)
        canvas.drawRect(offX, offY, offX + cols * cell, offY + rows * cell, paint)

        paint.color = Color.RED
        drawCell(canvas, food)
        snake.forEachIndexed { i, c ->
            paint.color = if (i == 0) Color.rgb(120, 255, 120) else Color.rgb(60, 190, 60)
            drawCell(canvas, c)
        }

        paint.color = Color.WHITE
        paint.textSize = cell * 0.9f
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText("Score: $score", cell / 2, offY + cell, paint)

        if (gameOver) {
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = cell * 1.8f
            canvas.drawText("Game Over", width / 2f, height / 2f, paint)
            paint.textSize = cell * 0.9f
            if (newBest) canvas.drawText("New high score!", width / 2f, height / 2f + cell * 3f, paint)
            canvas.drawText("Tap to restart", width / 2f, height / 2f + cell * 1.5f, paint)
        }
    }

    private fun drawCell(canvas: Canvas, c: Cell) {
        val l = offX + c.x * cell
        val t = offY + c.y * cell
        canvas.drawRect(l + 1, t + 1, l + cell - 1, t + cell - 1, paint)
    }
}
