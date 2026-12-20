package com.alterlist.app.ui

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.Lyrics
import com.alterlist.app.data.UiLoad
import com.alterlist.app.fx.WaveTap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Layar lirik di atas layar kunci, landscape: latar penuh warna sampul, vinyl bersampul di kiri,
 * lirik bergulir halus per kata di kanan, dan tombol kecil di tengah bawah. Lengan jarum bisa digeser untuk melompat.
 * Gaya "Vinyl Sun" hanya menampilkan setengah piringan di tepi kiri. Geser ke atas untuk membuka kunci.
 */
@Composable
fun LockLyricsScreen(onUnlock: () -> Unit, ambient: Boolean = false) {
    val app = AlterApp.instance
    val state by app.player.state.collectAsState()
    val settings by app.settings.state.collectAsState()
    val song = state.current
    val art = song?.let { overlayArt(it) }
    val palette = rememberCoverPalette(art)

    var load by remember(song?.id) { mutableStateOf<UiLoad<Lyrics>>(UiLoad.Loading) }
    LaunchedEffect(song?.id) {
        if (song == null) return@LaunchedEffect
        val result = runCatching { app.lyrics.get(song) }.getOrNull()
        load = if (result != null && result.lines.isNotEmpty()) UiLoad.Data(result) else UiLoad.Idle
    }
    val lyrics = (load as? UiLoad.Data<Lyrics>)?.value
    val lang = settings.translateLang
    val translated by produceState<List<String>?>(initialValue = null, song?.id, lang, lyrics) {
        value = null
        if (song != null && lyrics != null && lang.isNotEmpty()) value = app.translator.translate(song.id, lyrics.lines.map { it.text }, lang)
    }
    val smooth = rememberSmoothPosition(state.positionMs, state.isPlaying)
    val lib by app.library.data.collectAsState()

    // hujan di kaca: selalu di mode ambient, dan di layar kunci bila diaktifkan di Fitur debug
    val rainOn = (ambient && settings.ambientRain) || settings.lockRain
    val scene by produceState<RainScene?>(null, art, rainOn, palette.primary, palette.secondary) {
        if (!rainOn) {
            value = null
            return@produceState
        }
        delay(500) // tunggu warna palet selesai beranimasi
        value = buildRainScene(art, palette.primary.toArgb(), palette.secondary.toArgb())
    }

    val fx = rememberInfiniteTransition(label = "lockFx")
    val orb by fx.animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing)), label = "orb")

    Box(
        Modifier
            .fillMaxSize()
            .background(lerp(palette.primary, Color.Black, 0.35f))
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -200f) onUnlock() },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            },
    ) {
        // latar penuh warna sampul (blur gambar hanya didukung Android 12+, di bawahnya cukup gradasi warna)
        val sceneBmp = scene
        if (rainOn && sceneBmp != null) {
            val image = remember(sceneBmp) { sceneBmp.fog.asImageBitmap() }
            Canvas(Modifier.fillMaxSize()) {
                drawImage(image, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium)
            }
        } else {
        if (art != null && Build.VERSION.SDK_INT >= 31) {
            Artwork(art, Modifier.fillMaxSize().blur(70.dp).graphicsLayer { alpha = 0.6f }, RectangleShape, px = 300)
        }
        Canvas(Modifier.fillMaxSize()) {
            val a = (orb * 2f * PI).toFloat()
            drawRect(Brush.linearGradient(listOf(palette.primary.copy(alpha = 0.55f), palette.secondary.copy(alpha = 0.55f))))
            val c1 = Offset(size.width * (0.30f + 0.20f * cos(a)), size.height * (0.40f + 0.30f * sin(a)))
            val c2 = Offset(size.width * (0.70f + 0.20f * cos(a + PI.toFloat())), size.height * (0.60f + 0.30f * sin(a + PI.toFloat())))
            drawCircle(Brush.radialGradient(listOf(palette.primary.copy(alpha = 0.7f), Color.Transparent), c1, size.width * 0.40f), size.width * 0.40f, c1)
            drawCircle(Brush.radialGradient(listOf(palette.secondary.copy(alpha = 0.7f), Color.Transparent), c2, size.width * 0.45f), size.width * 0.45f, c2)
            drawRect(Color.Black.copy(alpha = 0.22f))
        }
        }

        if (song == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Belum ada lagu yang diputar", style = T.body, color = Color.White.copy(alpha = 0.7f))
            }
        } else {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val sun = settings.lockStyle == 1
                // Vinyl Sun: piringan besar, setengahnya saja yang nongol dari tepi kiri
                // ukuran awal: tinggi layar dikurangi ruang tombol bawah (sama untuk Vinyl dan Vinyl Sun)
                val side = minOf(maxHeight - 66.dp, maxWidth * 0.44f)
                if (sun) {
                    val glow = lerp(palette.primary, Color.White, 0.45f)
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(0f, size.height * 0.52f)
                        val r = size.height * (0.66f + 0.02f * sin(orb * 6f * PI.toFloat()))
                        drawCircle(Brush.radialGradient(0f to glow.copy(alpha = 0.85f), 0.62f to glow.copy(alpha = 0.5f), 1f to Color.Transparent, center = c, radius = r), r, c)
                    }
                }
                val place =
                    if (sun) {
                        Modifier.align(Alignment.CenterStart).offset(x = -(side * 0.5f))
                    } else {
                        Modifier.align(Alignment.CenterStart).displayCutoutPadding().padding(start = 20.dp, bottom = 40.dp)
                    }
                VinylDisc(
                    art,
                    state.isPlaying,
                    place.size(side),
                    progress = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f,
                    durationMs = state.durationMs,
                    onSeek = { app.player.seekTo((it * state.durationMs).toLong()) },
                    showArc = !sun,
                )

                Column(
                    Modifier
                        .fillMaxSize()
                        .displayCutoutPadding()
                        .padding(start = if (sun) side * 0.5f + 8.dp else side + 34.dp, end = 24.dp, top = 10.dp, bottom = 54.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(song.title, style = T.title.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(song.artist, style = T.tiny, color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (sun) {
                                Text("${formatTime(state.positionMs)} / ${formatTime(state.durationMs)}", style = T.tiny, color = Color.White.copy(alpha = 0.55f))
                            }
                        }
                        LockClock()
                    }
                    val area = Modifier.weight(1f).fillMaxWidth()
                    // lagu instrumental (atau liriknya tidak ada) menampilkan visualizer Alterlist
                    val hasWords = lyrics != null && lyrics.lines.any { line -> line.text.any { it.isLetterOrDigit() } }
                    when {
                        load is UiLoad.Loading ->
                            Box(area, contentAlignment = Alignment.CenterStart) {
                                Text("Mencari lirik...", style = T.title, color = Color.White.copy(alpha = 0.6f))
                            }
                        lyrics != null && hasWords -> LockLyricList(song.id, lyrics, translated, smooth, settings.lyricOffsetMs, area)
                        else -> LockVisualizer(song.id, state.isPlaying, palette.primary, area)
                    }
                }

                // tombol kecil di tengah bawah
                Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LockButton(R.drawable.ic_prev, 22.dp) { app.player.previous() }
                    LockButton(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, 30.dp) { app.player.togglePlay() }
                    LockButton(R.drawable.ic_next, 22.dp) { app.player.next() }
                }
                // suka: pojok kiri bawah
                val liked = lib.liked.any { it.id == song.id }
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .displayCutoutPadding()
                        .padding(start = 14.dp, bottom = 8.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.4f))
                        .bounceClick {
                            val nowLiked = app.library.toggleLike(song)
                            if (song.isYoutube) app.scope.launch { app.yt.likeOnAccount(song.id, nowLiked) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Ic(if (liked) R.drawable.ic_heart_fill else R.drawable.ic_heart, tint = if (liked) AlterColors.Red else Color.White, size = 22.dp)
                }
                Column(
                    Modifier.align(Alignment.BottomEnd).displayCutoutPadding().padding(end = 24.dp, bottom = 8.dp).widthIn(max = 220.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    // saat acak aktif urutan antrean tidak sama dengan lagu berikutnya, jadi tidak ditampilkan
                    val next = if (state.shuffle) null else state.queue.getOrNull(state.index + 1)
                    if (next != null) {
                        Text("Berikutnya: ${next.title}", style = T.tiny, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(if (ambient) "Geser ke atas untuk keluar" else "Geser ke atas untuk membuka", style = T.tiny, color = Color.White.copy(alpha = 0.45f), maxLines = 1)
                }
            }
        }
        // kaca berhujan menutupi semuanya (tidak menangkap sentuhan)
        if (rainOn) RainGlassLayer(scene?.sharp, settings.rainLevel, Modifier.fillMaxSize())
        if (ambient) {
            // tombol cepat untuk mematikan/menyalakan hujan
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .displayCutoutPadding()
                    .padding(start = 14.dp, top = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .bounceClick { app.settings.setAmbientRain(!settings.ambientRain) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(if (settings.ambientRain) "Hujan: nyala" else "Hujan: mati", style = T.tiny, color = Color.White.copy(alpha = 0.8f))
            }
        }
    }
}

/** Daftar lirik: baris aktif terang dan tajam di tengah, baris lain memudar, mengecil, dan sedikit buram. */
@Composable
private fun LockLyricList(
    songId: String,
    lyrics: Lyrics,
    translated: List<String>?,
    position: State<Long>,
    offsetMs: Int,
    modifier: Modifier,
) {
    val index = rememberLineIndex(lyrics, position, offsetMs)
    // status gulir baru untuk tiap lagu
    val listState = remember(songId) { androidx.compose.foundation.lazy.LazyListState() }
    // gulir ikut-menyusul ala Mochy: baris di bawah baris aktif mengejar bertahap
    val stagger = remember(lyrics) { LyricsStagger(lyrics.lines.size) }
    LaunchedEffect(stagger) { stagger.run() }
    BoxWithConstraints(
        modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Black, 0.78f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
    ) {
        val viewportPx = with(LocalDensity.current) { maxHeight.toPx() }
        LaunchedEffect(listState, index, viewportPx, translated) {
            if (index < 0) return@LaunchedEffect
            fun find() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            var info = find()
            if (info == null) {
                listState.scrollToItem(index)
                withFrameNanos { }
                info = find() ?: return@LaunchedEffect
            }
            val li = listState.layoutInfo
            val delta = info.offset + info.size / 2f - (li.viewportStartOffset + li.viewportEndOffset) / 2f
            if (abs(delta) > 2f) {
                if (delta > 0f) stagger.kick(index, delta)
                listState.animateScrollBy(delta, tween(560, easing = FastOutSlowInEasing))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(vertical = maxHeight / 2),
            // lirik tersinkron bergulir sendiri, sehingga usapan ke atas tetap membuka kunci
            userScrollEnabled = !lyrics.synced,
        ) {
            itemsIndexed(lyrics.lines) { i, _ ->
                val still = !lyrics.synced
                val current = i == index
                val near = abs(i - index) == 1
                val fade by animateFloatAsState(if (still) 0.9f else if (current) 1f else if (near) 0.45f else 0.24f, tween(500), label = "lineAlpha")
                val zoom by animateFloatAsState(if (still || current) 1f else 0.9f, tween(500, easing = FastOutSlowInEasing), label = "lineScale")
                val soft by animateDpAsState(if (still || current) 0.dp else if (near) 0.8.dp else 1.8.dp, tween(500), label = "lineBlur")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            translationY = stagger.lagOf(i)
                            alpha = fade
                            scaleX = zoom
                            scaleY = zoom
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .blur(soft, BlurredEdgeTreatment.Unbounded)
                        .padding(vertical = 7.dp),
                ) {
                    LyricText(lyrics, i, current, position, offsetMs, T.hero.copy(fontSize = 19.sp, lineHeight = 25.sp), Color.White)
                    val tr = translated?.getOrNull(i)?.trim()
                    if (!tr.isNullOrBlank()) {
                        Text(if (tr.startsWith("(")) tr else "($tr)", style = T.tiny.copy(fontSize = 12.sp), color = Color.White.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

/** Visualizer Wave Candy bawaan, tanpa latar, warnanya mengikuti sampul. */
@Composable
private fun LockVisualizer(songId: String, playing: Boolean, tint: Color, modifier: Modifier) {
    val wave = lerp(tint, Color.White, 0.75f)
    // visualizer Now Playing (bila sedang dipakai) disambungkan lagi setelah layar ini ditutup
    val previous = remember { WaveTap.view }
    LaunchedEffect(songId) { WaveTap.view?.reset() }
    AndroidView(
        modifier = modifier.padding(vertical = 8.dp),
        factory = { ctx ->
            WaveCandyView(ctx).apply {
                lineWidthPx = 1.5f * ctx.resources.displayMetrics.density
                syncOffsetMs = 150
                sampleRate = WaveTap.sampleRate
                WaveTap.view = this
            }
        },
        update = { v ->
            v.waveColor = wave.toArgb()
            v.centerLineColor = wave.copy(alpha = 0.2f).toArgb()
            v.playing = playing
            if (WaveTap.view !== v) WaveTap.view = v
        },
        onRelease = { if (WaveTap.view === it) WaveTap.view = previous },
    )
}

@Composable
private fun LockClock() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(10_000)
        }
    }
    val time = remember(now / 60_000L) { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(now)) }
    val date = remember(now / 60_000L) { java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.getDefault()).format(java.util.Date(now)) }
    Column(horizontalAlignment = Alignment.End) {
        Text(time, style = T.screen.copy(fontSize = 24.sp, fontWeight = FontWeight.Light), color = Color.White)
        Text(date, style = T.tiny, color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun LockButton(icon: Int, size: Dp, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).bounceClick(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(icon, tint = Color.White, size = size)
    }
}
