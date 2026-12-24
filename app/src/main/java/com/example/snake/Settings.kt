package com.example.snake

import android.content.Context

object Settings {
    private const val FILE = "snake"
    private const val MAX_SCORES = 10

    val themeNames = listOf("Classic", "Ocean", "Sunset")

    data class Score(val points: Int, val walls: Boolean, val speed: Int, val obstacles: Boolean = false)

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    private fun bool(c: Context, key: String, def: Boolean) = prefs(c).getBoolean(key, def)
    private fun setBool(c: Context, key: String, v: Boolean) = prefs(c).edit().putBoolean(key, v).apply()

    fun walls(c: Context) = bool(c, "walls", true)
    fun setWalls(c: Context, v: Boolean) = setBool(c, "walls", v)

    fun obstacles(c: Context) = bool(c, "obstacles", false)
    fun setObstacles(c: Context, v: Boolean) = setBool(c, "obstacles", v)

    fun ramp(c: Context) = bool(c, "ramp", true)
    fun setRamp(c: Context, v: Boolean) = setBool(c, "ramp", v)

    fun feedback(c: Context) = bool(c, "feedback", true)
    fun setFeedback(c: Context, v: Boolean) = setBool(c, "feedback", v)

    fun dpad(c: Context) = bool(c, "dpad", false)
    fun setDpad(c: Context, v: Boolean) = setBool(c, "dpad", v)

    fun speed(c: Context) = prefs(c).getInt("speed", 3)
    fun setSpeed(c: Context, v: Int) = prefs(c).edit().putInt("speed", v.coerceIn(1, 5)).apply()

    fun theme(c: Context) = prefs(c).getInt("theme", 0).coerceIn(0, themeNames.size - 1)
    fun setTheme(c: Context, v: Int) = prefs(c).edit().putInt("theme", v).apply()

    fun scores(c: Context): List<Score> =
        prefs(c).getString("scores", "")!!.split(";").mapNotNull {
            val p = it.split("|")
            if (p.size < 3) null
            else Score(p[0].toInt(), p[1] == "1", p[2].toInt(), p.getOrNull(3) == "1")
        }

    fun scores(c: Context, walls: Boolean, obstacles: Boolean, speed: Int): List<Score> =
        scores(c).filter { it.walls == walls && it.obstacles == obstacles && it.speed == speed }
            .sortedByDescending { it.points }

    // Keeps the top scores per walls/obstacles/speed combination.
    // Returns true if the score made it into its list.
    fun addScore(c: Context, s: Score): Boolean {
        if (s.points <= 0) return false
        val mine = (scores(c, s.walls, s.obstacles, s.speed) + s).sortedByDescending { it.points }.take(MAX_SCORES)
        val others = scores(c).filterNot { it.walls == s.walls && it.obstacles == s.obstacles && it.speed == s.speed }
        val all = others + mine
        prefs(c).edit().putString("scores", all.joinToString(";") {
            "${it.points}|${if (it.walls) 1 else 0}|${it.speed}|${if (it.obstacles) 1 else 0}"
        }).apply()
        return s in mine
    }

    fun clearScores(c: Context) = prefs(c).edit().remove("scores").apply()
}
