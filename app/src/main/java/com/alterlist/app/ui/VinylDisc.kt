package com.alterlist.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.alterlist.app.data.LocalArt
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

// sudut jarum dari posisi tegak ke bawah: alur terluar (awal lagu) .. alur terdalam (akhir lagu)
private const val ARM_START = 2.6f
private const val ARM_END = 23.8f
private const val ARM_LENGTH = 0.605f

/**
 * Piringan hitam dengan sampul di tengah. Bila [onSeek] diisi, jarum berjalan dari alur luar ke dalam mengikuti lagu
 * dan lengannya bisa digeser untuk melompat ke bagian lain, seperti pemutar vinyl asli.
 */
@Composable
fun VinylDisc(
    thumbnail: String?,
    playing: Boolean,
    modifier: Modifier = Modifier,
    progress: Float? = null,
    durationMs: Long = 0L,
    onSeek: ((Float) -> Unit)? = null,
    // busur waktu di bagian bawah piringan
    showArc: Boolean = false,
) {
    var rot by rememberSaveable { mutableFloatStateOf(0f) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            rot = (rot + (now - last) / 1_000_000_000f * 40f) % 360f
            last = now
        }
    }

    val seekable = onSeek != null && progress != null && durationMs > 0L
    var scrub by remember { mutableStateOf<Float?>(null) }
    // setelah dilepas, tahan posisi sebentar sampai pemutar melaporkan posisi baru
    var held by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(held) {
        if (held != null) {
            delay(700)
            held = null
        }
    }
    val shown = scrub ?: held ?: progress ?: 0f
    val target = if (seekable) ARM_START + (ARM_END - ARM_START) * shown else if (playing) 14f else -4f
    val angle = animateFloatAsState(target, if (scrub != null) snap() else tween(700), label = "vinylArm")
    val shownNow by rememberUpdatedState(shown)
    val seek by rememberUpdatedState(onSeek)
    val measurer = rememberTextMeasurer()
    val timeStyle = T.tiny.copy(fontSize = 9.sp, color = Color.White)

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        val disc = side * 0.88f
        val armDrag =
            if (!seekable) {
                Modifier
            } else {
                Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val s = size.width.toFloat()
                        val pivot = Offset(s * 0.92f, s * 0.09f)
                        val rad = Math.toRadians(angle.value.toDouble())
                        val tip = Offset(pivot.x - s * ARM_LENGTH * sin(rad).toFloat(), pivot.y + s * ARM_LENGTH * cos(rad).toFloat())
                        if (distanceToSegment(down.position, pivot + (tip - pivot) * 0.45f, tip) > s * 0.1f) return@awaitEachGesture
                        down.consume()
                        fun degrees(p: Offset) = Math.toDegrees(atan2((pivot.x - p.x).toDouble(), (p.y - pivot.y).toDouble())).toFloat()
                        val base = shownNow
                        val from = degrees(down.position)
                        var value = base
                        scrub = base
                        val released =
                            drag(down.id) { change ->
                                value = (base + (degrees(change.position) - from) / (ARM_END - ARM_START)).coerceIn(0f, 1f)
                                scrub = value
                                change.consume()
                            }
                        if (released && abs(value - base) > 0.005f) {
                            held = value
                            seek?.invoke(value)
                        }
                        scrub = null
                    }
                }
            }
        // semua posisi dihitung dari satu kotak persegi supaya piringan, kilau, dan jarum selalu sejajar
        Box(Modifier.size(side).then(armDrag)) {
            // piringan (berputar): pusat di (0,50 ; 0,52) kotak
            Box(
                Modifier.offset(x = side * 0.06f, y = side * 0.08f).size(disc).graphicsLayer { rotationZ = rot },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(Color(0xFF0E0E11), r)
                    for (i in 0 until 12) {
                        drawCircle(
                            Color.White.copy(alpha = if (i % 2 == 0) 0.06f else 0.03f),
                            r * (0.50f + i * 0.040f),
                            style = Stroke(width = 0.8.dp.toPx()),
                        )
                    }
                    drawCircle(Color.White.copy(alpha = 0.12f), r, style = Stroke(width = 1.dp.toPx()))
                }
                HiResCover(thumbnail, Modifier.size(disc * 0.46f))
                // cincin tipis menutup tepi sampul supaya tidak bergerigi saat berputar
                Canvas(Modifier.size(disc * 0.46f)) {
                    drawCircle(Color(0xFF0E0E11), size.minDimension / 2f, style = Stroke(width = 2.5.dp.toPx()))
                }
                Canvas(Modifier.size(disc * 0.045f)) { drawCircle(Color(0xFF0E0E11)) }
            }
            // kilau cahaya (diam), busur waktu, dan lengan jarum
            Canvas(Modifier.fillMaxSize()) {
                val s = size.minDimension
                val c = Offset(s * 0.50f, s * 0.52f)
                val r = s * 0.44f
                drawCircle(
                    Brush.sweepGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.10f), Color.Transparent, Color.Transparent, Color.White.copy(alpha = 0.08f), Color.Transparent),
                        center = c,
                    ),
                    r,
                    c,
                )
                if (showArc && progress != null) {
                    val ar = s * 0.27f
                    val box = Offset(c.x - ar, c.y - ar)
                    val arcSize = Size(ar * 2f, ar * 2f)
                    val line = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.25f), 62f, 56f, false, box, arcSize, style = line)
                    drawArc(Color.White, 118f, -56f * shown.coerceIn(0f, 1f), false, box, arcSize, style = line)
                    fun label(text: String, degrees: Float) {
                        val a = Math.toRadians(degrees.toDouble())
                        val layout = measurer.measure(text, timeStyle)
                        drawText(
                            layout,
                            topLeft = Offset(c.x + ar * cos(a).toFloat() - layout.size.width / 2f, c.y + ar * sin(a).toFloat() - layout.size.height / 2f),
                        )
                    }
                    label(formatTime((shown * durationMs).toLong()), 133f)
                    label(formatTime(durationMs), 47f)
                }
                // lengan jarum: berpangkal di kanan atas, di luar piringan
                val pivot = Offset(s * 0.92f, s * 0.09f)
                val tipY = pivot.y + s * ARM_LENGTH
                rotate(angle.value, pivot = pivot) {
                    drawLine(Color(0xFFCFCFD6), pivot, Offset(pivot.x, tipY - s * 0.07f), strokeWidth = s * 0.018f, cap = StrokeCap.Round)
                    drawRoundRect(
                        Color(0xFFE9E9EE),
                        topLeft = Offset(pivot.x - s * 0.027f, tipY - s * 0.095f),
                        size = Size(s * 0.054f, s * 0.095f),
                        cornerRadius = CornerRadius(s * 0.014f),
                    )
                }
                drawCircle(Color(0xFF2A2A30), s * 0.05f, pivot)
                drawCircle(Color(0xFFCFCFD6), s * 0.021f, pivot)
                // saat jarum digeser, tampilkan waktu tujuan di sebelahnya
                if (scrub != null) {
                    val rad = Math.toRadians(angle.value.toDouble())
                    val tip = Offset(pivot.x - s * ARM_LENGTH * sin(rad).toFloat(), pivot.y + s * ARM_LENGTH * cos(rad).toFloat())
                    val layout = measurer.measure(formatTime((shown * durationMs).toLong()), timeStyle.copy(fontSize = 14.sp))
                    val at = Offset(tip.x - layout.size.width - 26.dp.toPx(), tip.y - layout.size.height - 10.dp.toPx())
                    drawRoundRect(
                        Color.Black.copy(alpha = 0.75f),
                        topLeft = at - Offset(8.dp.toPx(), 4.dp.toPx()),
                        size = Size(layout.size.width + 16.dp.toPx(), layout.size.height + 8.dp.toPx()),
                        cornerRadius = CornerRadius(8.dp.toPx()),
                    )
                    drawText(layout, topLeft = at)
                }
            }
        }
    }
}

/** Sampul tajam untuk tengah piringan: versi resolusi besar ditumpuk di atas versi biasa (cadangan bila gagal). */
@Composable
private fun HiResCover(url: String?, modifier: Modifier) {
    Box(modifier.clip(CircleShape)) {
        Artwork(url, Modifier.fillMaxSize(), CircleShape, px = 512)
        if (url != null && !LocalArt.isLocalArt(url)) {
            val context = LocalPlatformContext.current
            var failed by remember(url) { mutableStateOf(false) }
            if (!failed) {
                val request =
                    remember(url) {
                        ImageRequest.Builder(context).data(hiResArt(url)).memoryCacheKey("vinyl:$url").size(800, 800).build()
                    }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize(),
                    onState = { if (it is AsyncImagePainter.State.Error) failed = true },
                )
            }
        }
    }
}

/** Ukuran bawaan sampul YouTube/SoundCloud sering hanya 100-400 px sehingga tampak pecah: minta versi besarnya. */
private fun hiResArt(url: String): String =
    when {
        "sndcdn.com" in url -> url.replace(Regex("-(large|t300x300|badge|small|crop)\\."), "-t500x500.")
        "i.ytimg.com" in url -> url.replace(Regex("/(default|mqdefault|hqdefault|sddefault)\\.(jpg|webp).*$"), "/maxresdefault.$2")
        else -> url.replace(Regex("=w\\d+-h\\d+"), "=w1000-h1000").replace(Regex("=s\\d+(?=-|$)"), "=s1000")
    }

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val d = b - a
    val len = d.x * d.x + d.y * d.y
    val t = if (len == 0f) 0f else (((p.x - a.x) * d.x + (p.y - a.y) * d.y) / len).coerceIn(0f, 1f)
    return (p - (a + d * t)).getDistance()
}
