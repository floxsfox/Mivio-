package com.alterlist.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.AccountMode
import com.alterlist.app.data.Entry
import com.alterlist.app.data.EntryKind
import com.alterlist.app.data.GenreTags
import com.alterlist.app.data.SearchFilter
import com.alterlist.app.data.Shelf
import com.alterlist.app.data.Taste
import com.alterlist.app.data.Song
import com.alterlist.app.data.UiLoad
import com.alterlist.app.data.topArtists
import com.alterlist.app.data.topSongs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Calendar

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 11 -> "Selamat pagi"
        h < 15 -> "Selamat siang"
        h < 18 -> "Selamat sore"
        else -> "Selamat malam"
    }
}

/** Tinggi baris header beranda (sapaan + ikon): 14dp atas + tombol 44dp + 6dp bawah. */
private val HomeHeaderHeight = 64.dp

@Composable
fun HomeScreen(padding: PaddingValues, onEntry: (Entry) -> Unit) {
    val app = AlterApp.instance
    val ui = LocalUi.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val lib by app.library.data.collectAsState()
    val account by app.account.state.collectAsState()
    val online by app.network.online.collectAsState()
    val reco by app.recommender.state.collectAsState()
    val local by app.localMusic.state.collectAsState()
    val greet = remember { greeting() }

    var yt by remember { mutableStateOf<UiLoad<List<Shelf>>>(UiLoad.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    // Beranda dan rekomendasi bersumber dari YouTube Music; kalau sumbernya dimatikan, tidak ada yang dimuat.
    val homeSources by app.settings.state.collectAsState()
    val useYoutube = homeSources.useYoutube

    // Saat offline tidak ada pemuatan sama sekali. Begitu internet kembali, efek ini jalan lagi otomatis.
    LaunchedEffect(account.mode, reload, online, useYoutube) {
        if (!useYoutube) {
            yt = UiLoad.Idle
            return@LaunchedEffect
        }
        if (!online) return@LaunchedEffect
        yt = UiLoad.Loading
        yt =
            try {
                val shelves = app.yt.home(force = reload > 0)
                if (shelves.isEmpty()) UiLoad.Error("Beranda YouTube Music kosong.") else UiLoad.Data(shelves)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UiLoad.Error(e.message ?: "Gagal memuat beranda")
            }
    }
    // Rekomendasi "Untuk Kamu" dari selera di HP (+ cookie akun bila login).
    LaunchedEffect(account.mode, reload, online, lib.tastePicks, useYoutube) {
        if (!online || !useYoutube) return@LaunchedEffect
        app.recommender.refresh(app.library.snapshot(), force = reload > 0)
    }

    val topArtists = remember(lib.stats) { lib.topArtists(10) }
    val topSongs = remember(lib.stats) { lib.topSongs(15) }
    val recent = remember(lib.recent, online) { lib.recent.filter { online || it.isLocal || app.downloader.isDownloaded(it.id) }.take(15) }
    val dlSongs = remember(lib.downloads) { lib.downloads.map { it.song } }
    val profile = remember(lib.stats, lib.liked, lib.tastePicks) { Taste.build(lib) }
    val result = reco.result

    val quick = remember(lib.recent, lib.downloads, lib.playlists) {
        val items = ArrayList<QuickItem>()
        items.add(QuickItem("Lagu disukai", null, QuickKind.LIKED))
        if (lib.downloads.isNotEmpty()) items.add(QuickItem("Diunduh", null, QuickKind.DOWNLOADS))
        lib.playlists.take(2).forEach { items.add(QuickItem(it.name, it.songs.firstOrNull()?.thumbnail, QuickKind.PLAYLIST, playlistId = it.id)) }
        lib.recent.forEach { s -> if (items.size < 6) items.add(QuickItem(s.title, s.thumbnail, QuickKind.SONG, song = s)) }
        items.take(6)
    }

    fun playGenre(tag: String) {
        scope.launch {
            val songs = try { app.yt.search(GenreTags.queryFor(tag), SearchFilter.SONG).mapNotNull { it.toSong() } } catch (e: Exception) { emptyList() }
            if (songs.isEmpty()) context.toast("Tidak bisa memuat mix $tag") else app.player.playSongs(songs)
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + HomeHeaderHeight,
            bottom = padding.calculateBottomPadding(),
        ),
    ) {
        // grid cepat 2 kolom ala Spotify
        itemsIndexed(quick.chunked(2)) { index, pair ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).appear(index),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { q ->
                    QuickTile(q, Modifier.weight(1f)) {
                        when (q.kind) {
                            QuickKind.LIKED -> ui.navigate(Route.Liked)
                            QuickKind.DOWNLOADS -> ui.navigate(Route.Downloads)
                            QuickKind.PLAYLIST -> q.playlistId?.let { ui.navigate(Route.LocalPlaylist(it)) }
                            QuickKind.SONG -> q.song?.let { app.player.playRadio(it) }
                        }
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }

        // streak harian dengan api beranimasi (juga tampil saat offline)
        item(key = "streak") { StreakCard(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }

        if (!online) {
            // ---------------------------------------------------- OFFLINE: beranda dihentikan
            item {
                OfflineHomeCard(
                    downloads = lib.downloads.size,
                    localSongs = local.songs.size,
                    onDownloads = { ui.navigate(Route.Downloads) },
                    onLocal = { ui.goLocal() },
                )
            }
            if (recent.isNotEmpty()) {
                item {
                    ShelfSection("Bisa diputar offline") {
                        items(recent, key = { it.id }) { s -> MediaCard(s.title, s.artist, s.thumbnail) { app.player.playSongs(listOf(s)) } }
                    }
                }
            }
            if (dlSongs.isNotEmpty()) {
                item {
                    ShelfSection("Unduhanmu") {
                        items(dlSongs.take(20), key = { it.id }) { s -> MediaCard(s.title, s.artist, s.thumbnail) { app.player.playSongs(dlSongs, dlSongs.indexOf(s)) } }
                    }
                }
            }
            if (local.songs.isNotEmpty()) {
                item {
                    ShelfSection("Di perangkat") {
                        items(local.songs.take(20), key = { it.id }) { s -> MediaCard(s.title, s.artist, s.thumbnail) { app.player.playSongs(local.songs, local.songs.indexOf(s)) } }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
            return@LazyColumn
        }

        // -------------------------------------------------------- ONLINE
        val needsPicker = !profile.hasHistory && lib.tastePicks.isEmpty()
        if (needsPicker) {
            item {
                TastePickerCard(initial = emptyList(), onSave = { app.library.setTastePicks(it) })
            }
        }

        if (result != null && result.forYou.isNotEmpty()) {
            item {
                val sub =
                    when {
                        account.mode == AccountMode.GOOGLE -> "Dari akun YouTube Music dan kebiasaanmu"
                        result.basedOn.isNotEmpty() -> "Karena kamu suka ${result.basedOn.joinToString(", ")}"
                        else -> "Dipilih dari genre favoritmu"
                    }
                ForYouHeader(
                    subtitle = sub,
                    loading = reco.loading,
                    onRefresh = { reload++ },
                    onPlay = { app.player.playSongs(result.forYou) },
                )
            }
            item {
                PagedGridShelf(
                    title = null,
                    cells =
                        result.forYou.take(12).mapIndexed { i, s ->
                            val reason = result.reasons[s.id] ?: GenreTags.infer(s).firstOrNull()?.let { "Genre $it" }
                            GridCell(s.title, if (reason != null) s.artist + " \u2022 " + reason else s.artist, s.thumbnail) {
                                app.player.playSongs(result.forYou, i)
                            }
                        },
                )
            }

            if (profile.tags.isNotEmpty()) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(profile.tags.take(8), key = { it.first }) { (tag, _) ->
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(GenreTags.colorFor(tag)).copy(alpha = 0.75f))
                                    .bounceClick { playGenre(tag) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) { Text(tag, style = T.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Color.White) }
                        }
                    }
                }
            }

            if (result.mixes.isNotEmpty()) {
                item {
                    TileGridShelf(
                        "Daily Mix",
                        result.mixes.map { m ->
                            GridCell(m.name, m.blurb, m.songs.firstOrNull { it.thumbnail != null }?.thumbnail) { app.player.playSongs(m.songs) }
                        },
                    )
                }
            }
            if (result.forYou.size > 12) {
                item { SectionTitle("Lagu lainnya untukmu") }
                itemsIndexed(result.forYou.drop(12).take(14), key = { _, s -> "fy" + s.id }) { i, song ->
                    SongRow(song, onClick = { app.player.playSongs(result.forYou, i + 12) })
                }
            }
            result.shelves.forEach { shelf ->
                item(key = "shelf-" + shelf.title) {
                    PagedGridShelf(
                        shelf.title,
                        shelf.songs.mapIndexed { i, s -> GridCell(s.title, s.artist, s.thumbnail) { app.player.playSongs(shelf.songs, i) } },
                    )
                }
            }
            if (result.artists.isNotEmpty()) {
                item {
                    ShelfSection("Artis yang mungkin kamu suka") {
                        items(result.artists, key = { it.id }) { a ->
                            MediaCard(a.name, "Artis", a.thumbnail, shape = CircleShape) {
                                onEntry(Entry(title = a.name, thumbnail = a.thumbnail, browseId = a.id))
                            }
                        }
                    }
                }
            }
        } else if (!needsPicker) {
            if (reco.error != null && !reco.loading) {
                item { ErrorBox(reco.error.orEmpty(), onRetry = { reload++ }) }
            } else {
                item { SectionTitle("Untuk Kamu") }
                item { SkeletonShelf(2, 220.dp) }
            }
        }

        if (recent.isNotEmpty()) {
            item {
                ShelfSection("Putar ulang") {
                    items(recent) { s ->
                        MediaCard(s.title, s.artist, s.thumbnail) { app.player.playRadio(s) }
                    }
                }
            }
        }

        if (local.songs.isNotEmpty()) {
            item {
                ShelfSection("Dari perangkatmu") {
                    items(local.songs.take(15), key = { it.id }) { s -> MediaCard(s.title, s.artist, s.thumbnail) { app.player.playSongs(local.songs, local.songs.indexOf(s)) } }
                }
            }
        }

        if (topArtists.isNotEmpty()) {
            item {
                TileGridShelf(
                    "Mix untukmu",
                    topArtists.take(4).map { a ->
                        GridCell("Mix ${a.name}", "Mulai dari ${a.topSong.title}", a.topSong.thumbnail) {
                            app.player.playPlaylistId("RDAMVM${a.topSong.id}")
                        }
                    },
                )
            }
            item {
                ShelfSection("Artis favoritmu") {
                    items(topArtists) { a ->
                        MediaCard(a.name, "Artis", a.topSong.thumbnail, shape = CircleShape) {
                            if (a.id != null) {
                                onEntry(Entry(title = a.name, thumbnail = a.topSong.thumbnail, browseId = a.id))
                            } else {
                                app.player.playRadio(a.topSong)
                            }
                        }
                    }
                }
            }
        }

        if (topSongs.isNotEmpty()) {
            item {
                ShelfSection("Paling sering kamu putar") {
                    items(topSongs) { s ->
                        MediaCard(s.title, s.artist, s.thumbnail) { app.player.playRadio(s) }
                    }
                }
            }
        }

        when (val s = yt) {
            is UiLoad.Data ->
                items(s.value) { shelf ->
                    val songCount = shelf.entries.count { it.videoId != null }
                    when {
                        // Quick picks / Rekomendasi: hampir semuanya lagu, disusun kolom 4 baris ala YouTube Music
                        shelf.entries.size >= 3 && songCount * 5 >= shelf.entries.size * 4 && isSongGridShelf(shelf.title) ->
                            PagedGridShelf(shelf.title, shelf.entries.map { e -> GridCell(e.title, e.subtitle, e.thumbnail) { onEntry(e) } })
                        // Mix: ubin 2 kolom sejajar ala Spotify
                        shelf.entries.size >= 2 && isMixShelf(shelf.title) ->
                            TileGridShelf(shelf.title, shelf.entries.map { e -> GridCell(e.title, e.subtitle, e.thumbnail) { onEntry(e) } })
                        else ->
                            ShelfSection(shelf.title) {
                                items(shelf.entries) { e ->
                                    MediaCard(
                                        e.title,
                                        e.subtitle,
                                        e.thumbnail,
                                        shape = if (e.kind == EntryKind.ARTIST) CircleShape else RoundedCornerShape(6.dp),
                                    ) { onEntry(e) }
                                }
                            }
                    }
                }
            is UiLoad.Error -> item { ErrorBox(s.message, onRetry = { reload++ }) }
            is UiLoad.Idle -> Unit
            else -> item { SkeletonShelf() }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

        // Header menempel di atas: tidak ikut menggulir pergi, jadi bagian atas layar tidak pernah kosong.
        // Isi daftar memudar halus di bawahnya (fade-out) supaya menyatu dengan latar.
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .drawBehind {
                    val bg = AlterColors.Bg
                    drawRect(bg.copy(alpha = 0.96f))
                    val fade = 28.dp.toPx()
                    drawRect(
                        Brush.verticalGradient(
                            0.0f to bg.copy(alpha = 0.96f),
                            0.45f to bg.copy(alpha = 0.55f),
                            1.0f to bg.copy(alpha = 0f),
                            startY = size.height,
                            endY = size.height + fade,
                        ),
                        topLeft = Offset(0f, size.height),
                        size = Size(size.width, fade),
                    )
                }
                .padding(top = padding.calculateTopPadding()),
        ) {
            Row(
                Modifier.fillMaxWidth().height(HomeHeaderHeight).padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // logo Mivio di pojok kiri atas: tampil setelah logo splash mendarat di sini
                val splashDone = LocalSplashDone.current
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(R.drawable.logo_mark),
                    contentDescription = null,
                    modifier = Modifier.size(30.dp).graphicsLayer { alpha = if (splashDone) 1f else 0f },
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(greet, style = T.screen.copy(fontSize = 22.sp), maxLines = 1)
                    if (account.name.isNotBlank()) {
                        Text(account.name, style = T.small, color = AlterColors.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconBtn(R.drawable.ic_chart, { ui.navigate(Route.Stats) })
                IconBtn(R.drawable.ic_history, { ui.navigate(Route.Recent) })
                // profil: foto dan nama dari akun (tamu maupun Google); ketuk untuk membuka rekap story
                Box(
                    Modifier.padding(start = 2.dp, end = 6.dp).size(36.dp).clip(CircleShape).clickable { ui.navigate(Route.Story) },
                ) {
                    ProfileAvatar(account.photo, account.name.ifBlank { "Tamu" }, 36.dp)
                }
            }
        }
    }

}

private enum class QuickKind { LIKED, DOWNLOADS, PLAYLIST, SONG }

private class QuickItem(
    val title: String,
    val thumbnail: String?,
    val kind: QuickKind,
    val playlistId: String? = null,
    val song: Song? = null,
)

@Composable
private fun QuickTile(item: QuickItem, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(56.dp).clip(RoundedCornerShape(6.dp)).background(AlterColors.Surface2).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (item.kind) {
            QuickKind.LIKED ->
                Box(
                    Modifier.size(56.dp).background(Brush.linearGradient(listOf(AlterColors.Red, Color(0xFF5A0003)))),
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_heart_fill, tint = Color.White, size = 24.dp) }
            QuickKind.DOWNLOADS ->
                Box(
                    Modifier.size(56.dp).background(Brush.linearGradient(listOf(Color(0xFF3A3A3F), Color(0xFF1C1C1F)))),
                    contentAlignment = Alignment.Center,
                ) { Ic(R.drawable.ic_download, tint = Color.White, size = 24.dp) }
            else -> Artwork(item.thumbnail, Modifier.size(56.dp), RoundedCornerShape(0.dp))
        }
        Text(
            item.title,
            style = T.small.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp).weight(1f),
        )
    }
}

/** Satu rak horizontal dengan judul. Isi diberikan lewat [content] (LazyRow). */
@Composable
fun ShelfSection(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.padding(top = 14.dp)) {
        SectionTitle(title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
fun MediaCard(
    title: String,
    subtitle: String,
    thumbnail: String?,
    modifier: Modifier = Modifier,
    size: Dp = 142.dp,
    shape: Shape = RoundedCornerShape(6.dp),
    onClick: () -> Unit,
) {
    Column(modifier.width(size).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Artwork(thumbnail, Modifier.size(size), shape, px = 360)
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = T.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (shape == CircleShape) androidx.compose.ui.text.style.TextAlign.Center else null,
            modifier = Modifier.fillMaxWidth(),
        )
        if (subtitle.isNotBlank()) {
            Text(
                subtitle,
                style = T.small,
                color = AlterColors.Sub,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (shape == CircleShape) androidx.compose.ui.text.style.TextAlign.Center else null,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Kartu "Mix" bergaya Daily Mix: cover + label di bawah dengan gradasi merah. */
@Composable
fun MixCard(name: String, thumbnail: String?, hint: String, onClick: () -> Unit) {
    Column(Modifier.width(160.dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick)) {
        Box(Modifier.size(160.dp).clip(RoundedCornerShape(6.dp))) {
            Artwork(thumbnail, Modifier.fillMaxSize(), RoundedCornerShape(0.dp), px = 400)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, AlterColors.Red.copy(alpha = 0.85f)))),
            )
            Text(
                "Mix $name",
                style = T.title.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold),
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(hint, style = T.small, color = AlterColors.Sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
