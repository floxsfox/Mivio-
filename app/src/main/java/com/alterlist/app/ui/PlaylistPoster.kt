package com.alterlist.app.ui

import android.content.Context
import kotlin.math.min
import com.alterlist.app.data.withSize
import com.alterlist.app.data.Net
import com.alterlist.app.data.LocalArt
import android.graphics.BitmapFactory
import android.content.Intent
import android.graphics.Bitmap
import com.alterlist.app.data.Song
import com.mivio.poster.PosterActivity
import com.mivio.poster.PosterConfig
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Menyiapkan lagu dan sampul playlist, lalu membuka editor poster. */
internal suspend fun openPlaylistPoster(context: Context, songs: List<Song>) {
    val list = withContext(Dispatchers.IO) {
        songs.chunked(6).flatMap { part ->
            coroutineScope {
                part.map { song ->
                    async {
                        // disimpan di filesDir karena live wallpaper membacanya lagi
                        val file = File(context.filesDir, "poster_cover_${song.id.hashCode()}.jpg")
                        if (!file.exists()) runCatching {
                            loadCover(context, song)?.let { b -> file.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) } }
                        }
                        val seconds = song.durationText?.split(":")?.fold(0) { t, p -> t * 60 + (p.trim().toIntOrNull() ?: 0) } ?: 0
                        PosterConfig.Song(song.title, song.artist, seconds, file.takeIf { it.length() > 0 }?.path)
                    }
                }.awaitAll()
            }
        }
    }
    PosterConfig.playlist = list.toMutableList()
    context.startActivity(Intent(context, PosterActivity::class.java))
}

private suspend fun loadCover(context: Context, song: com.alterlist.app.data.Song): Bitmap? {
    val url = song.thumbnail ?: return null
    val raw =
        if (LocalArt.isLocalArt(url)) {
            LocalArt.load(context, url, 360)
        } else {
            Net.getBytes(url.withSize(360))?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        } ?: return null
    // sampul dipotong persegi supaya kartu 3D tidak gepeng
    val side = min(raw.width, raw.height)
    return Bitmap.createBitmap(raw, (raw.width - side) / 2, (raw.height - side) / 2, side, side)
}
