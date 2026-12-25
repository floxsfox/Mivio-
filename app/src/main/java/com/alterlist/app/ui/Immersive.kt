package com.alterlist.app.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.LyricLine
import com.alterlist.app.data.Song
import com.alterlist.app.data.watchUrl
import com.alterlist.app.playback.PlayerUiState

private val Soft = Color.White.copy(alpha = 0.14f)

private fun clock(ms: Long) = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

/** Gaya Now Playing "Imersif": sampul penuh di atas yang melebur ke warna sampul. */
@Composable
fun ImmersiveNowPlaying(state: PlayerUiState, song: Song, onClose: () -> Unit, onLyrics: () -> Unit, onQueue: () -> Unit) {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val context = LocalContext.current
    val lib by app.library.data.collectAsState()
    val audio by app.player.audioInfo.collectAsState()
    val dominant by rememberDominantColor(song.thumbnail, Color(0xFF4A4542))
    val base = lerp(dominant, Color.Black, 0.35f)
    var lines by remember(song.id) { mutableStateOf(emptyList<LyricLine>()) }
    LaunchedEffect(song.id) { lines = runCatching { app.lyrics.get(song) }.getOrNull()?.takeIf { it.synced }?.lines.orEmpty() }
    val line = lines.lastOrNull { it.timeMs <= state.positionMs }?.text.orEmpty()
    val duration = state.durationMs.coerceAtLeast(1L)
    var drag by remember(song.id) { mutableStateOf<Float?>(null) }
    val fraction = drag ?: (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)

    Box(Modifier.fillMaxSize().background(base).pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.8f)) {
            Artwork(song.thumbnail, Modifier.fillMaxSize(), RectangleShape, px = 1000)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.3f), 0.25f to Color.Transparent, 0.65f to Color.Transparent, 1f to base)))
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.5f)).clickable(onClick = onClose))
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(onClick = onClose)) {
                    Text("Lagu sekarang", style = T.small, color = Color.White)
                    Text(song.album ?: "Mivio", style = T.screen, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.clip(CircleShape).background(Soft)) {
                    IconBtn(R.drawable.ic_queue, onQueue, tint = Color.White)
                    IconBtn(R.drawable.ic_share, {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, song.watchUrl())
                        context.startActivity(Intent.createChooser(send, "Bagikan lagu"))
                    }, tint = Color.White)
                    IconBtn(R.drawable.ic_more, { ui.openMenu(song) }, tint = Color.White)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = T.screen, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, style = T.title, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                }
                val liked = lib.liked.any { it.id == song.id }
                Box(Modifier.size(50.dp).clip(CircleShape).background(Soft), contentAlignment = Alignment.Center) {
                    IconBtn(if (liked) R.drawable.ic_heart_fill else R.drawable.ic_heart, { app.library.toggleLike(song) }, tint = Color.White)
                }
            }
            // lirik mini: tiga titik saat belum ada baris yang dinyanyikan
            Text(
                line.ifBlank { "• • •" },
                style = T.body,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 2,
                modifier = Modifier.fillMaxWidth().height(52.dp).padding(top = 6.dp).clickable(onClick = onLyrics),
            )
            Box(
                Modifier.fillMaxWidth().height(32.dp)
                    .pointerInput(duration) { detectTapGestures { app.player.seekTo((it.x / size.width * duration).toLong()) } }
                    .pointerInput(duration) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                drag?.let { app.player.seekTo((it * duration).toLong()) }
                                drag = null
                            },
                            onDragCancel = { drag = null },
                        ) { change, _ -> drag = (change.position.x / size.width).coerceIn(0f, 1f) }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.25f)))
                Box(Modifier.fillMaxWidth(fraction).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
            }
            val shown = (fraction * state.durationMs).toLong()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clock(shown), style = T.small, color = Color.White)
                if (audio.isNotBlank()) Text(audio, style = T.small, color = Color.White, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Soft).padding(horizontal = 10.dp, vertical = 3.dp))
                Text("-" + clock((state.durationMs - shown).coerceAtLeast(0L)), style = T.small, color = Color.White)
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_lyrics, onLyrics, tint = Color.White, size = 26.dp, box = 50.dp)
                IconBtn(R.drawable.ic_prev, { app.player.previous() }, tint = Color.White, size = 40.dp, box = 60.dp)
                IconBtn(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, { app.player.togglePlay() }, tint = Color.White, size = 56.dp, box = 76.dp)
                IconBtn(R.drawable.ic_next, { app.player.next() }, tint = Color.White, size = 40.dp, box = 60.dp)
                IconBtn(R.drawable.ic_equalizer, { ui.fxOpen = true }, tint = Color.White, size = 26.dp, box = 50.dp)
            }
            val next = state.queue.getOrNull(state.index + 1)
            Row(Modifier.fillMaxWidth().clip(CircleShape).background(Soft).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(next?.thumbnail, Modifier.size(42.dp), RoundedCornerShape(12.dp))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp).clickable(onClick = onQueue)) {
                    Text("Setelah ini", style = T.small, color = Color.White.copy(alpha = 0.7f))
                    Text(next?.title ?: "Antrean habis", style = T.body, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconBtn(R.drawable.ic_shuffle, { app.player.toggleShuffle() }, tint = if (state.shuffle) AlterColors.Red else Color.White)
                IconBtn(if (state.repeatMode == 1) R.drawable.ic_repeat_one else R.drawable.ic_repeat, { app.player.cycleRepeat() }, tint = if (state.repeatMode != 0) AlterColors.Red else Color.White)
            }
        }
    }
}
