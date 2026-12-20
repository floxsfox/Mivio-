package com.alterlist.app.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.alterlist.app.data.Lyrics
import com.alterlist.app.fx.AudioFx
import kotlin.math.abs

/** Posisi putar yang bergerak tiap frame (state pemutar hanya diperbarui tiap 400 ms). */
@Composable
fun rememberSmoothPosition(positionMs: Long, playing: Boolean): State<Long> {
    val fx by AudioFx.state.collectAsState()
    val speed = fx.speed
    val out = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, playing, speed) {
        out.longValue = positionMs
        if (!playing) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            out.longValue = positionMs + ((now - start) / 1_000_000.0 * speed).toLong()
        }
    }
    return out
}

/** Indeks baris lirik aktif; hanya memicu gambar ulang saat barisnya berganti. */
@Composable
fun rememberLineIndex(lyrics: Lyrics, position: State<Long>, offsetMs: Int): Int {
    val index by remember(lyrics, offsetMs, position) {
        derivedStateOf { if (lyrics.synced) lyrics.lines.indexOfLast { it.timeMs <= position.value + 150L + offsetMs } else -1 }
    }
    return index
}

/** Teks satu baris lirik. Baris aktif yang punya waktu per kata menyala kata demi kata. */
@Composable
fun LyricText(
    lyrics: Lyrics,
    i: Int,
    active: Boolean,
    position: State<Long>,
    offsetMs: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val line = lyrics.lines[i]
    val words = line.words
    if (!active || words == null) {
        Text(line.text.ifBlank { "♪" }, style = style, color = color, modifier = modifier)
        return
    }
    val nextLine = lyrics.lines.getOrNull(i + 1)?.timeMs ?: Long.MAX_VALUE
    val now = position.value + 80L + offsetMs
    Text(
        buildAnnotatedString {
            words.forEachIndexed { k, w ->
                val end =
                    when {
                        w.endMs > w.startMs -> w.endMs
                        k + 1 < words.size -> words[k + 1].startMs
                        else -> minOf(nextLine, w.startMs + 700L)
                    }
                val lit = ((now - w.startMs).toFloat() / (end - w.startMs).coerceAtLeast(120L)).coerceIn(0f, 1f)
                withStyle(SpanStyle(color = color.copy(alpha = 0.32f + 0.68f * lit))) { append(w.text) }
            }
        },
        style = style,
        modifier = modifier,
    )
}

/**
 * Efek gulir ikut-menyusul: saat baris aktif berganti, baris-baris di bawahnya tertinggal sejenak lalu mengejar,
 * makin jauh makin lambat. Hasilnya gulir lirik terasa mengalir seperti di Mochy dan Apple Music.
 */
@Stable
class LyricsStagger(private val rows: Int) {
    private val lag = FloatArray(rows)
    private val vel = FloatArray(rows)
    private val omega = FloatArray(rows) { 12f }
    private var frame by mutableIntStateOf(0)

    /** Selisih posisi (px) baris [row]; dibaca saat menggambar sehingga hanya menggambar ulang, tidak menyusun ulang. */
    fun lagOf(row: Int): Float {
        if (frame < 0) return 0f
        return if (row in 0 until rows) lag[row] else 0f
    }

    /** Gulir ke bawah sejauh [distancePx] dimulai: baris di bawah [anchor] ditahan di posisi lamanya. */
    fun kick(anchor: Int, distancePx: Float) {
        if (distancePx <= 0f) return
        for (k in 1..MAX_ROWS) {
            val r = anchor + k
            if (r !in 0 until rows) break
            lag[r] += distancePx
            vel[r] = 0f
            omega[r] = 4.6f / (0.16f + 0.055f * k)
        }
        frame++
    }

    /** Jalankan selama daftar lirik tampil. */
    suspend fun run() {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceAtMost(0.04f)
            last = now
            var moved = false
            for (i in 0 until rows) {
                if (lag[i] == 0f && vel[i] == 0f) continue
                val w = omega[i]
                // pegas teredam kritis: kembali ke posisi semula tanpa memantul
                vel[i] += (-w * w * lag[i] - 2f * w * vel[i]) * dt
                lag[i] += vel[i] * dt
                if (abs(lag[i]) < 0.4f && abs(vel[i]) < 4f) {
                    lag[i] = 0f
                    vel[i] = 0f
                }
                moved = true
            }
            if (moved) frame++
        }
    }

    private companion object {
        const val MAX_ROWS = 9
    }
}
