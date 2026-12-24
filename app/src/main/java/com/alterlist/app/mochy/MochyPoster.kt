// Disalin dari Mochy Music (github, berkas: ui/player/styles/AlternatePlayerStyles.kt (PosterText, CreditLine, CircleCover)). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.mochy

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import com.alterlist.app.AlterApp
import com.alterlist.app.data.Lyrics
import com.alterlist.app.data.Song
import com.alterlist.app.ui.Artwork
import com.alterlist.app.ui.rememberDominantColor
import com.alterlist.app.ui.rememberSmoothPosition
import kotlinx.coroutines.flow.collectLatest

// ===== Asli dari Mochy: kata-kata poster, baris kredit, dan lingkaran sampul =====

// the poster's words and credits, with lyrics they're performed big and the title sits small under them, without lyrics the title is the big words, and the big title slides down and shrinks into its small place when lyrics are found
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.PosterText(
    lines: List<LyricsEntry>,
    position: LivePosition,
    track: StyleTrack,
    tones: StyleTones,
    r: Responsive,
    baseSize: TextUnit,
    gap: Dp,
    /** how far the words are pushed aside (px), read as they're drawn */
    push: () -> Offset = { Offset.Zero },
) {
    val hasLyrics = lines.isNotEmpty()
    val found = remember { androidx.compose.animation.core.Animatable(if (hasLyrics) 1f else 0f) }
    androidx.compose.runtime.LaunchedEffect(hasLyrics) {
        found.animateTo(
            if (hasLyrics) 1f else 0f,
            androidx.compose.animation.core.tween(820, easing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.1f, 1f)),
        )
    }
    val titleShown by remember { androidx.compose.runtime.derivedStateOf { found.value < 0.999f } }
    // the column, the big title and the small title, where the slide runs from and to, measured against the column so a turned poster slides along its own axes
    val places = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(3) }
    val smallTitle = r.sp(0.05f, 17f, 22f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .graphicsLayer {
                val o = push()
                translationX = o.x
                translationY = o.y
            }
            .onPlaced { places[0] = it },
    ) {
        if (hasLyrics) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val f = found.value
                        if (f < 0.999f) alpha = ((f - 0.25f) / 0.75f).coerceIn(0f, 1f)
                    },
            ) {
                ExpressiveLyrics(
                    lines = lines,
                    position = position, // [Mivio] selisih lirik sudah ditambahkan oleh pemanggil (pengaturan Offset lirik Mivio)
                    color = tones.ink,
                    baseSize = baseSize,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (titleShown) {
            Box(
                modifier = Modifier
                    .onPlaced { places[1] = it }
                    .graphicsLayer {
                        val f = found.value
                        val column = places[0]
                        val from = places[1]
                        val to = places[2]
                        if (f > 0.0005f && column != null && from != null && to != null &&
                            column.isAttached && from.isAttached && to.isAttached
                        ) {
                            val a = column.localPositionOf(from, Offset.Zero)
                            val b = column.localPositionOf(to, Offset.Zero)
                            translationX = (b.x - a.x) * f
                            translationY = (b.y - a.y) * f
                        }
                        val s = 1f + (smallTitle.value / baseSize.value - 1f) * f
                        scaleX = s
                        scaleY = s
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                        // it becomes the small title in the last part of the slide
                        alpha = 1f - ((f - 0.6f) / 0.35f).coerceIn(0f, 1f)
                    },
            ) {
                ExpressiveTitle(text = track.title, baseSize = baseSize, color = tones.ink)
            }
        }
    }
    Spacer(Modifier.height(gap))
    if (track.artist.isNotBlank()) {
        CreditLine(track.artist, color = tones.inkSoft, style = posterType(r.sp(0.034f, 12f, 15f), FontWeight.SemiBold))
    }
    Spacer(Modifier.height(3.dp))
    CreditLine(
        track.title,
        color = tones.inkSoft,
        style = posterType(smallTitle, FontWeight.Bold),
        modifier = Modifier
            .onPlaced { places[2] = it }
            .graphicsLayer { alpha = ((found.value - 0.6f) / 0.4f).coerceIn(0f, 1f) },
    )
}

// one line of the poster's credits, too long for the line it scrolls by every few seconds and fades where it's cut, and a right to left name starts at its right edge and scrolls the other way
@Composable
private fun CreditLine(text: String, color: Color, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    val rtl = remember(text) { isRtlText(text) }
    // the marquee lays the text out at its full width, so this says whether it's cut
    var fullWidth by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (rtl) androidx.compose.ui.unit.LayoutDirection.Rtl else androidx.compose.ui.unit.LayoutDirection.Ltr,
    ) {
        Text(
            text = text,
            color = color,
            style = style,
            maxLines = 1,
            softWrap = false,
            onTextLayout = { fullWidth = it.size.width },
            modifier = modifier
                .graphicsLayer {
                    // only a cut line needs its own layer for the fade
                    compositingStrategy = if (fullWidth > size.width + 0.5f) {
                        androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    } else {
                        androidx.compose.ui.graphics.CompositingStrategy.Auto
                    }
                }
                .drawWithCache {
                    val fade = if (rtl) {
                        Brush.horizontalGradient(0f to Color.Transparent, 0.18f to Color.Black)
                    } else {
                        Brush.horizontalGradient(0.82f to Color.Black, 1f to Color.Transparent)
                    }
                    onDrawWithContent {
                        drawContent()
                        if (fullWidth > size.width + 0.5f) {
                            drawRect(brush = fade, blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                        }
                    }
                }
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 2500,
                    repeatDelayMillis = 2500,
                    velocity = 26.dp,
                ),
        )
    }
}


// the url cropped into a circle around the centre, both in multiples of the unit, with a soft shadow and a shaded rim so the disc reads as lifted off the page
@Composable
private fun CircleCover(
    url: String?,
    center: Offset,
    radius: Float,
    unit: Dp,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    val unitPx = with(density) { unit.toPx() }
    val c = Offset(center.x * unitPx, center.y * unitPx)
    val r = radius * unitPx
    val shape = remember(c, r) {
        GenericShape { _, _ -> addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r)) }
    }
    Box(
        modifier = modifier.drawBehind {
            if (r <= 0f) return@drawBehind
            drawCircle(
                brush = Brush.radialGradient(
                    0.9f to Color.Black.copy(alpha = 0.22f),
                    1f to Color.Transparent,
                    center = c + Offset(0f, 10.dp.toPx()),
                    radius = r * 1.06f,
                ),
                radius = r * 1.06f,
                center = c + Offset(0f, 10.dp.toPx()),
            )
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(Color.White.copy(alpha = 0.06f))
                .drawWithContent {
                    drawContent()
                    if (r <= 0f) return@drawWithContent
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.82f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.28f),
                            center = c,
                            radius = r,
                        ),
                        radius = r,
                        center = c,
                    )
                },
        ) {
            // [Mivio] tanpa carousel lagu Mochy (SongCarousel): sampul lagu yang diputar saja. Artwork Mivio menangani sampul lokal dan online.
            Artwork(url, Modifier.fillMaxSize(), androidx.compose.ui.graphics.RectangleShape, px = 1000)
        }
    }
}


// ===== [Mivio] sambungan ke pemutar Mivio (bukan kode Mochy) =====

/** Bingkai panel poster di layar (px dari tepi atas layar): dibagi antara lingkaran sampul (latar) dan panel kata, supaya muat di atas kontrol Mivio. */
@Stable
class MochyPosterFrame {
    var topPx by androidx.compose.runtime.mutableFloatStateOf(0f)
    var bottomPx by androidx.compose.runtime.mutableFloatStateOf(0f)
}

// Lebar poster: lingkaran tidak boleh terlalu besar; sisakan sekitar 235dp di bawahnya untuk lirik dan kredit (tinggi lingkaran = 1.24 x lebar).
// Sebelumnya memakai aturan "tablet" Mochy (h * 0.48) yang membuat lingkaran terlalu kecil dan ruang di bawahnya kosong.
@Composable
private fun posterUnit(w: Dp, frame: MochyPosterFrame): Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    if (frame.bottomPx <= 0f) return w
    val bottom = with(density) { frame.bottomPx.toDp() }
    return minOf(w, ((bottom - 235.dp) / 1.24f).coerceAtLeast(150.dp))
}

/** Lingkaran sampul besar dari pojok kiri atas, persis angka PosterPlayerStyle Mochy (potret): pusat (0.13, 0.06), jari-jari 1.14. */
@Composable
fun MochyPosterBackdrop(url: String?, frame: MochyPosterFrame, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val posterW = posterUnit(maxWidth, frame)
        CircleCover(
            url = url,
            center = Offset(0.13f, 0.06f),
            radius = 1.14f,
            unit = posterW,
            modifier = Modifier.fillMaxWidth().height(posterW * 1.22f),
        )
    }
}

/** Kata-kata poster: lirik besar bertipografi poster, judul dan artis kecil di bawahnya (PosterText Mochy, angka potret asli). */
@Composable
fun MochyPosterWords(
    song: Song,
    positionMs: Long,
    isPlaying: Boolean,
    frame: MochyPosterFrame,
    modifier: Modifier = Modifier,
    // tombol di pojok kanan bawah panel (mis. suka); kredit tidak berjalan di bawahnya
    trailing: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    val app = AlterApp.instance
    val settings by app.settings.state.collectAsState()
    val seed by rememberDominantColor(song.thumbnail, Color(0xFF3A1214))
    val tones = rememberMochyTones(seed)
    val r = rememberResponsive()
    val track = remember(song.id, song.title, song.artist) { StyleTrack(song.title, song.artist, song.album.orEmpty(), song.thumbnail) }
    val lyrics by produceState<Lyrics?>(null, song.id) {
        value = null
        value = runCatching { app.lyrics.get(song) }.getOrNull()
    }
    val lines = remember(lyrics) { mochyEntries(lyrics) }
    val smooth = rememberSmoothPosition(positionMs, isPlaying)
    val offsetMs = settings.lyricOffsetMs
    val position = remember(smooth, offsetMs) { LivePosition(read = { smooth.value + offsetMs }, tick = { smooth.value }) }
    val density = androidx.compose.ui.platform.LocalDensity.current

    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val top = it.positionInRoot().y
                val bottom = top + it.size.height
                if (kotlin.math.abs(frame.topPx - top) > 1f) frame.topPx = top
                if (kotlin.math.abs(frame.bottomPx - bottom) > 1f) frame.bottomPx = bottom
            }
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
            },
    ) {
        val posterW = posterUnit(maxWidth, frame)
        val paneTop = with(density) { frame.topPx.toDp() }
        // as in Mochy: the words start under the circle
        val top = (posterW * 1.24f - paneTop).coerceIn(0.dp, maxHeight * 0.6f)
        Box(Modifier.fillMaxSize().padding(top = top, start = 28.dp, end = 16.dp, bottom = 8.dp)) {
            Column(Modifier.fillMaxSize().padding(end = 52.dp)) {
                PosterText(
                    lines, position, track, tones, r, baseSize = r.sp(0.12f, 34f, 56f), gap = 12.dp,
                )
            }
            trailing()
        }
    }
}

// Warna poster dari warna dominan sampul, rumus rememberStyleTones Mochy (di Mochy seed-nya LocalArtworkColor).
@Composable
private fun rememberMochyTones(seed: Color): StyleTones =
    remember(seed) {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(seed.toArgb(), hsl)
        val saturation = (hsl[1] * 0.42f).coerceIn(0.06f, 0.24f)
        fun tone(lightness: Float) = Color(ColorUtils.HSLToColor(floatArrayOf(hsl[0], saturation, lightness)))
        StyleTones(
            played = tone(0.45f),
            remaining = tone(0.30f),
            ink = Color(0xFFF1ECEC),
            inkSoft = Color(0xFFF1ECEC).copy(alpha = 0.62f),
            chip = Color.White.copy(alpha = 0.22f),
        )
    }

// Lirik Mivio (LyricLine/LyricWord, ms) ke LyricsEntry Mochy (WordTimestamp dalam detik). Hanya lirik bertanda waktu: gaya ini membawakan baris sesuai waktu.
private fun mochyEntries(l: Lyrics?): List<LyricsEntry> {
    if (l == null || !l.synced) return emptyList()
    val lines = l.lines
    return lines.mapIndexedNotNull { i, line ->
        if (line.text.isBlank()) return@mapIndexedNotNull null
        val nextLineMs = lines.getOrNull(i + 1)?.timeMs
        val words = line.words?.takeIf { it.isNotEmpty() }?.let { ws ->
            ws.mapIndexed { j, w ->
                val endMs = when {
                    w.endMs > w.startMs -> w.endMs
                    j + 1 < ws.size -> ws[j + 1].startMs
                    nextLineMs != null -> nextLineMs
                    else -> w.startMs + 600L
                }
                WordTimestamp(w.text, w.startMs / 1000.0, endMs / 1000.0)
            }
        }
        LyricsEntry(time = line.timeMs, text = line.text.trim(), words = words)
    }
}
