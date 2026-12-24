package com.example.snake

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (24 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.rgb(20, 24, 20))
        }

        fun label(text: String, size: Float = 18f) = TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        root.addView(label("SNAKE", 40f))

        root.addView(Button(this).apply {
            text = "Play"
            setOnClickListener { startActivity(Intent(this@MainActivity, GameActivity::class.java)) }
        })

        root.addView(CheckBox(this).apply {
            text = "Walls (off = wrap around)"
            setTextColor(Color.WHITE)
            isChecked = Settings.walls(this@MainActivity)
            setOnCheckedChangeListener { _, v -> Settings.setWalls(this@MainActivity, v) }
        })

        val speedLabel = label("")
        fun updateSpeed(v: Int) { speedLabel.text = "Speed level: $v" }
        updateSpeed(Settings.speed(this))
        root.addView(speedLabel)
        root.addView(SeekBar(this).apply {
            max = 4
            progress = Settings.speed(this@MainActivity) - 1
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    Settings.setSpeed(this@MainActivity, p + 1)
                    updateSpeed(p + 1)
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        })

        root.addView(Button(this).apply {
            text = "High scores"
            setOnClickListener { showScores() }
        })

        setContentView(root)
    }

    private fun showScores() {
        val list = Settings.scores(this)
        val msg = if (list.isEmpty()) "No scores yet." else
            list.mapIndexed { i, s ->
                "${i + 1}. ${s.points} pts  (speed ${s.speed}, ${if (s.walls) "walls" else "no walls"})"
            }.joinToString("\n")
        AlertDialog.Builder(this)
            .setTitle("High scores")
            .setMessage(msg)
            .setPositiveButton("Close", null)
            .setNeutralButton("Clear") { _, _ -> Settings.clearScores(this) }
            .show()
    }
}
