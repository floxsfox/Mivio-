package com.alterlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.SearchFilter
import com.alterlist.app.data.Song
import com.alterlist.app.data.primaryArtist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

private enum class Game(val title: String) { SONG("Tebak musik"), PUZZLE("Puzzle cover album"), ARTIST("Tebak artis"), COVER("Tebak cover lagu") }

@Composable
fun MiniGames(onClose: () -> Unit) {
    val extra = AlterApp.instance.settings.state.collectAsState().value.miniGames
    var game by remember { mutableStateOf<Game?>(null) }
    BackHandler(game != null) { game = null }
    val back = { game = null }
    when (game) {
        null -> Frame("Mini game", onClose) {
            (if (extra) Game.entries else listOf(Game.SONG)).forEach { g -> GameButton(g.title) { game = g } }
            if (!extra) Text("Game lain: Pengaturan, Select feature, Mini game.", style = T.small, color = AlterColors.Sub)
        }
        Game.SONG -> GuessGame(back)
        Game.PUZZLE -> Puzzle(back)
        Game.ARTIST -> ArtistGame(back)
        Game.COVER -> CoverGame(back)
    }
}

@Composable
private fun Frame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(AlterColors.Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = T.screen, color = Color.White, modifier = Modifier.weight(1f))
            IconBtn(R.drawable.ic_close, onClose, tint = Color.White)
        }
        content()
    }
}

@Composable
private fun Choices(options: List<String>, correct: String, picked: String?, onPick: (String) -> Unit) {
    options.forEach { o ->
        val color = when {
            picked != null && o == correct -> Color(0xFF1F9D55)
            picked == o -> Color(0xFFD64545)
            else -> Color(0xFF17171A)
        }
        GameButton(o, color) { if (picked == null) onPick(o) }
    }
}

@Composable
private fun Puzzle(onClose: () -> Unit) {
    var round by remember { mutableIntStateOf(0) }
    var song by remember { mutableStateOf<Song?>(null) }
    var tiles by remember { mutableStateOf((0..8).toList()) }
    var first by remember { mutableStateOf<Int?>(null) }
    var moves by remember { mutableIntStateOf(0) }
    LaunchedEffect(round) {
        song = null
        song = songPool(12).filter { it.thumbnail != null }.randomOrNull()
        tiles = (0..8).shuffled()
        first = null
        moves = 0
    }
    Frame("Puzzle cover", onClose) {
        val s = song
        if (s == null) {
            Text("Mencari cover…", style = T.body, color = Color.White)
        } else {
            val solved = tiles == (0..8).toList()
            Text(if (solved) "Selesai: ${s.title}" else "Ketuk dua kotak untuk menukar. Langkah: $moves", style = T.body, color = Color.White)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cell = maxWidth / 3
                Column {
                    for (r in 0..2) Row {
                        for (c in 0..2) {
                            val at = r * 3 + c
                            val piece = tiles[at]
                            Box(
                                Modifier.size(cell).clipToBounds()
                                    .border(if (first == at) 3.dp else 0.5.dp, if (first == at) Color.White else Color.Black)
                                    .clickable(enabled = !solved) {
                                        val a = first
                                        if (a == null) {
                                            first = at
                                        } else {
                                            tiles = tiles.toMutableList().also { it[a] = tiles[at]; it[at] = tiles[a] }
                                            first = null
                                            if (a != at) moves++
                                        }
                                    },
                            ) {
                                Artwork(
                                    s.thumbnail,
                                    Modifier.wrapContentSize(Alignment.TopStart, unbounded = true)
                                        .offset(x = -cell * (piece % 3), y = -cell * (piece / 3)).size(cell * 3),
                                    RectangleShape,
                                    px = 720,
                                )
                            }
                        }
                    }
                }
            }
            Text("Gambar asli", style = T.small, color = AlterColors.Sub)
            Artwork(s.thumbnail, Modifier.size(90.dp), RectangleShape)
            GameButton("Cover lain") { round++ }
        }
    }
}

@Composable
private fun CoverGame(onClose: () -> Unit) {
    var pool by remember { mutableStateOf<List<Song>?>(null) }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { pool = songPool(20).filter { it.thumbnail != null } }
    Frame("Tebak cover", onClose) {
        val songs = pool
        val total = minOf(10, songs?.size ?: 0)
        when {
            songs == null -> Text("Menyiapkan…", style = T.body, color = Color.White)
            songs.size < 4 -> Text("Lagu belum cukup. Cek internet.", style = T.body, color = Color.White)
            index >= total -> Text("Skor ${score * 100 / total} ($score dari $total benar)", style = T.screen, color = Color.White)
            else -> key(index) {
                val s = songs[index]
                val options = remember { (songs.filter { it.id != s.id }.shuffled().take(3).map { it.title } + s.title).shuffled() }
                val origin = remember { TransformOrigin((2..8).random() / 10f, (2..8).random() / 10f) }
                var picked by remember { mutableStateOf<String?>(null) }
                LaunchedEffect(picked) {
                    val p = picked ?: return@LaunchedEffect
                    if (p == s.title) score++
                    delay(1500)
                    index++
                }
                val zoom = if (picked == null) 3.5f else 1f
                Box(Modifier.size(220.dp).align(Alignment.CenterHorizontally).clipToBounds()) {
                    Artwork(s.thumbnail, Modifier.fillMaxSize().graphicsLayer(scaleX = zoom, scaleY = zoom, transformOrigin = origin), RectangleShape, px = 720)
                }
                Choices(options, s.title, picked) { picked = it }
            }
        }
    }
}

private class Medley(val artist: String, val songs: List<Song>, val options: List<String>)

private val POPULAR = listOf(
    "Tulus", "Mahalini", "Sheila On 7", "Dewa 19", "Hindia", "Nadin Amizah", "Noah", "Juicy Luicy",
    "Taylor Swift", "Bruno Mars", "Billie Eilish", "The Weeknd", "Coldplay", "BLACKPINK", "Ed Sheeran",
)

private suspend fun medley(used: Set<String>): Medley? {
    val app = AlterApp.instance
    val mine = app.library.data.value.stats.values.map { primaryArtist(it.song.artist) }
    val names = (mine + POPULAR).filter { it.isNotBlank() }.distinct()
    for (name in names.filter { it !in used }.shuffled().take(5)) {
        val songs = try {
            app.yt.searchPage(name, SearchFilter.SONG).entries.mapNotNull { it.toSong() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }.filter { primaryArtist(it.artist).equals(name, ignoreCase = true) }.distinctBy { it.title.lowercase() }
        if (songs.size >= 4) {
            return Medley(name, songs.shuffled().take(4), (names.filter { it != name }.shuffled().take(3) + name).shuffled())
        }
    }
    return null
}

/** Empat lagu dari satu artis, masing-masing 3 detik, diputar berurutan. */
@Composable
private fun ArtistGame(onClose: () -> Unit) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).setAudioAttributes(musicAudio(), true).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }
    var index by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var round by remember { mutableStateOf<Medley?>(null) }
    var picked by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf("") }
    var replay by remember { mutableIntStateOf(0) }
    val used = remember { mutableStateListOf<String>() }
    LaunchedEffect(index) {
        round = null
        picked = null
        if (index >= 5) return@LaunchedEffect
        status = "Menyiapkan…"
        round = medley(used.toSet())?.also { used.add(it.artist) }
        if (round == null) status = "Gagal mengambil lagu. Cek internet."
    }
    LaunchedEffect(round, replay) {
        val r = round ?: return@LaunchedEffect
        r.songs.forEachIndexed { i, song ->
            status = "Cuplikan ${i + 1} dari 4"
            try {
                player.setMediaSource(snippetSource(context, song), 30_000L)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@forEachIndexed
            }
            player.prepare()
            player.play()
            var waited = 0
            while (!player.isPlaying && waited++ < 100 && player.playerError == null) delay(100)
            if (player.isPlaying) delay(3000)
            player.stop()
        }
        status = "Siapa artisnya?"
    }
    LaunchedEffect(picked) {
        val p = picked ?: return@LaunchedEffect
        player.stop()
        if (p == round?.artist) score++
        delay(1800)
        index++
    }
    Frame("Tebak artis", onClose) {
        val r = round
        if (index >= 5) {
            Text("Skor ${score * 20} ($score dari 5 benar)", style = T.screen, color = Color.White)
        } else {
            Text(status, style = T.title, color = Color.White)
            if (r != null) {
                Choices(r.options, r.artist, picked) { picked = it }
                if (status == "Siapa artisnya?" && picked == null) GameButton("Putar lagi") { replay++ }
            } else if (status.startsWith("Gagal")) {
                GameButton("Lewati") { index++ }
            }
        }
    }
}
