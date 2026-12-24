package com.example.snake

import android.app.Activity
import android.os.Bundle

class GameActivity : Activity() {
    private lateinit var snakeView: SnakeView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        snakeView = SnakeView(this, Settings.walls(this), Settings.speed(this))
        setContentView(snakeView)
    }

    override fun onResume() {
        super.onResume()
        snakeView.resume()
    }

    override fun onPause() {
        super.onPause()
        snakeView.pause()
    }
}
