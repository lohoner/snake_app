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
import android.widget.ScrollView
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

        fun check(text: String, get: () -> Boolean, set: (Boolean) -> Unit) {
            root.addView(CheckBox(this).apply {
                this.text = text
                setTextColor(Color.WHITE)
                isChecked = get()
                setOnCheckedChangeListener { _, v -> set(v) }
            })
        }
        val c = this
        check("Walls (off = wrap around)", { Settings.walls(c) }, { Settings.setWalls(c, it) })
        check("Obstacles", { Settings.obstacles(c) }, { Settings.setObstacles(c, it) })
        check("Speed up as you eat", { Settings.ramp(c) }, { Settings.setRamp(c, it) })
        check("Sound & vibration", { Settings.feedback(c) }, { Settings.setFeedback(c, it) })
        check("On-screen D-pad", { Settings.dpad(c) }, { Settings.setDpad(c, it) })

        root.addView(Button(this).apply {
            fun refresh() { text = "Theme: ${Settings.themeNames[Settings.theme(c)]}" }
            refresh()
            setOnClickListener {
                Settings.setTheme(c, (Settings.theme(c) + 1) % Settings.themeNames.size)
                refresh()
            }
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

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(20, 24, 20))
            addView(root)
        })
    }

    private fun showScores() {
        val walls = Settings.walls(this)
        val obstacles = Settings.obstacles(this)
        val speed = Settings.speed(this)
        val list = Settings.scores(this, walls, obstacles, speed)
        val msg = if (list.isEmpty()) "No scores yet for these settings." else
            list.mapIndexed { i, s -> "${i + 1}. ${s.points} pts" }.joinToString("\n")
        val title = "Speed $speed, ${if (walls) "walls" else "no walls"}" +
            if (obstacles) ", obstacles" else ""
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Close", null)
            .setNeutralButton("Clear all") { _, _ -> Settings.clearScores(this) }
            .show()
    }
}
