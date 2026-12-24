package com.mivio.poster

import com.alterlist.app.R

/** SATU-SATUNYA tempat untuk mengubah teks, playlist, ikon, dan gambar bawaan. */
object PosterConfig {
    const val BRAND = "Mivio"
    val ICON = R.mipmap.ic_launcher          // ikon Mivio & cover bawaan
    val ART = R.drawable.poster_art           // gambar poster bawaan
    val ART_CUT = R.drawable.poster_cut       // potongan karakternya
    const val MAX_PANEL = 6

    /** cover = path file gambar; null = pakai ICON. Di Mivio, isi dari playlist asli sebelum membuka PosterActivity. */
    data class Song(val title: String, val artist: String, val seconds: Int, val cover: String? = null)

    var playlist: MutableList<Song> = mutableListOf()
}
