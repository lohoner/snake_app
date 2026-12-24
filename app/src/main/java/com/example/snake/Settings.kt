package com.example.snake

import android.content.Context

object Settings {
    private const val FILE = "snake"
    private const val MAX_SCORES = 10

    data class Score(val points: Int, val walls: Boolean, val speed: Int)

    private fun prefs(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun walls(c: Context) = prefs(c).getBoolean("walls", true)
    fun setWalls(c: Context, v: Boolean) = prefs(c).edit().putBoolean("walls", v).apply()

    fun speed(c: Context) = prefs(c).getInt("speed", 3)
    fun setSpeed(c: Context, v: Int) = prefs(c).edit().putInt("speed", v.coerceIn(1, 5)).apply()

    fun scores(c: Context): List<Score> =
        prefs(c).getString("scores", "")!!.split(";").mapNotNull {
            val p = it.split("|")
            if (p.size != 3) null else Score(p[0].toInt(), p[1] == "1", p[2].toInt())
        }

    // Returns true if the score made it into the top list.
    fun addScore(c: Context, s: Score): Boolean {
        if (s.points <= 0) return false
        val all = (scores(c) + s).sortedByDescending { it.points }.take(MAX_SCORES)
        prefs(c).edit().putString("scores", all.joinToString(";") {
            "${it.points}|${if (it.walls) 1 else 0}|${it.speed}"
        }).apply()
        return s in all
    }

    fun clearScores(c: Context) = prefs(c).edit().remove("scores").apply()
}
