package com.alterlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.ArtistStat
import com.alterlist.app.data.PlayStat
import com.alterlist.app.data.Recap
import com.alterlist.app.data.recap
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/*
 * Rekap story: halaman penuh layar berurutan seperti status WhatsApp. Segmen di atas mengisi sendiri,
 * ketuk kanan = lanjut, ketuk kiri = mundur, tahan = jeda. Datanya dari rekap lokal (Recap) dan streak.
 * Kode Mivio sendiri (Mochy tidak punya fitur ini).
 */

private const val PAGE_MS = 5200

private class StoryPage(val top: Color, val bottom: Color, val content: @Composable () -> Unit)

@Composable
fun StoryRecapScreen(onClose: () -> Unit) {
    val app = AlterApp.instance
    val account by app.account.state.collectAsState()
    val lib by app.library.data.collectAsState()
    val recap = remember(lib.stats, lib.liked, lib.downloads) { lib.recap() }
    val name = account.name.ifBlank { "Tamu" }
    val photo = account.photo
    val streak = lib.streak
    val best = lib.streakBest
    val ink = Color(0xFF04050A)

    val pages =
        remember(recap, streak, best, name, photo) {
            buildList<StoryPage> {
                add(StoryPage(Color(0xFF0B2A33), ink) { StoryIntro(name, photo) })
                add(StoryPage(Color(0xFF3A1230), ink) { StoryStreak(streak, best) })
                if (recap.totalPlays > 0) {
                    add(StoryPage(Color(0xFF10294A), ink) { StoryTotals(recap) })
                    recap.topArtists.firstOrNull()?.let { a -> add(StoryPage(Color(0xFF2B1A4F), ink) { StoryTopArtist(a) }) }
                    if (recap.topSongs.isNotEmpty()) add(StoryPage(Color(0xFF0E3B33), ink) { StoryTopSongs(recap.topSongs.take(3)) })
                    if (recap.topTags.isNotEmpty()) add(StoryPage(Color(0xFF3B2A0E), ink) { StoryGenres(recap.topTags.take(4)) })
                }
                add(StoryPage(Color(0xFF0B2A33), ink) { StoryOutro(name, recap.totalPlays, onClose) })
            }
        }

    var page by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    val safePage = page.coerceIn(0, pages.lastIndex)
    val progress = remember(safePage) { Animatable(0f) }
    BackHandler(onBack = onClose)

    LaunchedEffect(safePage, paused) {
        if (paused) return@LaunchedEffect
        val remaining = ((1f - progress.value) * PAGE_MS).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        if (safePage < pages.lastIndex) page = safePage + 1 else onClose()
    }

    val current = pages[safePage]
    val top by animateColorAsState(current.top, tween(600), label = "storyTop")
    val bottom by animateColorAsState(current.bottom, tween(600), label = "storyBottom")

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .pointerInput(pages.size) {
                var heldLong = false
                detectTapGestures(
                    onPress = {
                        heldLong = false
                        val t0 = System.currentTimeMillis()
                        paused = true
                        tryAwaitRelease()
                        paused = false
                        heldLong = System.currentTimeMillis() - t0 > 260L
                    },
                    onTap = { pos ->
                        if (!heldLong) {
                            if (pos.x < size.width * 0.3f) {
                                if (page > 0) page -= 1
                            } else if (page < pages.lastIndex) {
                                page += 1
                            } else {
                                onClose()
                            }
                        }
                    },
                )
            },
    ) {
        StoryOrbs(AlterColors.Red, Modifier.fillMaxSize())
        Crossfade(targetState = safePage, animationSpec = tween(380), label = "storyPage") { p ->
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(top = 76.dp, start = 24.dp, end = 24.dp, bottom = 24.dp)) {
                pages[p.coerceIn(0, pages.lastIndex)].content()
            }
        }
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 4.dp, top = 10.dp)) {
            StorySegments(pages.size, safePage, progress, Modifier.padding(end = 8.dp))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ProfileAvatar(photo, name, 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = T.small.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Rekap musikmu", style = T.tiny, color = Color.White.copy(alpha = 0.65f))
                }
                IconBtn(R.drawable.ic_close, onClose, tint = Color.White)
            }
        }
    }
}

/** Segmen kemajuan di atas: terisi penuh untuk halaman yang sudah lewat, berjalan untuk halaman ini. */
@Composable
private fun StorySegments(count: Int, page: Int, progress: Animatable<Float, *>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(count) { i ->
            val f = if (i < page) 1f else if (i == page) progress.value else 0f
            Box(
                Modifier.weight(1f).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.28f)),
            ) {
                Box(Modifier.fillMaxWidth(f).fillMaxHeight().background(Color.White))
            }
        }
    }
}

/** Cahaya bergerak pelan di belakang halaman. */
@Composable
private fun StoryOrbs(accent: Color, modifier: Modifier = Modifier) {
    val t by rememberInfiniteTransition(label = "orbs").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbT",
    )
    Canvas(modifier) {
        val a = (t * 2f * Math.PI).toFloat()
        val c1 = Offset(size.width * (0.25f + 0.18f * cos(a)), size.height * (0.28f + 0.12f * sin(a)))
        val r1 = size.width * 0.7f
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color.Transparent), c1, r1), r1, c1)
        val c2 = Offset(size.width * (0.8f + 0.12f * sin(a * 1.3f)), size.height * (0.7f + 0.10f * cos(a)))
        val r2 = size.width * 0.6f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB45CFF).copy(alpha = 0.16f), Color.Transparent), c2, r2), r2, c2)
    }
}

/** Muncul pelan dari bawah setelah jeda [delayMs]. */
@Composable
private fun Rise(delayMs: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMs.toLong())
        a.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    Box(modifier.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 44f
    }) { content() }
}

@Composable
private fun StoryIntro(name: String, photo: String?) {
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 180f)) }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        ProfileAvatar(photo, name, 132.dp, Modifier.graphicsLayer {
            scaleX = pop.value
            scaleY = pop.value
        })
        Spacer(Modifier.height(26.dp))
        Rise(200) { Text("REKAP MUSIKMU", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Spacer(Modifier.height(8.dp))
        Rise(320) { Text(name, style = T.screen.copy(fontSize = 40.sp), color = Color.White, textAlign = TextAlign.Center, maxLines = 2) }
        Spacer(Modifier.height(18.dp))
        Rise(520) { Text("Ketuk untuk lanjut, tahan untuk jeda", style = T.small, color = Color.White.copy(alpha = 0.6f)) }
    }
}

@Composable
private fun StoryStreak(streak: Int, best: Int) {
    val n = animatedCount(streak)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("STREAK", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Rise(120) { Text(n.toString(), style = T.hero.copy(fontSize = 132.sp, fontWeight = FontWeight.Black), color = AlterColors.Red) }
        Rise(260) { Text("hari berturut-turut", style = T.hero, color = Color.White) }
        Spacer(Modifier.height(18.dp))
        Rise(480) {
            Text(
                if (best > streak) "Rekor terbaikmu $best hari" else if (streak > 0) "Ini rekor terbaikmu" else "Putar lagu hari ini untuk memulai",
                style = T.body,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun StoryTotals(recap: Recap) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("SELAMA INI KAMU MEMUTAR", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Spacer(Modifier.height(20.dp))
        BigNumber(animatedCount(recap.totalPlays), "kali pemutaran", 140)
        BigNumber(animatedCount(recap.minutes.toInt()), "menit mendengarkan", 300)
        BigNumber(animatedCount(recap.uniqueArtists), "artis berbeda", 460)
    }
}

@Composable
private fun BigNumber(value: Int, label: String, delayMs: Int) {
    Rise(delayMs, Modifier.padding(vertical = 8.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value.toString(), style = T.hero.copy(fontSize = 64.sp, fontWeight = FontWeight.Black), color = Color.White)
            Text(label, style = T.body, color = Color.White.copy(alpha = 0.7f))
        }
    }
}

@Composable
private fun StoryTopArtist(a: ArtistStat) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("ARTIS TERATAS", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Spacer(Modifier.height(22.dp))
        Rise(160) {
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.size(236.dp).clip(CircleShape).background(AlterColors.Red.copy(alpha = 0.25f)))
                Artwork(a.thumbnail ?: a.topSong.thumbnail, Modifier.size(220.dp), CircleShape, px = 500)
            }
        }
        Spacer(Modifier.height(22.dp))
        Rise(340) { Text(a.name, style = T.screen.copy(fontSize = 34.sp), color = Color.White, textAlign = TextAlign.Center, maxLines = 2) }
        Rise(480) { Text("${a.plays}x diputar", style = T.body, color = Color.White.copy(alpha = 0.7f)) }
    }
}

@Composable
private fun StoryTopSongs(songs: List<PlayStat>) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("LAGU TERATAS", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Spacer(Modifier.height(18.dp))
        songs.forEachIndexed { i, st ->
            Rise(140 + i * 160, Modifier.padding(vertical = 8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = T.hero.copy(fontSize = 40.sp, fontWeight = FontWeight.Black), color = AlterColors.Red, modifier = Modifier.width(48.dp))
                    Artwork(st.song.thumbnail, Modifier.size(68.dp), RoundedCornerShape(12.dp), px = 200)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(st.song.title, style = T.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(st.song.artist, style = T.small, color = Color.White.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${st.count}x", style = T.small, color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun StoryGenres(tags: List<Pair<String, Int>>) {
    val max = tags.first().second.toFloat().coerceAtLeast(1f)
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("GENRE FAVORITMU", style = T.tiny.copy(letterSpacing = 3.sp, fontWeight = FontWeight.Bold), color = AlterColors.RedSoft) }
        Spacer(Modifier.height(22.dp))
        tags.forEachIndexed { i, (tag, n) ->
            val fill = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                delay(200L + i * 150L)
                fill.animateTo(n / max, tween(800, easing = FastOutSlowInEasing))
            }
            Column(Modifier.padding(vertical = 9.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(tag, style = T.title, color = Color.White, modifier = Modifier.weight(1f))
                    Text("$n", style = T.small, color = Color.White.copy(alpha = 0.7f))
                }
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.12f))) {
                    Box(
                        Modifier
                            .fillMaxWidth(fill.value)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(5.dp))
                            .background(Brush.horizontalGradient(listOf(AlterColors.Red, AlterColors.RedSoft))),
                    )
                }
            }
        }
    }
}

@Composable
private fun StoryOutro(name: String, plays: Int, onClose: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Rise(0) { Text("Itu rekapmu,", style = T.hero, color = Color.White.copy(alpha = 0.75f)) }
        Rise(160) { Text(name, style = T.screen.copy(fontSize = 44.sp), color = Color.White, textAlign = TextAlign.Center, maxLines = 2) }
        Spacer(Modifier.height(14.dp))
        Rise(340) {
            Text(
                if (plays > 0) "Terus dengarkan, rekap berikutnya menunggu." else "Putar beberapa lagu dan rekapmu akan terisi di sini.",
                style = T.body,
                color = Color.White.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.height(28.dp))
        Rise(520) {
            Text(
                "Selesai",
                style = T.title.copy(fontWeight = FontWeight.Bold),
                color = AlterColors.OnAccent,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AlterColors.Red).bounceClick(onClick = onClose).padding(horizontal = 36.dp, vertical = 13.dp),
            )
        }
    }
}
