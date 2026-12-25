package com.alterlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.card.MivioCardStage
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val PANEL_FULL = 0
private const val PANEL_MID = 1
private const val PANEL_PEEK = 2

/** Posisi panel geser di tab Kamu: atas (panel penuh), tengah (awal), bawah (kartu dan latar layar penuh). */
private class PanelState {
    /** Tepi atas panel dalam px; hanya dibaca di fase layout / gambar supaya geseran tidak menyusun ulang layar. */
    var y by mutableFloatStateOf(0f)
    var anchor by mutableIntStateOf(PANEL_MID)
    var dragging = false
    var mid = 0f
        private set
    private var peek = 0f
    private var job: Job? = null

    /** 0 = posisi tengah atau lebih tinggi, 1 = panel di bawah (layar penuh). */
    val progress: Float
        get() = if (peek > mid) ((y - mid) / (peek - mid)).coerceIn(0f, 1f) else 0f

    private fun stop(index: Int): Float =
        when (index) {
            PANEL_FULL -> 0f
            PANEL_MID -> mid
            else -> peek
        }

    /** Ukuran layar berubah (mis. mini player muncul): panel tetap di posisi yang sama. */
    fun resize(newMid: Float, newPeek: Float) {
        if (newMid == mid && newPeek == peek) return
        mid = newMid
        peek = newPeek
        job?.cancel()
        y = stop(anchor)
    }

    /** Menggeser panel sejauh [dy]; mengembalikan jarak yang benar-benar terpakai. */
    fun drag(dy: Float): Float {
        job?.cancel()
        val old = y
        y = (old + dy).coerceIn(0f, peek)
        if (y != old) dragging = true
        return y - old
    }

    fun animateTo(scope: CoroutineScope, target: Int, velocity: Float = 0f) {
        job?.cancel()
        anchor = target
        dragging = false
        job =
            scope.launch {
                animate(y, stop(target), velocity, spring(dampingRatio = 0.86f, stiffness = 380f)) { value, _ ->
                    y = value.coerceIn(0f, peek)
                }
            }
    }

    /** Jari dilepas: lemparan cepat pindah satu posisi searah, selain itu ke posisi terdekat. */
    fun release(scope: CoroutineScope, velocity: Float, fling: Float) {
        val target =
            when {
                velocity > fling -> (PANEL_FULL..PANEL_PEEK).firstOrNull { stop(it) > y + 1f } ?: PANEL_PEEK
                velocity < -fling -> (PANEL_PEEK downTo PANEL_FULL).firstOrNull { stop(it) < y - 1f } ?: PANEL_FULL
                else -> (PANEL_FULL..PANEL_PEEK).minBy { abs(stop(it) - y) }
            }
        animateTo(scope, target, velocity)
    }
}

/**
 * Tab "Kamu": kartu 3D dengan latar MIVIO di belakang, dan panel geser di depannya.
 * Tarik panel ke bawah: kartu dan latar jadi layar penuh, kartu bergeser ke tengah. Tarik ke atas: panel penuh.
 */
@Composable
fun YouScreen(padding: PaddingValues) {
    val app = AlterApp.instance
    val context = LocalContext.current
    val account by app.account.state.collectAsState()
    val lib by app.library.data.collectAsState()
    var editing by remember { mutableStateOf(false) }
    var gaming by remember { mutableStateOf(false) }
    val name = account.name.ifBlank { "Tamu" }
    val plays = remember(lib.stats) { lib.stats.values.sumOf { it.count } }
    val topArtist =
        remember(lib.stats) {
            lib.stats.values.groupBy { it.song.artist }.mapValues { e -> e.value.sumOf { it.count } }.maxByOrNull { it.value }?.key
        }
    val ui = LocalUi.current
    val cardNumber = remember(name) { "MIVIO-" + (name.hashCode().toLong() and 0xFFFFFFL).toString(16).uppercase().padStart(6, '0') }

    val scope = rememberCoroutineScope()
    val panel = remember { PanelState() }
    val density = LocalDensity.current
    val fling = with(density) { 400.dp.toPx() }
    val topInset = padding.calculateTopPadding()
    val topInsetPx = with(density) { topInset.toPx() }

    val connection =
        remember(panel, fling) {
            object : NestedScrollConnection {
                // geser ke atas: panel naik dulu, baru daftar di dalamnya menggulir
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (available.y < 0f && source == NestedScrollSource.UserInput) Offset(0f, panel.drag(available.y)) else Offset.Zero

                // geser ke bawah: daftar mentok di atas, sisanya menurunkan panel
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (available.y > 0f && source == NestedScrollSource.UserInput) Offset(0f, panel.drag(available.y)) else Offset.Zero

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (!panel.dragging) return Velocity.Zero
                    // panel sudah mentok di atas: biarkan daftarnya yang meluncur
                    val passToList = panel.y <= 0f && available.y <= 0f
                    panel.release(scope, if (passToList) 0f else available.y, fling)
                    return if (passToList) Velocity.Zero else available
                }
            }
        }

    // navbar dan mini player (digambar di Root) ikut turun mengikuti panel
    LaunchedEffect(panel) { snapshotFlow { panel.progress }.collect { ui.youImmersion = it } }
    DisposableEffect(Unit) { onDispose { ui.youImmersion = 0f } }
    BackHandler(enabled = panel.anchor == PANEL_PEEK && !LocalNavCovered.current) { panel.animateTo(scope, PANEL_MID) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screen = constraints.maxHeight.toFloat()
        val systemNav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val mid = with(density) { (topInset + 350.dp).toPx() }.coerceAtMost(screen * 0.56f)
        // bawah: hanya pegangan panel yang tersisa di atas tombol navigasi ponsel
        val peek = (screen - with(density) { (systemNav + 44.dp).toPx() }).coerceAtLeast(mid)
        panel.resize(mid, peek)
        // kartu di tengah antara judul "Kamu" dan panel; saat layar penuh bergeser ke tengah layar
        val cardMid = (with(density) { (topInset + 66.dp).toPx() } + mid) / 2f
        val cardFull = screen * 0.48f

        // kartu 3D dari source kiriman pengguna (card/MivioCard.kt)
        MivioCardStage(
            avatar = { mod -> ProfileAvatar(account.photo, name, 85.dp, mod) },
            name = name,
            date = "${lib.streak} hari beruntun",
            userId = cardNumber,
            centerY = { cardMid + (cardFull - cardMid) * panel.progress },
            fade = { (panel.y / panel.mid).coerceIn(0f, 1f) },
        )
        Text("Kamu", style = T.screen, color = Color.White, modifier = Modifier.padding(start = 20.dp, top = topInset + 14.dp))

        Column(
            Modifier
                .fillMaxWidth()
                .layout { measurable, c ->
                    val top = panel.y.roundToInt().coerceIn(0, c.maxHeight)
                    val height = c.maxHeight - top
                    val placeable = measurable.measure(c.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, c.maxHeight) { placeable.place(0, top) }
                }
                .graphicsLayer {
                    // sudut membulat menghilang saat panel menyentuh tepi atas
                    val radius = panel.y.coerceIn(0f, 28.dp.toPx())
                    shape = RoundedCornerShape(topStart = radius, topEnd = radius)
                    clip = true
                }
                .background(AlterColors.Bg)
                .pointerInput(Unit) { detectTapGestures { } }
                .nestedScroll(connection),
        ) {
            // ruang status bar, hanya muncul saat panel naik sampai penuh
            Spacer(
                Modifier.layout { measurable, _ ->
                    val height = (topInsetPx - panel.y).coerceIn(0f, topInsetPx).roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(0, height))
                    layout(0, height) { placeable.place(0, 0) }
                },
            )
            // kepala panel: pegangan tarik; ketuk saat panel di bawah untuk menaikkannya lagi
            Column(
                Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = rememberDraggableState { delta -> panel.drag(delta) },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> panel.release(scope, velocity, fling) },
                    )
                    .noRippleClickable { if (panel.anchor == PANEL_PEEK) panel.animateTo(scope, PANEL_MID) },
            ) {
                Box(Modifier.fillMaxWidth().height(28.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.width(44.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.35f)))
                }
                Text(
                    "Apa yang ingin kamu lakukan?",
                    style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    color = Color.White,
                    modifier =
                        Modifier
                            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 14.dp)
                            .graphicsLayer { alpha = ((1f - panel.progress) * 4f).coerceIn(0f, 1f) },
                )
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionTile("Pengaturan", R.drawable.ic_settings, Modifier.weight(1f)) { ui.navigate(Route.Settings) }
                        ActionTile("Statistik", R.drawable.ic_chart, Modifier.weight(1f)) { ui.navigate(Route.Stats) }
                    }
                }
                item {
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ActionTile("Rekap musikmu", R.drawable.ic_history, Modifier.weight(1f)) { ui.navigate(Route.Story) }
                        ActionTile("Edit profil", R.drawable.ic_user, Modifier.weight(1f)) { editing = true }
                    }
                }
                item {
                    val scope = androidx.compose.runtime.rememberCoroutineScope()
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    val saved by AlterApp.instance.library.data.collectAsState()
                    androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        StreakCard(Modifier.padding(horizontal = 20.dp))
                        OpenStatsCard(Modifier.padding(horizontal = 20.dp))
                        ActionTile("Tebak lagu", R.drawable.ic_music_note, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) { gaming = true }
                        ActionTile("Editor poster", R.drawable.ic_sparkle, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) {
                            scope.launch { openPlaylistPoster(ctx, (saved.recent + saved.liked).distinctBy { it.id }.take(12)) }
                        }
                    }
                }
                item {
                    Text(
                        "Aktivitasmu",
                        style = T.title.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
                item {
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Lagu diputar", plays.toString(), Modifier.weight(1f))
                        StatTile("Disukai", lib.liked.size.toString(), Modifier.weight(1f))
                    }
                }
                item {
                    Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatTile("Diunduh", lib.downloads.size.toString(), Modifier.weight(1f))
                        StatTile("Playlist", lib.playlists.size.toString(), Modifier.weight(1f))
                    }
                }
                if (topArtist != null) item { StatTile("Artis paling sering kamu putar", topArtist, Modifier.padding(horizontal = 20.dp).fillMaxWidth()) }
            }
        }
    }
    if (gaming) {
        Dialog(onDismissRequest = { gaming = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            GuessGame { gaming = false }
        }
    }
    if (editing) {
        Dialog(onDismissRequest = { editing = false }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            ProfileSetupScreen(
                title = "Edit profil",
                subtitle = "Ubah nama dan foto yang tampil di tiketmu.",
                confirmLabel = "Simpan",
                initialName = account.name,
                initialPhoto = account.photo,
                onBack = { editing = false },
                onDone = { n, p ->
                    app.account.updateProfile(n, p, context)
                    editing = false
                },
            )
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).background(Color(0xFF141416)).padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(value, style = T.screen.copy(fontSize = 24.sp), color = Color.White, maxLines = 1)
        Text(label, style = T.small, color = AlterColors.Sub, maxLines = 2)
    }
}

/** Ubin aksi gaya layar profil Mochy: ikon di kiri atas, label di kiri bawah. */
@Composable
private fun ActionTile(label: String, icon: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier
            .height(112.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color(0xFF141416))
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Ic(icon, tint = Color.White, size = 26.dp)
        Text(label, style = T.title, color = Color.White, maxLines = 1)
    }
}
