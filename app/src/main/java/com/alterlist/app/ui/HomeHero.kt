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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.R
import com.alterlist.app.data.Song
import com.alterlist.app.card.Orb
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import java.time.LocalDate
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

    /** Senin..Minggu pekan ini: jumlah buka, atau null bila hari itu belum dilacak / belum tiba. */
    fun week(c: Context): List<Int?> {
        val now = LocalDate.now()
        val monday = now.toEpochDay() - (now.dayOfWeek.value - 1)
        val p = prefs(c)
        val first = p.all.keys.mapNotNull { it.removePrefix("d").toLongOrNull() }.minOrNull() ?: now.toEpochDay()
        val start = p.getLong("first", first)
        if (!p.contains("first")) p.edit().putLong("first", start).apply()
        return (monday..monday + 6).map { if (it < start || it > now.toEpochDay()) null else p.getInt("d$it", 0) }
    }
}

/** Kiri: bola bintik dari kartu 3D (dicerminkan). Kanan: statistik. Bawah: kotak buka aplikasi pekan ini. */
@Composable
fun OpenStatsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val week = remember { OpenStats.week(context) }
    val today = LocalDate.now().dayOfWeek.value - 1
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { time = (it - start) / 1e9f }
    }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF111A1F))) {
        Row(Modifier.fillMaxWidth().height(120.dp), verticalAlignment = Alignment.CenterVertically) {
            Orb({ time }, Modifier.width(100.dp).fillMaxHeight().graphicsLayer { scaleX = -1f })
            Spacer(Modifier.weight(1f))
            Column(Modifier.padding(end = 16.dp), horizontalAlignment = Alignment.End) {
                Text("${week[today] ?: 0}x", style = T.hero.copy(fontSize = 34.sp), color = Cyan)
                Text("dibuka hari ini", style = T.small, color = Color.White)
                Text("${week.sumOf { it ?: 0 }}x pekan ini", style = T.tiny, color = Cyan.copy(alpha = 0.7f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            week.forEachIndexed { i, n ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = if (i == today) 0.16f else 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (n != null && n > 0) {
                            Image(painterResource(R.drawable.logo_mark), null, Modifier.fillMaxSize(0.62f))
                        } else if (n != null) {
                            Canvas(Modifier.fillMaxSize(0.45f)) {
                                val red = Color(0xFFFF453A)
                                drawLine(red, Offset.Zero, Offset(size.width, size.height), 3.dp.toPx(), StrokeCap.Round)
                                drawLine(red, Offset(size.width, 0f), Offset(0f, size.height), 3.dp.toPx(), StrokeCap.Round)
                            }
                        }
                    }
                    Text("SSRKJSM"[i].toString(), style = T.tiny, color = if (i == today) Color.White else Color.White.copy(alpha = 0.55f))
                }
            }
        }
    }
}
