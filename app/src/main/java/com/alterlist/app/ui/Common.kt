package com.alterlist.app.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.alterlist.app.AlterApp
import com.alterlist.app.R
import com.alterlist.app.data.Entry
import com.alterlist.app.data.EntryKind
import com.alterlist.app.data.LocalArt
import com.alterlist.app.data.Net
import com.alterlist.app.data.Song
import com.alterlist.app.data.withSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60L, total % 60L)
}

fun formatBytes(bytes: Long): String =
    when {
        bytes >= 1024L * 1024L * 1024L -> "%.1f GB".format(bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        else -> "%d KB".format(bytes / 1024L)
    }

// ------------------------------------------------------------------ ikon

@Composable
fun Ic(
    @DrawableRes id: Int,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(painterResource(id), contentDescription = null, tint = tint, modifier = modifier.size(size))
}

@Composable
fun IconBtn(
    @DrawableRes id: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
    box: Dp = 44.dp,
    enabled: Boolean = true,
) {
    Box(
        modifier.size(box).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Ic(id, tint = if (enabled) tint else tint.copy(alpha = 0.35f), size = size)
    }
}

// ------------------------------------------------------------------ gambar & warna

@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(6.dp),
    px: Int = 256,
    // false di jendela overlay: jendela itu digambar dengan software rendering dan menolak hardware bitmap (crash)
    allowHardware: Boolean = LocalAllowHardwareBitmaps.current,
) {
    val local = LocalArt.isLocalArt(url)
    Box(modifier.clip(shape).background(AlterColors.Surface2), contentAlignment = Alignment.Center) {
        // ikon nada selalu di bawah: tampil bila lagu tidak punya cover
        if (url == null || local) Ic(R.drawable.ic_music_note, tint = AlterColors.Muted, size = 24.dp)
        if (url != null) {
            if (local) {
                LocalArtImage(url, px.coerceAtMost(512), Modifier.fillMaxSize())
            } else {
                RemoteArt(url, px, allowHardware)
            }
        }
    }
}

/** Gambar untuk overlay (dynamic bar, bola notifikasi): cover lokal lagu unduhan bila ada, supaya tetap muncul tanpa internet. */
@Composable
fun overlayArt(song: com.alterlist.app.data.Song): String? =
    remember(song.id, song.thumbnail) { com.alterlist.app.AlterApp.instance.downloader.artUrl(song) }

private const val ART_MAX_RETRY = 3

/**
 * Cover dari internet. Sinyal lambat / macet tidak lagi membuat kotak cover kosong sampai layar dibuka ulang:
 *  - gagal -> dicoba lagi otomatis (jeda 0,9 / 1,8 / 2,7 detik);
 *  - masih "memuat" lebih dari 7 detik -> dianggap macet dan dicoba lagi;
 *  - tetap gagal setelah beberapa kali -> diambil lewat jalur jaringan yang sama dengan pewarna dominan (HttpURLConnection).
 */
@Composable
private fun RemoteArt(url: String, px: Int, allowHardware: Boolean) {
    val context = LocalPlatformContext.current
    val base = remember(url, px) { url.withSize(px) }
    var attempt by remember(base) { androidx.compose.runtime.mutableIntStateOf(0) }
    var loaded by remember(base) { mutableStateOf(false) }
    var failed by remember(base, attempt) { mutableStateOf(false) }
    LaunchedEffect(base, attempt, failed) {
        if (loaded || attempt >= ART_MAX_RETRY) return@LaunchedEffect
        delay(if (failed) 900L * (attempt + 1) else 7_000L)
        if (!loaded) attempt++
    }
    val request =
        remember(base, attempt, allowHardware) {
            ImageRequest.Builder(context)
                .data(if (attempt == 0) base else "$base#coba$attempt")
                .memoryCacheKey(base)
                .diskCacheKey(base)
                .allowHardware(allowHardware)
                .build()
        }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
        onState = { st ->
            when (st) {
                is AsyncImagePainter.State.Success -> loaded = true
                is AsyncImagePainter.State.Error -> failed = true
                else -> Unit
            }
        },
    )
    if (!loaded && attempt >= ART_MAX_RETRY) {
        val fallback by produceState<ImageBitmap?>(initialValue = null, base) {
            value =
                withContext(Dispatchers.IO) {
                    Net.getBytes(base)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap()
                }
        }
        fallback?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/**
 * Apakah gambar (Coil) boleh dimuat sebagai hardware bitmap. Jendela overlay layanan mode game digambar dengan
 * software rendering dan melempar IllegalArgumentException ("Software rendering doesn't support hardware bitmaps")
 * bila menggambar hardware bitmap, jadi semua konten overlay menyalakan ini ke false lewat [AlterOverlayTheme].
 */
val LocalAllowHardwareBitmaps = androidx.compose.runtime.staticCompositionLocalOf { true }

/** Tema untuk konten yang tampil di jendela overlay (notifikasi bola, panel mode game): gambar tanpa hardware bitmap. */
@Composable
fun AlterOverlayTheme(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(LocalAllowHardwareBitmaps provides false) {
        AlterTheme(content = content)
    }
}

/** Cover lagu dari penyimpanan HP (diambil dari tag audio, di-cache di memori). */
@Composable
fun LocalArtImage(url: String, px: Int, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val bmp by produceState<ImageBitmap?>(initialValue = LocalArt.cached(url, px)?.asImageBitmap(), url, px) {
        if (value == null) {
            value = withContext(Dispatchers.IO) { LocalArt.load(AlterApp.instance, url, px)?.asImageBitmap() }
        }
    }
    val b = bmp
    if (b != null) {
        Image(bitmap = b, contentDescription = null, contentScale = ContentScale.Crop, alpha = alpha, modifier = modifier)
    } else {
        Box(modifier)
    }
}

private val colorCache = ConcurrentHashMap<String, Int>()

/** Warna dominan dari cover (dipakai untuk latar mini player / pemutar / halaman detail). */
@Composable
fun rememberDominantColor(url: String?, fallback: Color = AlterColors.Surface2): State<Color> {
    val state =
        produceState(initialValue = fallback, key1 = url) {
            if (url == null) {
                value = fallback
                return@produceState
            }
            val cached = colorCache[url]
            if (cached != null) {
                value = Color(cached)
                return@produceState
            }
            val computed =
                withContext(Dispatchers.IO) {
                    val bitmap = loadSmallBitmap(url) ?: return@withContext null
                    extractColor(bitmap)
                }
            if (computed != null) {
                colorCache[url] = computed
                value = Color(computed)
            }
        }
    return animateColorAsState(state.value, label = "dominant")
}

/** Rata-rata warna berbobot (lebih menyukai warna jenuh & terang), lalu digelapkan agar teks putih tetap terbaca. */
private fun extractColor(src: Bitmap): Int? {
    val small = Bitmap.createScaledBitmap(src, 24, 24, true)
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var wSum = 0.0
    val hsv = FloatArray(3)
    for (y in 0 until small.height) {
        for (x in 0 until small.width) {
            val p = small.getPixel(x, y)
            android.graphics.Color.colorToHSV(p, hsv)
            val w = 0.15 + hsv[1] * hsv[2]
            r += android.graphics.Color.red(p) * w
            g += android.graphics.Color.green(p) * w
            b += android.graphics.Color.blue(p) * w
            wSum += w
        }
    }
    if (wSum <= 0.0) return null
    val avg = android.graphics.Color.rgb((r / wSum).toInt(), (g / wSum).toInt(), (b / wSum).toInt())
    android.graphics.Color.colorToHSV(avg, hsv)
    hsv[1] = (hsv[1] * 1.1f).coerceIn(0f, 0.9f)
    hsv[2] = hsv[2].coerceIn(0.28f, 0.58f)
    return android.graphics.Color.HSVToColor(hsv)
}

// ------------------------------------------------------------------ kontrol

@Composable
fun IconBtnSolid(
    @DrawableRes id: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = Color.Black.copy(alpha = 0.45f),
    tint: Color = Color.White,
) {
    Box(
        modifier.size(38.dp).clip(CircleShape).background(background).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Ic(id, tint = tint, size = 22.dp)
    }
}

@Composable
fun AlterChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) AlterColors.Red else AlterColors.Surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, style = T.body.copy(fontWeight = FontWeight.SemiBold), color = if (selected) AlterColors.OnAccent else Color.White, maxLines = 1)
    }
}

@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    container: Color = AlterColors.Red,
    // Unspecified = otomatis: di atas warna aksen memakai OnAccent (putih / gelap sesuai gaya), selain itu putih
    content: Color = Color.Unspecified,
    @DrawableRes icon: Int? = null,
) {
    val content = if (content != Color.Unspecified) content else if (container == AlterColors.Red) AlterColors.OnAccent else Color.White
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Ic(icon, tint = content, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = T.button, color = content, maxLines = 1)
    }
}

@Composable
fun AlterSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val bg by animateColorAsState(if (checked) AlterColors.Red else AlterColors.Surface3, label = "switchBg")
    val pos by animateDpAsState(if (checked) 22.dp else 2.dp, label = "switchPos")
    Box(
        Modifier
            .size(width = 48.dp, height = 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable { onCheckedChange(!checked) },
    ) {
        Box(Modifier.offset(x = pos, y = 2.dp).size(24.dp).clip(CircleShape).background(Color.White))
    }
}

/** Seek bar tipis ala Spotify. [value] 0..1. */
@Composable
fun SeekBar(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.25f),
    trackHeight: Dp = 4.dp,
    thumbRadius: Dp = 6.dp,
    enabled: Boolean = true,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragging by remember { mutableStateOf(false) }
    val pad = with(LocalDensity.current) { thumbRadius.toPx() }
    val currentOnChange by rememberUpdatedState(onValueChange)
    val currentOnFinish by rememberUpdatedState(onValueChangeFinished)

    fun toValue(x: Float): Float = ((x - pad) / (widthPx - 2f * pad).coerceAtLeast(1f)).coerceIn(0f, 1f)

    Box(
        modifier
            .fillMaxWidth()
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    currentOnChange(toValue(offset.x))
                    currentOnFinish()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { start ->
                        dragging = true
                        currentOnChange(toValue(start.x))
                    },
                    onDragEnd = {
                        dragging = false
                        currentOnFinish()
                    },
                    onDragCancel = {
                        dragging = false
                        currentOnFinish()
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        currentOnChange(toValue(change.position.x))
                    },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val h = trackHeight.toPx()
            val cy = size.height / 2f
            val v = value.coerceIn(0f, 1f)
            val x0 = pad
            val span = (size.width - 2f * pad).coerceAtLeast(1f)
            drawRoundRect(trackColor, Offset(x0, cy - h / 2f), Size(span, h), CornerRadius(h / 2f))
            drawRoundRect(activeColor, Offset(x0, cy - h / 2f), Size(span * v, h), CornerRadius(h / 2f))
            val r = pad * (if (dragging) 1.3f else 1f)
            drawCircle(activeColor, radius = if (enabled) r else 0f, center = Offset(x0 + span * v, cy))
        }
    }
}

// ------------------------------------------------------------------ teks & status

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = T.section, modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp))
}

@Composable
fun LoadingBox(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = AlterColors.Red, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
    }
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp), contentAlignment = Alignment.Center) {
        Text(text, style = T.body, color = AlterColors.Sub, textAlign = TextAlign.Center)
    }
}

@Composable
fun ErrorBox(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(message, style = T.body, color = AlterColors.Sub, textAlign = TextAlign.Center)
        PillButton("Coba lagi", onRetry, container = AlterColors.Surface3)
    }
}

// ------------------------------------------------------------------ baris daftar

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCurrent: Boolean? = null,
    playlistId: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val ui = LocalUi.current
    val downloaded = LocalDownloadedIds.current.contains(song.id)
    // Tanpa isCurrent eksplisit, baris menandai dirinya sendiri kalau lagunya yang sedang dimuat di pemutar.
    val nowPlayingId = LocalNowPlayingId.current
    val soundOn = LocalIsPlaying.current
    val current = isCurrent ?: (nowPlayingId == song.id)
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = { ui.openMenu(song, playlistId) })
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(song.thumbnail, Modifier.size(50.dp), RoundedCornerShape(5.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current) {
                    PlayingBars(color = AlterColors.Red, animate = soundOn)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    song.title,
                    style = T.title,
                    color = if (current) AlterColors.Red else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (downloaded) {
                    Ic(R.drawable.ic_downloaded, tint = AlterColors.Red, size = 14.dp)
                    Spacer(Modifier.width(5.dp))
                } else if (song.isLocal) {
                    Ic(R.drawable.ic_phone, tint = AlterColors.Sub, size = 13.dp)
                    Spacer(Modifier.width(5.dp))
                }
                SongTags(song)
                Text(
                    song.artist,
                    style = T.small,
                    color = AlterColors.Sub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else {
            IconBtn(R.drawable.ic_more_vert, { ui.openMenu(song, playlistId) }, tint = AlterColors.Sub, size = 22.dp)
        }
    }
}

/** Baris hasil pencarian: lagu, artis, album, playlist, atau video. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EntryRow(entry: Entry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ui = LocalUi.current
    val song = entry.toSong()
    val nowPlayingId = LocalNowPlayingId.current
    val soundOn = LocalIsPlaying.current
    val current = song != null && nowPlayingId == song.id
    val shape = if (entry.kind == EntryKind.ARTIST) CircleShape else RoundedCornerShape(5.dp)
    Row(
        modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = { song?.let { ui.openMenu(it) } })
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(entry.thumbnail, Modifier.size(54.dp), shape)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (current) {
                    PlayingBars(color = AlterColors.Red, animate = soundOn)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    entry.title,
                    style = T.title,
                    color = if (current) AlterColors.Red else Color.Unspecified,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val sub =
                when (entry.kind) {
                    EntryKind.ARTIST -> "Artis"
                    else -> entry.subtitle
                }
            if (sub.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song != null) SongTags(song)
                    Text(sub, style = T.small, color = AlterColors.Sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (song != null) {
            IconBtn(R.drawable.ic_more_vert, { ui.openMenu(song) }, tint = AlterColors.Sub, size = 22.dp)
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}

/** Penanda kecil "SC" untuk lagu dari SoundCloud di daftar lagu dan hasil pencarian. */
@Composable
fun SoundCloudBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.clip(RoundedCornerShape(3.dp)).background(Color(0xFFFF5500)).padding(horizontal = 4.dp, vertical = 1.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("SC", style = T.tiny.copy(fontSize = 9.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Color.White)
    }
}

/** Penanda \"E\" (eksplisit) ala Spotify: kotak abu-abu kecil berhuruf E, tampil sebelum nama artis. */
@Composable
fun ExplicitBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(14.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFB3B3B3)),
        contentAlignment = Alignment.Center,
    ) {
        Text("E", style = T.tiny.copy(fontSize = 9.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = Color(0xFF121212))
    }
}

/** Penanda di depan nama artis: SC (lagu SoundCloud) lalu E (eksplisit). Dipakai di dalam Row. */
@Composable
fun SongTags(song: Song, gap: Dp = 5.dp) {
    if (song.isSoundCloud) {
        SoundCloudBadge()
        Spacer(Modifier.width(gap))
    }
    if (song.explicit) {
        ExplicitBadge()
        Spacer(Modifier.width(gap))
    }
}

fun android.content.Context.toast(message: String) {
    android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show()
}

/** Klik tanpa efek riak (untuk scrim dialog dan area yang tidak boleh "tembus"). */
fun Modifier.noRippleClickable(onClick: () -> Unit): Modifier =
    composed {
        clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
    }

/** Kumpulan id lagu yang sudah diunduh; disediakan sekali di Root supaya baris lagu tidak perlu memantau seluruh pustaka. */
val LocalDownloadedIds = androidx.compose.runtime.compositionLocalOf<Set<String>> { emptySet() }

/** Id lagu yang sedang dimuat di pemutar (null kalau belum ada); disediakan sekali di Root supaya semua baris daftar bisa menandai lagu yang sedang diputar. */
val LocalNowPlayingId = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Apakah suara sedang berjalan (false = dijeda): batang equalizer penanda hanya bergerak saat true. */
val LocalIsPlaying = androidx.compose.runtime.compositionLocalOf { false }
