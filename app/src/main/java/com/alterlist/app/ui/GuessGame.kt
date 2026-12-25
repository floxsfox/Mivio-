package com.alterlist.app.ui

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.SearchFilter
import com.alterlist.app.data.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val ANSWER_SECONDS = 17f
private val Green = Color(0xFF1F9D55)
private val Wrong = Color(0xFFD64545)
private val Tile = Color(0xFF17171A)

private enum class Level(val label: String, val count: Int, val clip: Int, val extra: Int) {
    EASY("Mudah", 15, 10, 10), MEDIUM("Sedang", 20, 10, 10), HARD("Sulit", 25, 4, 5)
}

/** Mode sulit: lagu acak dari YouTube Music, di luar yang pernah diputar. */
private suspend fun randomPool(need: Int): List<Song> {
    val app = AlterApp.instance
    val known = app.library.data.value.stats.values.map { it.song.title.lowercase() }.toSet()
    val out = mutableListOf<Song>()
    val queries = listOf("hits 2000an indonesia", "indie indonesia", "pop hits", "k-pop hits", "rock classics", "dangdut populer",
        "lagu viral", "anime opening", "edm hits", "90s ballads", "r&b hits", "lagu galau", "city pop", "punk rock")
    for (q in queries.shuffled().take(8)) {
        try {
            out += app.yt.searchPage(q, SearchFilter.SONG).entries.mapNotNull { it.toSong() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            break
        }
        if (out.size >= need * 3) break
    }
    return out.distinctBy { it.title.trim().lowercase() }.filter { it.title.lowercase() !in known }.shuffled()
}

private class Question(val song: Song, val options: List<String>)

private class Answer(val song: Song, val picked: String?)

private fun Song.answerText() = if (artist.isBlank()) title else "$title • $artist"

private fun question(song: Song, pool: List<Song>) =
    Question(song, (pool.filter { it.id != song.id }.shuffled().take(3).map { it.answerText() } + song.answerText()).shuffled())

/** Lagu dari koleksi pengguna; bila kurang, ditambah dari pencarian YouTube Music. */
internal suspend fun songPool(need: Int): List<Song> {
    val app = AlterApp.instance
    val lib = app.library.data.value
    val pool =
        (lib.recent + lib.liked + lib.downloads.map { it.song } + lib.playlists.flatMap { it.songs } + lib.stats.values.map { it.song })
            .toMutableList()
    fun unique() = pool.distinctBy { it.title.trim().lowercase() }
    for (query in listOf("lagu indonesia populer", "lagu barat populer", "lagu viral")) {
        if (unique().size >= need + 8) break
        try {
            pool += app.yt.searchPage(query, SearchFilter.SONG).entries.mapNotNull { it.toSong() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            break
        }
    }
    return unique().shuffled()
}

/** Sumber audio cuplikan. Pemutar terpisah, jadi antrean dan notifikasi tidak membocorkan judul. */
internal fun musicAudio() =
    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

internal suspend fun snippetSource(context: Context, song: Song): MediaSource {
    val app = AlterApp.instance
    var factory: DataSource.Factory =
        DefaultDataSource.Factory(context, DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true))
    var mime: String? = null
    val file = if (song.isLocal) null else app.downloader.fileFor(song.id)
    val uri: Uri =
        when {
            song.isLocal -> Uri.parse(song.uri.orEmpty())
            file != null -> Uri.fromFile(file)
            song.isSoundCloud -> {
                val s = withContext(Dispatchers.IO) { app.soundcloud.resolve(song.id, song.uri) }
                if (s.hls) mime = MimeTypes.APPLICATION_M3U8
                Uri.parse(s.url)
            }
            else -> {
                val s = withContext(Dispatchers.IO) { app.yt.resolveStream(song.id) }
                factory =
                    ResolvingDataSource.Factory(factory) { spec ->
                        val out = spec.withAdditionalHeaders(s.headers)
                        if (s.bounded && s.chunkBytes > 0L) {
                            val unset = spec.length == C.LENGTH_UNSET.toLong()
                            out.subrange(0L, if (unset) s.chunkBytes else minOf(spec.length, s.chunkBytes))
                        } else {
                            out
                        }
                    }
                Uri.parse(s.url)
            }
        }
    return DefaultMediaSourceFactory(factory).createMediaSource(MediaItem.Builder().setUri(uri).setMimeType(mime).build())
}

@Composable
fun GuessGame(onClose: () -> Unit) {
    val context = LocalContext.current
    val player =
        remember {
            val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
            ExoPlayer.Builder(context).setAudioAttributes(audio, true).build()
        }
    DisposableEffect(Unit) { onDispose { player.release() } }

    var level by remember { mutableStateOf<Level?>(null) }
    var questions by remember { mutableStateOf<List<Question>>(emptyList()) }
    var pool by remember { mutableStateOf<List<Song>>(emptyList()) }
    var used by remember { mutableIntStateOf(0) }
    var index by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val answers = remember { mutableStateListOf<Answer>() }

    LaunchedEffect(level) {
        val lv = level ?: return@LaunchedEffect
        val songs = if (lv == Level.HARD) randomPool(lv.count) else songPool(lv.count)
        if (songs.size < 4) {
            message = "Butuh minimal 4 lagu. Cek internet atau putar beberapa lagu dulu."
        } else {
            pool = songs
            questions = songs.take(lv.count).map { question(it, songs) }
            used = questions.size
        }
    }

    Column(
        Modifier.fillMaxSize().background(AlterColors.Bg).statusBarsPadding().navigationBarsPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Tebak Lagu", style = T.screen, color = Color.White, modifier = Modifier.weight(1f))
            IconBtn(R.drawable.ic_close, onClose, tint = Color.White)
        }
        val current = questions.getOrNull(index)
        when {
            level == null -> {
                Text("Pilih tingkat kesulitan", style = T.body, color = AlterColors.Sub)
                Level.entries.forEach { lv -> GameButton("${lv.label} • ${lv.count} lagu • ${lv.clip} detik") { level = lv } }
            }
            message != null -> Text(message.orEmpty(), style = T.body, color = Color.White)
            questions.isEmpty() -> Text("Mengacak lagu…", style = T.body, color = Color.White)
            current != null ->
                key(index, current.song.id) {
                    Text("Lagu ${index + 1} dari ${questions.size}", style = T.small, color = AlterColors.Sub)
                    QuestionView(
                        player = player,
                        q = current,
                        first = level?.clip ?: 10,
                        extra = level?.extra ?: 10,
                        onReplace = {
                            val next = pool.getOrNull(used)
                            used++
                            questions =
                                questions.toMutableList().also {
                                    if (next != null) it[index] = question(next, pool) else it.removeAt(index)
                                }
                        },
                        onDone = { picked ->
                            answers.add(Answer(current.song, picked))
                            index++
                        },
                    )
                }
            else -> {
                val right = answers.count { it.picked == it.song.answerText() }
                val score = if (answers.isEmpty()) 0 else right * 100 / answers.size
                Text("Skor $score", style = T.screen, color = Color.White)
                Text("$right benar dari ${answers.size} lagu", style = T.body, color = AlterColors.Sub)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(answers) { i, a ->
                        val ok = a.picked == a.song.answerText()
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                .background((if (ok) Green else Wrong).copy(alpha = 0.28f)).padding(12.dp),
                        ) {
                            Text("${i + 1}. ${a.song.answerText()}", style = T.body, color = Color.White)
                            if (!ok) Text("Jawabanmu: ${a.picked ?: "waktu habis"}", style = T.small, color = AlterColors.Sub)
                        }
                    }
                }
                GameButton("Main lagi") {
                    answers.clear()
                    questions = emptyList()
                    index = 0
                    level = null
                }
            }
        }
    }
}

@Composable
private fun QuestionView(player: ExoPlayer, q: Question, first: Int, extra: Int, onReplace: () -> Unit, onDone: (String?) -> Unit) {
    val context = LocalContext.current
    var clip by remember { mutableIntStateOf(first) }
    var left by remember { mutableFloatStateOf(ANSWER_SECONDS) }
    var picked by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var sounding by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        player.stop()
        player.clearMediaItems()
        try {
            player.setMediaSource(snippetSource(context, q.song))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
            return@LaunchedEffect
        }
        player.prepare()
        player.play()
        var stuck = 0
        // hitung mundur 17 detik hanya berjalan saat cuplikan tidak berbunyi
        while (!done) {
            delay(100)
            if (player.playerError != null) {
                failed = true
                break
            }
            sounding = player.playbackState != Player.STATE_ENDED && player.currentPosition < clip * 1000L
            if (sounding) {
                stuck = if (player.isPlaying) 0 else stuck + 1
                if (stuck > 150) {
                    failed = true
                    break
                }
            } else {
                player.pause()
                left -= 0.1f
                if (left <= 0f) done = true
            }
        }
    }
    LaunchedEffect(done) {
        if (done) {
            player.pause()
            delay(1500)
            onDone(picked)
        }
    }

    if (failed) {
        Text("Lagu ini gagal dimuat.", style = T.body, color = Color.White)
        GameButton("Ganti lagu") { onReplace() }
        return
    }
    Box(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(110.dp).clip(CircleShape).background(Tile), contentAlignment = Alignment.Center) {
            Ic(R.drawable.ic_music_note, tint = Color.White, size = 48.dp)
        }
    }
    Text(
        if (sounding && !done) "Memutar cuplikan $clip detik…" else "Waktu menebak: ${left.coerceAtLeast(0f).toInt()} detik",
        style = T.title,
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Tile)) {
        Box(Modifier.fillMaxWidth((left / ANSWER_SECONDS).coerceIn(0f, 1f)).height(6.dp).background(AlterColors.Red))
    }
    if (clip == first && !done) {
        GameButton("+$extra detik lagi") {
            clip = first + extra
            sounding = true
            player.play()
        }
    }
    Spacer(Modifier.height(4.dp))
    q.options.forEach { option ->
        val color =
            when {
                done && option == q.song.answerText() -> Green
                done && option == picked -> Wrong
                else -> Tile
            }
        GameButton(option, color) {
            if (!done) {
                picked = option
                done = true
            }
        }
    }
}

@Composable
internal fun GameButton(text: String, color: Color = Tile, onClick: () -> Unit) {
    Text(
        text,
        style = T.title,
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier =
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(color).clickable(onClick = onClick).padding(16.dp),
    )
}
