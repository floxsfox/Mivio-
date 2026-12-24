package com.alterlist.app.ui

import android.content.Context
import android.media.AudioManager
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.SearchFilter
import com.alterlist.app.data.Song
import com.alterlist.app.fx.AudioFx
import com.alterlist.app.fx.EqPreset
import com.alterlist.app.fx.EqualizerFx
import com.alterlist.app.fx.FxPreset
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Warna panel mode game: hitam pekat dengan aksen putih. Panel digambar dengan software rendering,
// jadi hanya memakai gradasi dan garis (tanpa blur / shader).
private val PanelTop = Color(0xF5121316)
private val PanelBottom = Color(0xFA060607)
private val Ink = Color.White
private val InkSoft = Color.White.copy(alpha = 0.60f)
private val InkFaint = Color.White.copy(alpha = 0.40f)
private val Glass = Color.White.copy(alpha = 0.055f)
private val Hairline = Color.White.copy(alpha = 0.09f)
private val OnWhite = Color(0xFF0B0B0D)
private val BAR_STEPS = floatArrayOf(0.45f, 0.85f, 0.60f, 1f, 0.40f, 0.75f, 0.95f, 0.55f)

private enum class GameTab(val label: String, val icon: Int) {
    NOW("Lagu", R.drawable.ic_music_note),
    LISTS("Playlist", R.drawable.ic_queue),
    FX("Efek", R.drawable.ic_sliders),
    SEARCH("Cari", R.drawable.ic_search),
}

/**
 * Panel musik mode game: gelap, aksen putih, penanda tab cair di tepi kiri. Ditampilkan oleh GameOverlayService di atas
 * game. Geser ke kiri di bagian atas panel, ketuk di luar panel, atau tombol silang untuk menutup.
 */
@Composable
fun GamePanel(
    visible: Boolean,
    onClose: () -> Unit,
    onFocusable: (Boolean) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Panel selalu persegi (1:1), baik potrait maupun landscape: sisi = sisi terpendek layar dikurangi margin
        val side = minOf(maxWidth - 28.dp, maxHeight - 28.dp).coerceAtMost(460.dp)
        val scrim by animateFloatAsState(if (visible) 0.30f else 0f, tween(220), label = "gameScrim")
        // ketuk di luar panel = tutup
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim))
                .pointerInput(Unit) { detectTapGestures { onClose() } },
        )
        AnimatedVisibility(
            visible = visible,
            modifier =
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp)
                    .size(side),
            enter = slideInHorizontally(tween(260)) { -it - 60 } + fadeIn(tween(200)),
            exit = slideOutHorizontally(tween(220)) { -it - 60 } + fadeOut(tween(160)),
        ) {
            PanelBody(onClose, onFocusable)
        }
    }
}

@Composable
private fun PanelBody(
    onClose: () -> Unit,
    onFocusable: (Boolean) -> Unit,
) {
    var tab by remember { mutableStateOf(GameTab.NOW) }
    val shape = RoundedCornerShape(30.dp)
    Column(
        Modifier
            .fillMaxSize()
            // menelan ketukan di dalam panel supaya tidak tembus ke latar yang menutup panel
            .pointerInput(Unit) { detectTapGestures { } }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(PanelTop, PanelBottom)))
            .border(
                1.dp,
                Brush.linearGradient(listOf(Ink.copy(alpha = 0.34f), Ink.copy(alpha = 0.06f), Ink.copy(alpha = 0.05f), Ink.copy(alpha = 0.20f))),
                shape,
            ),
    ) {
        Header(onClose)
        Row(Modifier.weight(1f).fillMaxWidth()) {
            LiquidRail(tab, Modifier.padding(start = 9.dp, bottom = 12.dp).width(60.dp).fillMaxHeight()) { tab = it }
            Box(Modifier.weight(1f).fillMaxHeight().padding(start = 11.dp, end = 14.dp, bottom = 12.dp)) {
                Crossfade(targetState = tab, animationSpec = tween(180), label = "gameTab") { current ->
                    when (current) {
                        GameTab.NOW -> NowTab()
                        GameTab.LISTS -> ListsTab()
                        GameTab.FX -> FxTab()
                        GameTab.SEARCH -> SearchTab(onFocusable)
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(onClose: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            // geser ke kiri di header untuk menutup panel
            .pointerInput(Unit) {
                var total = 0f
                detectHorizontalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -70f) onClose() },
                    onDragCancel = { total = 0f },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        total += dx
                    },
                )
            }
            .padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.mivio_logo), contentDescription = null, modifier = Modifier.width(14.dp).height(16.dp))
        Spacer(Modifier.width(9.dp))
        Text("Mivio", style = T.title.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = Ink)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(4.dp).clip(CircleShape).background(Ink))
        Spacer(Modifier.width(6.dp))
        Text("GAME", style = T.tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp), color = InkFaint)
        Spacer(Modifier.weight(1f))
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(Glass).border(1.dp, Hairline, CircleShape).clickable(onClick = onClose),
            contentAlignment = Alignment.Center,
        ) { Ic(R.drawable.ic_close, tint = Ink, size = 14.dp) }
    }
}

/**
 * Rel tab di tepi kiri dengan penanda cair: ujung depan penanda bergerak cepat dan ekornya menyusul, jadi bentuknya
 * meregang saat pindah tab (rasa yang sama dengan pill navbar). Bisa diketuk atau digeser dengan jari.
 */
@Composable
private fun LiquidRail(selected: GameTab, modifier: Modifier = Modifier, onSelect: (GameTab) -> Unit) {
    val tabs = GameTab.entries
    val latestSelect by rememberUpdatedState(onSelect)
    var front by remember { mutableFloatStateOf(selected.ordinal.toFloat()) }
    var tail by remember { mutableFloatStateOf(selected.ordinal.toFloat()) }
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(140), label = "railPress")

    // animasi hanya berjalan sampai penanda diam, supaya tidak membebani game
    LaunchedEffect(selected) {
        val target = selected.ordinal.toFloat()
        while (abs(target - front) > 0.004f || abs(front - tail) > 0.004f) {
            withFrameNanos { }
            front += (target - front) * 0.24f
            tail += (front - tail) * 0.18f
        }
        front = target
        tail = target
    }

    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier
            .clip(shape)
            .background(Ink.copy(alpha = 0.035f))
            .border(1.dp, Ink.copy(alpha = 0.07f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    pressed = true
                    fun pick(y: Float) = (y / (size.height.toFloat() / tabs.size)).toInt().coerceIn(0, tabs.size - 1)
                    latestSelect(tabs[pick(down.position.y)])
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        change.consume()
                        latestSelect(tabs[pick(change.position.y)])
                    }
                    pressed = false
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val slot = size.height / tabs.size
            val grow = press * 2.dp.toPx()
            val pillHeight = minOf(slot - 8.dp.toPx(), 54.dp.toPx())
            val stretch = abs(front - tail)
            val pillWidth = size.width - 10.dp.toPx() - (stretch * 5.dp.toPx()).coerceAtMost(6.dp.toPx()) + grow * 2
            val top = slot * (minOf(front, tail) + 0.5f) - pillHeight / 2f - grow
            val bottom = slot * (maxOf(front, tail) + 0.5f) + pillHeight / 2f + grow
            val left = (size.width - pillWidth) / 2f
            val origin = Offset(left, top)
            val pill = Size(pillWidth, bottom - top)
            val radius = CornerRadius(minOf(pillWidth, pillHeight) * 0.46f)
            drawRoundRect(
                Brush.verticalGradient(listOf(Ink.copy(alpha = 0.18f), Ink.copy(alpha = 0.06f)), startY = top, endY = bottom),
                origin,
                pill,
                radius,
            )
            // tepi kaca: terang di kiri atas dan kanan bawah, seperti lensa navbar
            drawRoundRect(
                Brush.linearGradient(
                    0f to Ink.copy(alpha = 0.95f),
                    0.32f to Ink.copy(alpha = 0.18f),
                    0.68f to Ink.copy(alpha = 0.10f),
                    1f to Ink.copy(alpha = 0.80f),
                    start = origin,
                    end = Offset(left + pillWidth, bottom),
                ),
                origin,
                pill,
                radius,
                style = Stroke(1.3.dp.toPx()),
            )
            // aksen putih kecil menempel di pinggir rel
            val middle = (top + bottom) / 2f
            drawRoundRect(Ink, Offset(0f, middle - 8.dp.toPx()), Size(2.5.dp.toPx(), 16.dp.toPx()), CornerRadius(2.dp.toPx()))
        }
        Column(Modifier.fillMaxSize()) {
            tabs.forEach { t ->
                val on = t == selected
                Column(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Ic(t.icon, tint = if (on) Ink else InkFaint, size = 20.dp)
                    Spacer(Modifier.height(3.dp))
                    Text(t.label, style = T.tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold), color = if (on) Ink else InkFaint, maxLines = 1)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ tab Lagu

/**
 * Tab Lagu. Isinya diregangkan mengisi seluruh tinggi tab (jarak antarbagian dibagi rata); kalau layar terlalu pendek,
 * isinya tetap bisa digulir.
 */
@Composable
private fun NowTab() {
    val app = AlterApp.instance
    val st by app.player.state.collectAsState()
    val song = st.current
    val context = LocalContext.current
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVol) }
    var drag by remember { mutableStateOf<Float?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        if (song == null) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).clip(CircleShape).background(Glass).border(1.dp, Hairline, CircleShape), contentAlignment = Alignment.Center) {
                    Ic(R.drawable.ic_music_note, tint = InkSoft, size = 24.dp)
                }
                Spacer(Modifier.height(8.dp))
                Text("Belum ada lagu", style = T.body.copy(fontWeight = FontWeight.Bold, fontSize = 14.sp), color = Ink)
                Text("Pilih dari Playlist atau Cari.", style = T.tiny, color = InkFaint, textAlign = TextAlign.Center)
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val cover = RoundedCornerShape(18.dp)
                Artwork(song.thumbnail, Modifier.size(74.dp).border(1.dp, Ink.copy(alpha = 0.16f), cover), cover, px = 200)
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = T.body.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (song.isSoundCloud) {
                            SoundCloudBadge()
                            Spacer(Modifier.width(5.dp))
                        }
                        if (song.explicit) {
                            ExplicitBadge()
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(song.artist, style = T.small.copy(fontSize = 12.sp), color = InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Column {
                val progress = if (st.durationMs > 0L) (st.positionMs.toFloat() / st.durationMs).coerceIn(0f, 1f) else 0f
                SeekBar(
                    value = drag ?: progress,
                    onValueChange = { drag = it },
                    onValueChangeFinished = {
                        drag?.let { app.player.seekTo((it * st.durationMs).toLong()) }
                        drag = null
                    },
                    activeColor = Ink,
                    trackColor = Ink.copy(alpha = 0.14f),
                    trackHeight = 3.dp,
                    thumbRadius = 5.dp,
                    enabled = st.durationMs > 0L,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    Text(formatTime(st.positionMs), style = T.tiny, color = InkFaint)
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(st.durationMs), style = T.tiny, color = InkFaint)
                }
            }
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            ModeButton(R.drawable.ic_shuffle, st.shuffle) { app.player.toggleShuffle() }
            IconBtn(R.drawable.ic_prev, { app.player.previous() }, tint = Ink, size = 26.dp, box = 40.dp)
            Box(
                Modifier
                    .size(52.dp)
                    .border(1.dp, Ink.copy(alpha = 0.30f), CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Ink)
                    .clickable { app.player.togglePlay() },
                contentAlignment = Alignment.Center,
            ) { Ic(if (st.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, tint = OnWhite, size = 24.dp) }
            IconBtn(R.drawable.ic_next, { app.player.next() }, tint = Ink, size = 26.dp, box = 40.dp)
            ModeButton(
                if (st.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                st.repeatMode != Player.REPEAT_MODE_OFF,
            ) { app.player.cycleRepeat() }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Glass)
                .border(1.dp, Hairline, RoundedCornerShape(50))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ic(R.drawable.ic_speaker, tint = InkSoft, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.weight(1f)) {
                SeekBar(
                    value = vol,
                    onValueChange = {
                        vol = it
                        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (it * maxVol).roundToInt(), 0)
                    },
                    onValueChangeFinished = {},
                    activeColor = Ink,
                    trackColor = Ink.copy(alpha = 0.14f),
                    trackHeight = 3.dp,
                    thumbRadius = 5.dp,
                )
            }
        }
    }
}

/** Tombol acak / ulang: titik putih kecil di bawah ikon menandai aktif. */
@Composable
private fun ModeButton(icon: Int, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Ic(icon, tint = if (active) Ink else InkFaint, size = 20.dp)
        if (active) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(4.dp).clip(CircleShape).background(Ink))
        }
    }
}

// ------------------------------------------------------------------ tab Playlist

private data class SongList(val id: String, val name: String, val songs: List<Song>)

@Composable
private fun ListsTab() {
    val app = AlterApp.instance
    val lib by app.library.data.collectAsState()
    val player by app.player.state.collectAsState()
    var openId by remember { mutableStateOf<String?>(null) }
    val lists =
        remember(lib) {
            val out = ArrayList<SongList>()
            out.add(SongList("liked", "Lagu disukai", lib.liked))
            if (lib.recent.isNotEmpty()) out.add(SongList("recent", "Terakhir diputar", lib.recent))
            if (lib.downloads.isNotEmpty()) out.add(SongList("downloads", "Diunduh", lib.downloads.map { it.song }))
            lib.playlists.forEach { out.add(SongList(it.id, it.name, it.songs)) }
            out
        }
    val open = lists.firstOrNull { it.id == openId }

    if (open == null) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(lists, key = { it.id }) { l ->
                val shape = RoundedCornerShape(18.dp)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Glass)
                        .border(1.dp, Hairline, shape)
                        .clickable { openId = l.id }
                        .padding(start = 8.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Ink.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                        val icon =
                            when (l.id) {
                                "liked" -> R.drawable.ic_heart_fill
                                "recent" -> R.drawable.ic_history
                                "downloads" -> R.drawable.ic_download
                                else -> R.drawable.ic_queue
                            }
                        Ic(icon, tint = Ink, size = 18.dp)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.name, style = T.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${l.songs.size} lagu", style = T.tiny, color = InkFaint)
                    }
                    Ic(R.drawable.ic_chevron_right, tint = InkFaint, size = 16.dp)
                }
            }
        }
    } else {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBtn(R.drawable.ic_chevron_left, { openId = null }, tint = Ink, size = 18.dp, box = 34.dp)
                Spacer(Modifier.width(4.dp))
                Text(open.name, style = T.body.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (open.songs.isNotEmpty()) {
                    GameChip("Acak", true) { app.player.playSongs(open.songs, 0, shuffle = true) }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (open.songs.isEmpty()) {
                Text("Daftar ini masih kosong.", style = T.small, color = InkSoft, modifier = Modifier.padding(8.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    itemsIndexed(open.songs) { index, song ->
                        val current = player.current?.id == song.id
                        MiniSongRow(song, current = current, playing = current && player.isPlaying, trailingAdd = false) { app.player.playSongs(open.songs, index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSongRow(song: Song, current: Boolean, playing: Boolean, trailingAdd: Boolean, onClick: () -> Unit) {
    val app = AlterApp.instance
    val context = LocalContext.current
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (current) Ink.copy(alpha = 0.09f) else Color.Transparent)
            .border(1.dp, if (current) Ink.copy(alpha = 0.22f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.thumbnail, Modifier.size(38.dp), RoundedCornerShape(10.dp), px = 96)
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, style = T.body.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (song.isSoundCloud) {
                    SoundCloudBadge()
                    Spacer(Modifier.width(4.dp))
                }
                if (song.explicit) {
                    ExplicitBadge()
                    Spacer(Modifier.width(4.dp))
                }
                Text(song.artist, style = T.tiny, color = InkFaint, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (current) {
            Spacer(Modifier.width(6.dp))
            GameBars(playing)
        }
        if (trailingAdd) {
            IconBtn(
                R.drawable.ic_plus,
                {
                    app.player.addToQueue(song)
                    context.toast("Ditambahkan ke antrean")
                },
                tint = InkSoft,
                size = 18.dp,
                box = 34.dp,
            )
        }
    }
}

/**
 * Tiga batang putih kecil di lagu yang sedang aktif; diam saat dijeda. Hanya sekitar 8 gambar per detik: jendela overlay
 * digambar software, jadi animasi 60 fps akan ikut membebani game.
 */
@Composable
private fun GameBars(playing: Boolean) {
    var step by remember { mutableIntStateOf(0) }
    LaunchedEffect(playing) {
        while (playing) {
            delay(120)
            step++
        }
    }
    Canvas(Modifier.width(13.dp).height(12.dp)) {
        val bar = 2.5.dp.toPx()
        val gap = (size.width - bar * 3) / 2f
        for (i in 0 until 3) {
            val level = if (playing) BAR_STEPS[(step + i * 3) % BAR_STEPS.size] else 0.35f
            val h = size.height * level
            drawRoundRect(Ink, Offset(i * (bar + gap), size.height - h), Size(bar, h), CornerRadius(bar / 2f))
        }
    }
}

// ------------------------------------------------------------------ tab Efek

@Composable
private fun FxTab() {
    val fx by AudioFx.state.collectAsState()
    val eq by EqualizerFx.state.collectAsState()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GameLabel("Efek suara")
        FxPreset.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { p -> GameChip(p.label, fx.preset == p, Modifier.weight(1f)) { AudioFx.applyPreset(p) } }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        GameLabel("Equalizer")
        listOf(EqPreset.FLAT, EqPreset.BASS, EqPreset.VOCAL, EqPreset.TREBLE, EqPreset.POP, EqPreset.ROCK, EqPreset.HIPHOP, EqPreset.ELECTRONIC)
            .chunked(2)
            .forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { p -> GameChip(p.label, eq.enabled && eq.preset == p, Modifier.weight(1f)) { EqualizerFx.applyPreset(p) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        Spacer(Modifier.height(2.dp))
        GameChip("Reset semua efek", false, Modifier.fillMaxWidth()) {
            AudioFx.reset()
            EqualizerFx.resetAll()
        }
    }
}

// ------------------------------------------------------------------ tab Cari

@Composable
private fun SearchTab(onFocusable: (Boolean) -> Unit) {
    val app = AlterApp.instance
    val scope = rememberCoroutineScope()
    val sources by app.settings.state.collectAsState()
    val player by app.player.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Song>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun runSearch() {
        val q = query.trim()
        if (q.isEmpty()) return
        scope.launch {
            busy = true
            message = null
            val (yt, sc) =
                coroutineScope {
                    val a =
                        async {
                            if (sources.useYoutube) runCatching { app.yt.search(q, SearchFilter.SONG) }.getOrDefault(emptyList()) else emptyList()
                        }
                    val b =
                        async {
                            if (sources.useSoundcloud) runCatching { app.soundcloud.search(q) }.getOrDefault(emptyList()) else emptyList()
                        }
                    a.await() to b.await()
                }
            val ytSongs = yt.mapNotNull { it.toSong() }
            val scSongs = sc.mapNotNull { it.toSong() }
            val merged = ArrayList<Song>()
            var i = 0
            var j = 0
            while (i < ytSongs.size || j < scSongs.size) {
                repeat(2) { if (i < ytSongs.size) merged.add(ytSongs[i++]) }
                if (j < scSongs.size) merged.add(scSongs[j++])
            }
            results = merged
            if (merged.isEmpty()) message = "Tidak ada hasil"
            busy = false
        }
    }
    val latestSearch = rememberUpdatedState { runSearch() }

    // saat tab ditutup, jendela panel dikembalikan ke mode tidak fokus supaya game tetap berjalan
    DisposableEffect(Unit) { onDispose { onFocusable(false) } }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(Ink.copy(alpha = 0.07f))
                .border(1.dp, Ink.copy(alpha = 0.14f), RoundedCornerShape(50))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // EditText bawaan Android: bisa memakai IME_FLAG_NO_EXTRACT_UI sehingga keyboard landscape tidak menutupi seluruh layar
            AndroidView(
                modifier = Modifier.weight(1f).height(40.dp),
                factory = { ctx ->
                    EditText(ctx).apply {
                        hint = "Cari lagu..."
                        setHintTextColor(0x66FFFFFF)
                        setTextColor(android.graphics.Color.WHITE)
                        textSize = 14f
                        background = null
                        setSingleLine(true)
                        inputType = InputType.TYPE_CLASS_TEXT
                        imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
                        val imm = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        addTextChangedListener(
                            object : TextWatcher {
                                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

                                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

                                override fun afterTextChanged(s: Editable?) {
                                    query = s?.toString().orEmpty()
                                }
                            },
                        )
                        setOnTouchListener { v, ev ->
                            if (ev.action == MotionEvent.ACTION_DOWN) {
                                // jendela perlu fokus agar keyboard bisa muncul; beri waktu layanan memperbarui flag jendela
                                onFocusable(true)
                                v.postDelayed(
                                    {
                                        v.requestFocus()
                                        imm.showSoftInput(v, 0)
                                    },
                                    140,
                                )
                            }
                            false
                        }
                        setOnEditorActionListener { v, actionId, _ ->
                            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                                imm.hideSoftInputFromWindow(v.windowToken, 0)
                                v.clearFocus()
                                onFocusable(false)
                                latestSearch.value()
                                true
                            } else {
                                false
                            }
                        }
                    }
                },
            )
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(Ink).clickable { latestSearch.value() },
                contentAlignment = Alignment.Center,
            ) { Ic(R.drawable.ic_search, tint = OnWhite, size = 16.dp) }
        }
        Spacer(Modifier.height(8.dp))
        when {
            busy -> Text("Mencari...", style = T.small, color = InkSoft, modifier = Modifier.padding(8.dp))
            message != null -> Text(message.orEmpty(), style = T.small, color = InkSoft, modifier = Modifier.padding(8.dp))
            results.isEmpty() ->
                Text(
                    "Ketik judul lagu atau artis lalu tekan cari. Hasil dari YouTube Music dan SoundCloud sesuai sumber yang aktif.",
                    style = T.tiny,
                    color = InkFaint,
                    modifier = Modifier.padding(8.dp),
                )
            else ->
                LazyColumn(Modifier.fillMaxSize()) {
                    items(results, key = { it.id }) { song ->
                        val current = player.current?.id == song.id
                        MiniSongRow(song, current = current, playing = current && player.isPlaying, trailingAdd = true) { app.player.playRadio(song) }
                    }
                }
        }
    }
}

// ------------------------------------------------------------------ komponen kecil

@Composable
private fun GameLabel(text: String) {
    Row(Modifier.padding(top = 4.dp, start = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(4.dp).clip(CircleShape).background(Ink))
        Spacer(Modifier.width(7.dp))
        Text(text.uppercase(), style = T.tiny.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp), color = InkSoft)
    }
}

@Composable
private fun GameChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .clip(shape)
            .background(if (selected) Ink else Glass)
            .border(1.dp, if (selected) Ink else Hairline, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = T.tiny.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold), color = if (selected) OnWhite else Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
