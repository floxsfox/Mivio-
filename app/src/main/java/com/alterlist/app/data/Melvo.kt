package com.alterlist.app.data

import android.content.Context
import java.util.Calendar
import java.util.Locale
import kotlin.math.exp

/**
 * melvo: AI mini (regresi logistik online) yang diam-diam mengatur rekomendasi.
 * Belajar di HP dari lagu yang didengar atau dilewati: artis, genre, dan jam dengar.
 */
class Melvo(context: Context) {
    private val prefs = context.getSharedPreferences("melvo", Context.MODE_PRIVATE)

    private fun features(s: Song): List<String> {
        val time = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) / 6
        return listOf("bias", "a:" + primaryArtist(s.artist).lowercase(Locale.ROOT)) +
            GenreTags.infer(s).flatMap { listOf("t:$it", "t:$it|$time") }
    }

    private fun predict(f: List<String>) = 1.0 / (1.0 + exp(-f.sumOf { prefs.getFloat(it, 0f).toDouble() }))

    @Synchronized
    fun learn(song: Song, enjoyed: Boolean) {
        val f = features(song)
        val step = (0.15 * ((if (enjoyed) 1.0 else 0.0) - predict(f))).toFloat()
        val edit = prefs.edit()
        for (k in f) edit.putFloat(k, (prefs.getFloat(k, 0f) * 0.995f + step).coerceIn(-3f, 3f))
        edit.putInt("#n", prefs.getInt("#n", 0) + 1).apply()
    }

    /** -1..1; pengaruhnya kecil selagi data belajar masih sedikit. */
    fun boost(song: Song): Double = (predict(features(song)) - 0.5) * 2 * (prefs.getInt("#n", 0) / 40.0).coerceAtMost(1.0)

    fun reset() = prefs.edit().clear().apply()
}
