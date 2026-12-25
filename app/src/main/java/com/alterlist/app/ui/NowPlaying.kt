package com.alterlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import com.alterlist.app.fx.WaveTap
import com.alterlist.app.mochy.MochyPosterBackdrop
import com.alterlist.app.mochy.MochyPosterFrame
import com.alterlist.app.mochy.MochyPosterWords
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import com.alterlist.app.AlterApp
import com.alterlist.app.data.TRANSLATE_LANGS
import com.alterlist.app.R
import com.alterlist.app.data.Lyrics
import com.alterlist.app.data.Song
import com.alterlist.app.data.UiLoad
import com.alterlist.app.fx.AudioFx
import com.alterlist.app.fx.FxPreset
import com.alterlist.app.fx.FxState
import com.alterlist.app.playback.PlayerUiState
import kotlinx.coroutines.launch

private enum class Panel { NONE, LYRICS, QUEUE }

/** Layar "Sedang diputar" penuh: gradasi dari cover, kontrol, lirik, antrean, dan efek suara. */
@Composable
fun NowPlayingScreen(state: PlayerUiState, onClose: () -> Unit) {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val context = LocalContext.current
    val lib by app.library.data.collectAsState()
    val fx by AudioFx.state.collectAsState()
    val sleep by app.player.sleep.collectAsState()
    val downloads by app.downloader.progress.collectAsState()
    var panel by rememberSaveable { mutableStateOf(Panel.NONE) }
    val song = state.current
    if (song?.id == com.alterlist.app.data.PRANK_ID) {
        PrankScreen(onClose)
        return
    }
    // tampilan Now Playing (Setelan > Visualy > Now Playing): 0 Klasik, 1 Layar penuh, 2 Vinyl, 3 Kaca, 4 Poster
    val npStyle = app.settings.state.collectAsState().value.debugNpStyle
    // gaya Poster (dari Mochy): bingkai panel di layar, dibagi antara lingkaran sampul (latar) dan panel kata
    val posterFrame = remember { MochyPosterFrame() }
    val panelDim by androidx.compose.animation.core.animateFloatAsState(if (panel == Panel.NONE) 0f else 0.5f, label = "npDim")

    BackHandler(enabled = panel != Panel.NONE) { panel = Panel.NONE }

    if (npStyle == 5 && song != null && panel == Panel.NONE) {
        ImmersiveNowPlaying(state, song, onClose, onLyrics = { panel = Panel.LYRICS }, onQueue = { panel = Panel.QUEUE })
        return
    }

    val dominant by rememberDominantColor(song?.thumbnail, Color(0xFF3A1214))
    val brush =
        Brush.verticalGradient(
            listOf(dominant, lerp(dominant, AlterColors.Bg, 0.7f), AlterColors.Bg),
        )

    Box(
        Modifier
            .fillMaxSize()
            // Penyerap sentuhan: tanpa ini ketukan di area kosong "tembus" ke layar di belakang
            // (kolom Cari, mini player, tab navigasi) karena Now Playing hanyalah lapisan di atasnya.
            .pointerInput(Unit) { detectTapGestures { } }
            .background(AlterColors.Bg)
            .background(brush),
    ) {
        if (song != null) {
            when (npStyle) {
                1 -> {
                    // layar penuh: sampul memenuhi layar, kontrol di atas bayangan gelap
                    Artwork(song.thumbnail, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape, px = 1000)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.45f),
                                0.3f to Color.Black.copy(alpha = 0.08f),
                                0.55f to Color.Black.copy(alpha = 0.45f),
                                1f to Color.Black.copy(alpha = 0.92f),
                            ),
                        ),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = panelDim)))
                }
                3 -> {
                    // kaca: sampul diburamkan jadi latar, sampul asli dibingkai panel kaca
                    Artwork(song.thumbnail, Modifier.fillMaxSize().blur(60.dp), androidx.compose.ui.graphics.RectangleShape, px = 400)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.82f))),
                        ),
                    )
                }
                4 -> {
                    // Poster (kode dari Mochy): lingkaran sampul besar dari pojok kiri atas, kata-katanya di panel tengah
                    MochyPosterBackdrop(song.thumbnail, posterFrame)
                    // bayangan tipis di atas supaya bar atas tetap terbaca di atas sampul
                    Box(
                        Modifier.fillMaxWidth().height(120.dp).background(
                            Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.40f), Color.Transparent)),
                        ),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = panelDim)))
                }
                else -> Unit
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // bar atas (tarik ke bawah untuk menutup)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .pointerInput(Unit) {
                        var total = 0f
                        detectVerticalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = { if (total > 160f) onClose() },
                            onDragCancel = { total = 0f },
                            onVerticalDrag = { change, dy ->
                                change.consume()
                                total += dy
                            },
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconBtn(R.drawable.ic_chevron_down, onClose)
                if (npStyle == 4) {
                    // gaya Poster: tanpa teks "Sedang diputar"
                    Spacer(Modifier.weight(1f))
                } else {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "SEDANG DIPUTAR",
                            style = T.tiny.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp),
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                        )
                        val sub = song?.album ?: song?.artist.orEmpty()
                        if (sub.isNotBlank()) {
                            Text(sub, style = T.small.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                // deteksi perangkat audio (Bluetooth) di kanan, dekat tombol titik tiga
                if (song != null) OutputIconPill()
                IconBtn(R.drawable.ic_more_vert, { song?.let { ui.openMenu(it) } }, enabled = song != null)
            }

            if (song == null) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Belum ada lagu yang diputar", style = T.body, color = AlterColors.Sub)
                }
            } else {
                // Poster: sampul selebar layar tepat di bawah bar atas (tidak menabrak judul); panel lain tetap berjarak 24dp
                val edge = if (npStyle == 4) 24.dp else 0.dp
                Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp - edge, vertical = 8.dp), contentAlignment = Alignment.Center) {
                    Crossfade(targetState = panel, label = "panel") { p ->
                        when (p) {
                            Panel.NONE ->
                                if (npStyle == 4) {
                                    MochyPosterWords(song, state.positionMs, state.isPlaying, posterFrame) {
                                        val likedNow = lib.liked.any { it.id == song.id }
                                        IconBtn(
                                            if (likedNow) R.drawable.ic_heart_fill else R.drawable.ic_heart,
                                            {
                                                val nowLiked = app.library.toggleLike(song)
                                                if (song.isYoutube) app.scope.launch { app.yt.likeOnAccount(song.id, nowLiked) }
                                            },
                                            modifier = Modifier.align(Alignment.BottomEnd),
                                            tint = if (likedNow) AlterColors.Red else Color.White,
                                            size = 28.dp,
                                            box = 48.dp,
                                        )
                                    }
                                } else {
                                    ArtworkPane(song, state.isPlaying, npStyle)
                                }
                            Panel.LYRICS -> Box(Modifier.fillMaxSize()) // isi lirik ada di LyricsPage (overlay layar penuh)
                            Panel.QUEUE -> Box(Modifier.padding(horizontal = edge)) { QueuePanel(state) }
                        }
                    }
                }

                // judul + suka
                val liked = lib.liked.any { it.id == song.id }
                // gaya Poster menampilkan judul, artis, dan tombol suka di panelnya sendiri: baris ini ditiadakan (tinggi 0) supaya tidak ada ruang kosong
                Row(
                    Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp).then(if (npStyle == 4) Modifier.height(0.dp) else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = T.hero.copy(fontSize = 22.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SongTags(song, gap = 6.dp)
                            Text(song.artist, style = T.title.copy(fontWeight = FontWeight.Medium), color = Color.White.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        // fitur debug: format audio yang sedang diputar
                        val audioInfo by app.player.audioInfo.collectAsState()
                        val showInfo = app.settings.state.collectAsState().value.audioInfo
                        if (showInfo && audioInfo.isNotEmpty()) {
                            Text(audioInfo, style = T.tiny, color = Color.White.copy(alpha = 0.5f), maxLines = 1)
                        }
                    }
                    IconBtn(
                        if (liked) R.drawable.ic_heart_fill else R.drawable.ic_heart,
                        {
                            val nowLiked = app.library.toggleLike(song)
                            if (song.isYoutube) app.scope.launch { app.yt.likeOnAccount(song.id, nowLiked) }
                        },
                        tint = if (liked) AlterColors.Red else Color.White,
                        size = 28.dp,
                        box = 48.dp,
                    )
                }

                // seek bar
                var dragging by remember { mutableStateOf(false) }
                var dragValue by remember { mutableFloatStateOf(0f) }
                val progress = if (state.durationMs > 0L) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                SeekBar(
                    value = if (dragging) dragValue else progress,
                    onValueChange = {
                        dragging = true
                        dragValue = it
                    },
                    onValueChangeFinished = {
                        app.player.seekTo((dragValue * state.durationMs).toLong())
                        dragging = false
                    },
                    enabled = state.durationMs > 0L,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    val shown = if (dragging) (dragValue * state.durationMs).toLong() else state.positionMs
                    Text(formatTime(shown), style = T.tiny, color = Color.White.copy(alpha = 0.7f))
                    Spacer(Modifier.weight(1f))
                    Text(formatTime(state.durationMs), style = T.tiny, color = Color.White.copy(alpha = 0.7f))
                }

                // kontrol utama
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconBtn(R.drawable.ic_shuffle, { app.player.toggleShuffle() }, tint = if (state.shuffle) AlterColors.Red else Color.White, size = 26.dp, box = 50.dp)
                    IconBtn(R.drawable.ic_prev, { app.player.previous() }, size = 34.dp, box = 56.dp, enabled = state.hasPrevious || state.positionMs > 3000)
                    // bentuk dan warna tombol putar mengikuti gaya (Visualy): putih (Alterlist), kaca (Liquid),
                    // kotak bulat terisi (Metrolist), emas (Alder)
                    val playShape = if (Skin.isMaterial) RoundedCornerShape(26.dp) else CircleShape
                    val playInk = if (Skin.isLiquid) Color.White else if (Skin.isClassic) Color.Black else AlterColors.OnAccent
                    Box(
                        Modifier
                            .size(70.dp)
                            .clip(playShape)
                            .then(
                                when {
                                    Skin.isLiquid -> Modifier.glassPanel(playShape, strength = 1.8f)
                                    Skin.isClassic -> Modifier.background(Color.White)
                                    else -> Modifier.background(AlterColors.Red)
                                },
                            )
                            .clickable { app.player.togglePlay() },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isBuffering && !state.isPlaying) {
                            CircularProgressIndicator(Modifier.size(30.dp), color = playInk, strokeWidth = 3.dp)
                        } else {
                            Ic(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, tint = playInk, size = 34.dp)
                        }
                    }
                    IconBtn(R.drawable.ic_next, { app.player.next() }, size = 34.dp, box = 56.dp, enabled = state.hasNext)
                    IconBtn(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                        { app.player.cycleRepeat() },
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) AlterColors.Red else Color.White,
                        size = 26.dp,
                        box = 50.dp,
                    )
                }

                // baris bawah: efek, lirik, antrean, timer, unduh
                val downloaded = lib.downloads.any { it.song.id == song.id }
                val pct = downloads[song.id]
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    BottomAction(R.drawable.ic_sliders, if (fx.isNormal) "Efek" else (fx.preset?.label ?: "Kustom"), !fx.isNormal) {
                        ui.fxOpen = true
                    }
                    BottomAction(R.drawable.ic_lyrics, "Lirik", panel == Panel.LYRICS) {
                        panel = if (panel == Panel.LYRICS) Panel.NONE else Panel.LYRICS
                    }
                    BottomAction(R.drawable.ic_queue, "Antrean", panel == Panel.QUEUE) {
                        panel = if (panel == Panel.QUEUE) Panel.NONE else Panel.QUEUE
                    }
                    BottomAction(R.drawable.ic_timer, if (sleep.active) "Aktif" else "Timer", sleep.active) { ui.sleepOpen = true }
                    // Tombol unduh hanya tampil selama lagu belum terunduh; setelah selesai hilang
                    // dan tombol lain otomatis bergeser mengisi tempatnya (semua berbobot sama).
                    if (!downloaded && !song.isLocal) {
                        BottomAction(
                            R.drawable.ic_download,
                            if (pct != null) (if (pct >= 0) "$pct%" else if (pct == -2) "Menyimpan" else "Antre") else "Unduh",
                            pct != null,
                        ) {
                            if (pct != null) {
                                app.downloader.cancel(song.id)
                            } else {
                                app.downloader.enqueue(song)
                                context.toast("Mengunduh \"${song.title}\"...")
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        // halaman lirik penuh (meniru layar lirik Mochy): menutupi pemutar; tutup lewat pegangan, tarik ke bawah, atau Back.
        // Harus di luar Column (langsung di Box) supaya benar-benar menimpa seluruh layar pemutar.
        if (song != null) {
            androidx.compose.animation.AnimatedVisibility(
                visible = panel == Panel.LYRICS,
                enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(260)) +
                    androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(320)) { it / 14 },
                exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(200)),
            ) {
                LyricsPage(song, state, onClose = { panel = Panel.NONE })
            }
        }
    }
}

/** Pil kecil berisi ikon perangkat audio aktif (speaker, kabel, Bluetooth); ketuk untuk memilih perangkat. */
@Composable
private fun OutputIconPill() {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val output by app.audioOutput.active.collectAsState()
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .width(52.dp)
            .height(32.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.10f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .clickable { ui.outputOpen = true },
        contentAlignment = Alignment.Center,
    ) {
        Ic(outputIcon(output.kind), tint = if (output.isBluetooth) Color(0xFF6FB6FF) else Color.White, size = 18.dp)
    }
}

@Composable
private fun RowScope.BottomAction(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 2.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ic(icon, tint = if (active) AlterColors.Red else Color.White, size = 24.dp)
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = T.tiny,
            color = if (active) AlterColors.Red else Color.White.copy(alpha = 0.75f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ArtworkPane(song: Song, playing: Boolean, npStyle: Int) {
    val app = AlterApp.instance
    // Ketuk sampul: sampul -> visualizer Wave Candy -> (bila Visual nada dinyalakan di Fitur debug) Visual nada -> sampul.
    val settings by app.settings.state.collectAsState()
    var visual by rememberSaveable { mutableStateOf(0) }
    val noteOn = settings.debugNoteVisual
    val mode = if (visual == 2 && !noteOn) 0 else visual
    val palette = rememberCoverPalette(song.thumbnail)
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (playing) 1f else 0.88f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 120f),
        label = "artScale",
    )
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        val shape = RoundedCornerShape(8.dp)
        // Layar penuh, Vinyl, dan Poster tidak memakai kotak sampul (tanpa bayangan / potongan sudut)
        val bare = npStyle == 4 || ((npStyle == 1 || npStyle == 2) && mode == 0)
        // di gaya Poster kotak visualizer tetap berjarak dari tepi layar
        val visualBox = if (npStyle == 4) Modifier.padding(horizontal = 24.dp).clip(shape) else Modifier
        Box(
            Modifier
                .size(side)
                .then(
                    if (bare) {
                        Modifier
                    } else {
                        Modifier
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .shadow(28.dp, shape)
                            .clip(shape)
                    },
                )
                .then(if (!bare) Modifier.morphArtTarget() else Modifier)
                .pointerInput(song.id) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (total < -120f) app.player.next() else if (total > 120f) app.player.previous()
                            total = 0f
                        },
                        onDragCancel = { total = 0f },
                        onHorizontalDrag = { change, dx ->
                            change.consume()
                            total += dx
                        },
                    )
                }
                .pointerInput(noteOn) {
                    detectTapGestures(
                        onTap = {
                            // baca 'visual' saat diketuk (bukan 'mode' hasil komposisi lama) supaya putarannya selalu terkini
                            val cur = if (visual == 2 && !noteOn) 0 else visual
                            visual =
                                when (cur) {
                                    0 -> 1
                                    1 -> if (noteOn) 2 else 0
                                    else -> 0
                                }
                        },
                    )
                },
        ) {
            androidx.compose.animation.Crossfade(
                targetState = mode,
                animationSpec = androidx.compose.animation.core.tween(280),
                label = "artOrWave",
            ) { m ->
                when (m) {
                    1 -> Box(Modifier.fillMaxSize().then(visualBox)) { WaveCandyPane(song.id, playing, palette) }
                    2 -> Box(Modifier.fillMaxSize().then(visualBox)) { NoteRingPane(song.id, playing, palette) }
                    else ->
                        when (npStyle) {
                            1 -> Unit
                            4 -> PosterArt(song.thumbnail)
                            2 -> VinylDisc(song.thumbnail, playing, Modifier.fillMaxSize())
                            3 ->
                                Box(Modifier.fillMaxSize().glassPanel(RoundedCornerShape(30.dp), strength = 1.2f).padding(12.dp)) {
                                    Artwork(song.thumbnail, Modifier.fillMaxSize(), RoundedCornerShape(20.dp), px = 800)
                                }
                            else -> Artwork(song.thumbnail, Modifier.fillMaxSize(), shape, px = 800)
                        }
                }
            }
        }
    }
}

/** Sampul gaya Poster: tepi atas dan bawah memudar (mask alpha) sehingga menyatu dengan latar apa pun, tanpa garis potong. */
@Composable
private fun PosterArt(url: String?) {
    Artwork(
        url,
        Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.74f to Color.Black, 1f to Color.Transparent),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
            },
        androidx.compose.ui.graphics.RectangleShape,
        px = 1000,
    )
}

/** Visual nada (fitur debug) menggantikan sampul: cincin 12 nada yang menyala sesuai nada lagu. Disuapi [WaveTap]. */
@Composable
private fun NoteRingPane(songId: String, playing: Boolean, palette: CoverPalette) {
    val base = Color(0xFF0D0D0E)
    val accent = lerp(palette.primary, Color.White, 0.35f)
    // ganti lagu: kosongkan buffer supaya nada lagu sebelumnya tidak terbawa
    LaunchedEffect(songId) { WaveTap.noteView?.reset() }
    DisposableEffect(Unit) { onDispose { WaveTap.noteView = null } }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(base, lerp(base, palette.primary, 0.28f)))),
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            factory = { ctx ->
                NoteRingView(ctx).apply {
                    syncOffsetMs = 150
                    sampleRate = WaveTap.sampleRate
                    WaveTap.noteView = this
                }
            },
            update = { v ->
                v.accent = accent.toArgb()
                v.playing = playing
                if (WaveTap.noteView !== v) WaveTap.noteView = v
            },
            onRelease = { if (WaveTap.noteView === it) WaveTap.noteView = null },
        )
    }
}

/** Visualizer Wave Candy menggantikan sampul. Disuapi suara akhir dari [WaveTap]; warna gelombang mengikuti sampul. */
@Composable
private fun WaveCandyPane(songId: String, playing: Boolean, palette: CoverPalette) {
    val base = Color(0xFF0D0D0E)
    val wave = lerp(palette.primary, Color.White, 0.35f)
    // ganti lagu: kosongkan buffer supaya gelombang lagu sebelumnya tidak terbawa
    LaunchedEffect(songId) { WaveTap.view?.reset() }
    DisposableEffect(Unit) { onDispose { WaveTap.view = null } }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(base, lerp(base, palette.primary, 0.28f)))),
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            factory = { ctx ->
                WaveCandyView(ctx).apply {
                    // garis tipis ala Wave Candy FL Studio (1dp); sebelumnya 2,5dp terlihat tebal
                    lineWidthPx = 1f * ctx.resources.displayMetrics.density
                    // suara tiba di penyadap sedikit lebih awal dari yang terdengar (buffer perangkat audio)
                    syncOffsetMs = 150
                    sampleRate = WaveTap.sampleRate
                    WaveTap.view = this
                }
            },
            update = { v ->
                v.waveColor = wave.toArgb()
                v.centerLineColor = wave.copy(alpha = 0.14f).toArgb()
                v.playing = playing
                if (WaveTap.view !== v) WaveTap.view = v
            },
            onRelease = { if (WaveTap.view === it) WaveTap.view = null },
        )
    }
}

/**
 * Halaman lirik penuh, meniru layar lirik Mochy: latar sampul yang diburamkan, kepala kecil (sampul, judul, artis),
 * lirik besar rata kiri; baris aktif tajam dan terang, baris lain makin buram dan redup menurut jaraknya dari baris aktif.
 */
@Composable
private fun LyricsPage(song: Song, state: PlayerUiState, onClose: () -> Unit) {
    val app = AlterApp.instance
    val dominant by rememberDominantColor(song.thumbnail, Color(0xFF3A1214))
    var drag by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    Box(
        Modifier
            .fillMaxSize()
            .background(AlterColors.Bg)
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        // latar: sampul diburamkan lalu digelapkan; di Android 11 ke bawah cukup gradasi warna sampul
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            Artwork(song.thumbnail, Modifier.fillMaxSize().blur(80.dp).graphicsLayer { alpha = 0.9f }, androidx.compose.ui.graphics.RectangleShape, px = 300)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(dominant.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.72f))),
            ),
        )
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            // kepala: pegangan tarik, sampul kecil, judul dan artis; tarik ke bawah atau ketuk pegangan untuk menutup
            Column(
                Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (drag > 140f) onClose()
                            drag = 0f
                        },
                        onDragCancel = { drag = 0f },
                    ) { change, dy ->
                        change.consume()
                        drag = (drag + dy).coerceAtLeast(0f)
                    }
                },
            ) {
                Box(Modifier.fillMaxWidth().height(28.dp).clickable(onClick = onClose), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(48.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.55f)))
                }
                Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 12.dp, top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song.thumbnail, Modifier.size(64.dp), RoundedCornerShape(14.dp), px = 200)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, style = T.title.copy(fontSize = 20.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, style = T.body, color = Color.White.copy(alpha = 0.62f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconBtn(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play, { app.player.togglePlay() }, tint = Color.White, size = 26.dp)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp)) {
                LyricsPanel(song, state.positionMs)
            }
        }
    }
}

@Composable
private fun LyricsPanel(song: Song, positionMs: Long) {
    val app = AlterApp.instance
    val settings by app.settings.state.collectAsState()
    var load by remember(song.id) { mutableStateOf<UiLoad<Lyrics>>(UiLoad.Loading) }
    LaunchedEffect(song.id) {
        load = UiLoad.Loading
        val result = runCatching { app.lyrics.get(song) }.getOrNull()
        load = if (result != null && result.lines.isNotEmpty()) UiLoad.Data(result) else UiLoad.Idle
    }
    // layar tetap menyala selama lirik dibuka
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    when (val l = load) {
        is UiLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Color.White, strokeWidth = 3.dp, modifier = Modifier.size(30.dp)) }
        is UiLoad.Data -> {
            val lyrics = l.value
            val lang = settings.translateLang
            val translated by androidx.compose.runtime.produceState<List<String>?>(initialValue = null, song.id, lang, lyrics) {
                value = null
                if (lang.isNotEmpty()) value = app.translator.translate(song.id, lyrics.lines.map { it.text }, lang)
            }
            val listState = rememberLazyListState()
            val playerState by app.player.state.collectAsState()
            val smooth = rememberSmoothPosition(positionMs, playerState.isPlaying)
            val index = rememberLineIndex(lyrics, smooth, settings.lyricOffsetMs)
            // gulir ikut-menyusul: baris di bawah baris aktif mengejar bertahap
            val stagger = remember(lyrics) { LyricsStagger(lyrics.lines.size) }
            LaunchedEffect(stagger) { stagger.run() }
            Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Black, 0.74f to Color.Black, 1f to Color.Transparent),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                            )
                        },
                ) {
                    val viewportPx = with(androidx.compose.ui.platform.LocalDensity.current) { maxHeight.toPx() }
                    // Gulir otomatis: baris aktif selalu diletakkan sedikit di atas tengah layar, dihitung dari ukuran
                    // barisnya yang sebenarnya (baris panjang yang terlipat pun pas). Ruang kosong setengah layar di atas dan
                    // di bawah daftar membuat baris pertama dan terakhir juga bisa naik ke tengah, jadi tidak mentok dan terpotong.
                    LaunchedEffect(index, viewportPx) {
                        if (index < 0) return@LaunchedEffect
                        fun find() = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                        var info = find()
                        if (info == null) {
                            listState.scrollToItem(index)
                            androidx.compose.runtime.withFrameNanos { }
                            info = find() ?: return@LaunchedEffect
                        }
                        val li = listState.layoutInfo
                        val viewportCenter = (li.viewportStartOffset + li.viewportEndOffset) / 2f
                        val delta = info.offset + info.size / 2f - (viewportCenter - viewportPx * 0.08f)
                        if (kotlin.math.abs(delta) > 2f) {
                            if (delta > 0f) stagger.kick(index, delta)
                            listState.animateScrollBy(delta, androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        }
                    }
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = maxHeight / 2),
                    ) {
                        itemsIndexed(lyrics.lines) { i, line ->
                            val current = i == index
                            // Tahap blur dan keredupan menurut jarak dari baris aktif, mengikuti lineLook Mochy:
                            // aktif tajam, tetangganya sedikit buram, sisanya lebih buram; baris sebelumnya paling redup.
                            val dist = if (!lyrics.synced) 0 else if (index < 0) i + 1 else kotlin.math.abs(i - index)
                            val lineBlur by androidx.compose.animation.core.animateDpAsState(
                                when { !lyrics.synced || dist == 0 -> 0.dp; dist == 1 -> 2.dp; else -> 4.dp },
                                androidx.compose.animation.core.tween(350),
                                label = "lineBlur",
                            )
                            val lineAlpha by androidx.compose.animation.core.animateFloatAsState(
                                when {
                                    !lyrics.synced || current -> 1f
                                    i == index + 1 -> 0.5f
                                    i < index -> 0.26f
                                    else -> 0.38f
                                },
                                androidx.compose.animation.core.tween(350),
                                label = "lineAlpha",
                            )
                            val lineScale by androidx.compose.animation.core.animateFloatAsState(
                                when { !lyrics.synced || current -> 1f; i == index + 1 -> 0.98f; else -> 0.93f },
                                androidx.compose.animation.core.tween(350),
                                label = "lineScale",
                            )
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        translationY = stagger.lagOf(i)
                                        scaleX = lineScale
                                        scaleY = lineScale
                                        alpha = lineAlpha
                                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                                    }
                                    .blur(lineBlur, androidx.compose.ui.draw.BlurredEdgeTreatment.Unbounded)
                                    .then(if (lyrics.synced) Modifier.clickable { app.player.seekTo(line.timeMs) } else Modifier)
                                    .padding(vertical = 12.dp),
                            ) {
                                LyricText(
                                    lyrics,
                                    i,
                                    current,
                                    smooth,
                                    settings.lyricOffsetMs,
                                    T.hero.copy(
                                        fontSize = 32.sp,
                                        lineHeight = 40.sp,
                                        shadow = if (current) androidx.compose.ui.graphics.Shadow(Color.White.copy(alpha = 0.32f), androidx.compose.ui.geometry.Offset.Zero, 20f) else null,
                                    ),
                                    Color.White,
                                )
                                val tr = translated?.getOrNull(i)?.trim()
                                if (!tr.isNullOrBlank()) {
                                    Text(
                                        if (tr.startsWith("(")) tr else "($tr)",
                                        style = T.title.copy(fontSize = 17.sp, lineHeight = 23.sp),
                                        color = Color(0xFFE6E6EA).copy(alpha = 0.78f),
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        else ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Lirik tidak tersedia", style = T.body, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
            }
    }
}

@Composable
private fun QueuePanel(state: PlayerUiState) {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Antrean • ${state.queue.size} lagu", style = T.section.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            if (state.queue.any { !it.isLocal }) {
                Text(
                    "Simpan",
                    style = T.small.copy(fontWeight = FontWeight.Bold),
                    color = AlterColors.Sub,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { ui.queueSaveOpen = true }.padding(8.dp),
                )
            }
            if (state.hasNext) {
                Text(
                    "Kosongkan",
                    style = T.small.copy(fontWeight = FontWeight.Bold),
                    color = AlterColors.Sub,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { app.player.clearUpcoming() }.padding(8.dp),
                )
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState) {
            itemsIndexed(state.queue) { i, s ->
                SongRow(
                    s,
                    onClick = { app.player.playQueueIndex(i) },
                    isCurrent = i == state.index,
                    trailing = {
                        IconBtn(R.drawable.ic_close, { app.player.removeFromQueue(i) }, tint = AlterColors.Sub, size = 18.dp)
                    },
                )
            }
        }
    }
}
