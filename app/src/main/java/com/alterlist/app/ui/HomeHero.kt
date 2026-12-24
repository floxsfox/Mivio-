package com.alterlist.app.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.R
import com.alterlist.app.data.Song
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.delay

private val Cyan = Color(0xFF7FEFFF)

/** Carousel sampul rekomendasi: geser otomatis / manual, ada tombol play. */
@Composable
fun RecoCarousel(songs: List<Song>, onPlay: (Int) -> Unit, onEnd: () -> Unit) {
    if (songs.isEmpty()) return
    val pager = rememberPagerState { songs.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged, songs) {
        if (dragged) return@LaunchedEffect
        while (true) {
            delay(4500)
            if (pager.currentPage >= songs.lastIndex) {
                onEnd()
                pager.animateScrollToPage(0)
            } else {
                pager.animateScrollToPage(pager.currentPage + 1)
            }
        }
    }
    HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 24.dp), pageSpacing = 12.dp) { i ->
        val s = songs[i]
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(24.dp)).clickable { onPlay(i) }) {
            Artwork(s.thumbnail, Modifier.fillMaxSize(), RoundedCornerShape(24.dp), px = 800)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f))))
            Row(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = T.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artist, style = T.small, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(52.dp).clip(CircleShape).background(AlterColors.Red), contentAlignment = Alignment.Center) {
                    Ic(R.drawable.ic_play, tint = AlterColors.OnAccent, size = 26.dp)
                }
            }
        }
    }
}

/** Hitungan berapa kali aplikasi dibuka, per hari (disimpan 30 hari). */
object OpenStats {
    private fun prefs(c: Context) = c.getSharedPreferences("mivio_opens", Context.MODE_PRIVATE)

    fun record(c: Context) {
        val today = LocalDate.now().toEpochDay()
        val p = prefs(c)
        val e = p.edit()
        e.putInt("d$today", p.getInt("d$today", 0) + 1)
        p.all.keys.filter { (it.drop(1).toLongOrNull() ?: today) < today - 30 }.forEach { e.remove(it) }
        e.apply()
    }

    /** 7 hari terakhir, urut dari yang terlama. */
    fun week(c: Context): List<Int> {
        val today = LocalDate.now().toEpochDay()
        return (6 downTo 0).map { prefs(c).getInt("d${today - it}", 0) }
    }
}

/** Kiri: visualizer putih (gelombang berjalan ke kiri). Kanan: statistik buka aplikasi. */
@Composable
fun OpenStatsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val week = remember { OpenStats.week(context) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    Row(
        modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(20.dp)).background(Cyan.copy(alpha = 0.10f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            val bars = 16
            val w = size.width / bars
            for (i in 0 until bars) {
                // fase +i: puncak gelombang bergeser ke kiri
                val h = 6.dp.toPx() + abs(sin(time * 2.6f + i * 0.55f) * sin(time * 1.3f + i * 0.21f)) * (size.height - 6.dp.toPx())
                drawRect(Color.White.copy(alpha = 0.9f), Offset(i * w + w * 0.2f, size.height - h), Size(w * 0.6f, h))
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${week.last()}x", style = T.hero.copy(fontSize = 34.sp), color = Cyan)
            Text("dibuka hari ini", style = T.small, color = Color.White)
            Text("${week.sum()}x dalam 7 hari", style = T.tiny, color = Cyan.copy(alpha = 0.7f))
        }
    }
}
