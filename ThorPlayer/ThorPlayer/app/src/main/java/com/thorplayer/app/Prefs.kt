package com.thorplayer.app

import android.content.Context
import android.graphics.Color
import okhttp3.Credentials

data class Accent(val name: String, val color: Int)
data class Bg(val name: String, val bg: Int, val surface: Int, val surface2: Int)

object Prefs {
    val accents = listOf(
        Accent("Menta", Color.parseColor("#5EE0A0")),
        Accent("Coral", Color.parseColor("#FF8A65")),
        Accent("Violeta", Color.parseColor("#B39DFF")),
        Accent("Ámbar", Color.parseColor("#FFC857")),
        Accent("Azul", Color.parseColor("#6FB7FF"))
    )

    val bgs = listOf(
        Bg("Oscuro", Color.parseColor("#0F1115"), Color.parseColor("#181B22"), Color.parseColor("#232834")),
        Bg("AMOLED", Color.parseColor("#000000"), Color.parseColor("#111111"), Color.parseColor("#1C1C1E")),
        Bg("Carbón", Color.parseColor("#1B1D22"), Color.parseColor("#24272E"), Color.parseColor("#2E323A"))
    )

    private fun sp(c: Context) = c.getSharedPreferences("thor", Context.MODE_PRIVATE)

    fun url(c: Context): String = sp(c).getString("url", "") ?: ""
    fun user(c: Context): String = sp(c).getString("user", "") ?: ""
    fun pass(c: Context): String = sp(c).getString("pass", "") ?: ""

    fun setCloud(c: Context, url: String, user: String, pass: String) {
        val u = if (url.isNotEmpty() && !url.endsWith("/")) "$url/" else url
        sp(c).edit().putString("url", u).putString("user", user).putString("pass", pass).apply()
    }

    fun auth(c: Context): String =
        if (user(c).isBlank()) "" else Credentials.basic(user(c), pass(c))

    fun accentIndex(c: Context): Int = sp(c).getInt("accent", 0).coerceIn(0, accents.lastIndex)
    fun bgIndex(c: Context): Int = sp(c).getInt("bg", 0).coerceIn(0, bgs.lastIndex)
    fun accent(c: Context): Accent = accents[accentIndex(c)]
    fun bg(c: Context): Bg = bgs[bgIndex(c)]
    fun setAccent(c: Context, i: Int) = sp(c).edit().putInt("accent", i).apply()
    fun setBg(c: Context, i: Int) = sp(c).edit().putInt("bg", i).apply()

    fun boost(c: Context): Boolean = sp(c).getBoolean("boost", false)
    fun setBoost(c: Context, on: Boolean) = sp(c).edit().putBoolean("boost", on).apply()

    fun eq(c: Context): IntArray {
        val parts = (sp(c).getString("eq", "0,0,0,0,0") ?: "0,0,0,0,0").split(",")
        return IntArray(5) { i -> (parts.getOrNull(i)?.toIntOrNull() ?: 0).coerceIn(-6, 6) }
    }

    fun setEq(c: Context, gains: IntArray) =
        sp(c).edit().putString("eq", gains.joinToString(",")).apply()
}
