// Source kartu 3D dikirim pengguna (MivioCard.kt). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.card

import android.graphics.Paint
import android.graphics.Typeface
import android.hardware.*
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.alterlist.app.R
import com.alterlist.app.ui.Figtree // [Mivio] huruf aplikasi
import kotlin.math.*

private const val RAD = (PI / 180).toFloat()

private class Motion {
    var rx = 0f; var ry = 0f; var vx = 0f; var vy = 0f
    var gx = 0f; var gy = 0f; var flip = 0f
    var held = false; var hx = 0f; var hy = 0f
    fun step(s: Float) {
        val tx = if (held) hx else gx
        val ty = (if (held) hy else gy) + flip
        val d = 0.76f.pow(s)
        vx = (vx + (tx - rx) * .09f * s) * d
        vy = (vy + (ty - ry) * .09f * s) * d
        rx += vx * s; ry += vy * s
    }
}

/** Hanya kartu + background. Data diisi oleh aplikasi. */
@Composable
fun MivioCardScreen(
    avatar: @Composable (Modifier) -> Unit, name: String, date: String, userId: String,
    modifier: Modifier = Modifier
) {
    val m = remember { Motion() }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var first = 0L
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { now ->
            if (first == 0L) { first = now; last = now }
            m.step(min((now - last) / 16_670_000f, 3f))
            last = now
            time = (now - first) / 1e9f
        }
    }
    Gyro(m)
    BoxWithConstraints(modifier.fillMaxSize(), Alignment.Center) {
        val scale = minOf(maxWidth.value * .86f / 340f, maxHeight.value * .6f / 181f, 1.4f)
        Background { time }
        Card3D(m, { time }, scale, avatar, name, date, userId)
    }
}

/** Gyro aktif otomatis, tanpa tombol. */
@Composable
private fun Gyro(m: Motion) {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        var base: Pair<Float, Float>? = null
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val r = FloatArray(9); val o = FloatArray(3)
                SensorManager.getRotationMatrixFromVector(r, e.values)
                SensorManager.getOrientation(r, o)
                val p = -o[1] / RAD; val q = o[2] / RAD
                val b = base?.takeIf { abs(p - it.first) < 90 && abs(q - it.second) < 90 }
                    ?: (p to q).also { base = it }
                m.gx = ((b.first - p) * .7f).coerceIn(-22f, 22f)
                m.gy = ((q - b.second) * .7f).coerceIn(-28f, 28f)
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)?.let {
            sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME)
        }
        onDispose { sm.unregisterListener(listener) }
    }
}

@Composable
private fun Background(time: () -> Float) {
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Canvas(Modifier.fillMaxSize().background(Color(0xFF0B0B0B)).clipToBounds()) {
        val t = time(); val w = size.width; val h = size.height; val dp = density
        drawIntoCanvas { c ->
            val n = c.nativeCanvas
            // teks MIVIO di kanan, mengalir ke bawah
            val fs = min(w * .5f, 240 * dp)
            paint.textSize = fs
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textAlign = Paint.Align.LEFT
            paint.color = android.graphics.Color.argb(14, 255, 255, 255)
            val step = paint.measureText("MIVIO") + fs * .3f
            var x = step - (t * 28 * dp) % step
            n.save(); n.rotate(-90f)
            while (x > -h - step) { n.drawText("MIVIO", x, w - fs * .02f, paint); x -= step }
            n.restore()
            // not musik melayang
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.DEFAULT
            for (i in 0 until 14) {
                val r = (i * .618f) % 1f
                val q = (i * .137f + t * (.025f + r * .02f)) % 1f
                val px = w * ((i * .381f) % 1f) + sin(t * .8f + i) * 18 * dp
                paint.textSize = (16 + r * 18) * dp
                paint.color = android.graphics.Color.argb((76 * sin(PI.toFloat() * q)).toInt().coerceIn(0, 255), 255, 255, 255)
                n.drawText(if (i % 2 == 1) "\u266A" else "\u266B", px, h * (1.05f - q * 1.1f), paint)
            }
        }
        // equalizer
        val bw = w / 32
        for (i in 0 until 32) {
            val bh = 10 * dp + abs(sin(t * 2.1f + i * .55f) * sin(t * 1.3f + i * .21f)) * h * .11f
            drawRect(Color.White.copy(.1f), Offset(i * bw + 2 * dp, h - bh), Size(bw - 4 * dp, bh))
        }
    }
}

@Composable
private fun Card3D(
    m: Motion, time: () -> Float, scale: Float,
    avatar: @Composable (Modifier) -> Unit, name: String, date: String, userId: String
) {
    val density = LocalDensity.current.density
    val shape = RoundedCornerShape(26.dp)
    fun rear() = cos(m.ry * RAD) < 0
    fun Modifier.tilt(depth: Float) = graphicsLayer {
        time()
        rotationX = m.rx
        rotationY = if (rear()) m.ry + 180 else m.ry
        cameraDistance = 12.5f * density
        scaleX = scale; scaleY = scale
        translationX = -sin(m.ry * RAD) * depth * density
        translationY = sin(m.rx * RAD) * depth * density
    }
    Box(
        Modifier.requiredSize(340.dp, 181.dp)
            .pointerInput(Unit) { detectTapGestures { m.flip += 180 } }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { m.hx = m.rx; m.hy = m.ry - m.flip; m.held = true },
                    onDragEnd = { m.held = false },
                    onDragCancel = { m.held = false }
                ) { _, d ->
                    m.hx = (m.hx - d.y / density * .4f).coerceIn(-60f, 60f)
                    m.hy += d.x / density * .6f
                }
            }
    ) {
        for (z in 7 downTo 1) Box(Modifier.fillMaxSize().tilt(z * .5f).background(Color(0xFF3A3A3F), shape))
        Box(
            Modifier.fillMaxSize().tilt(0f).clip(shape).background(
                Brush.radialGradient(
                    0f to Color(0xFF2A211E), .48f to Color(0xFF171718), 1f to Color(0xFF121213),
                    center = Offset.Zero, radius = 440 * density
                )
            )
        ) {
            Box(Modifier.fillMaxSize().graphicsLayer { time(); alpha = if (rear()) 0f else 1f }) {
                Orb(time, Modifier.align(Alignment.CenterEnd).width(84.dp).fillMaxHeight())
                Logo(Modifier.offset(20.dp, 16.dp).size(18.dp, 20.dp))
                avatar(Modifier.offset(20.dp, 42.dp)) // [Mivio] foto profil (ProfileAvatar, 85dp, bulat)
                Column(Modifier.offset(122.dp, 54.dp).width(132.dp)) {
                    Text(name, color = Color(0xFFF4F2F0), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, fontFamily = Figtree, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text(date, color = Color(0xFF9A9594), fontSize = 12.sp, fontFamily = Figtree)
                }
                Text("USR  $userId", Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 16.dp), color = Color(0xFF888888), fontSize = 10.sp, fontFamily = Figtree)
            }
            Column(
                Modifier.fillMaxSize().graphicsLayer { time(); alpha = if (rear()) 1f else 0f }.padding(26.dp),
                Arrangement.SpaceBetween
            ) {
                Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontFamily = Figtree)
                Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                    var x = 0f
                    while (x < size.width) {
                        drawRect(Color.LightGray, Offset(x, 0f), Size(2.dp.toPx(), size.height))
                        drawRect(Color.LightGray, Offset(x + 5.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
                        x += 11.dp.toPx()
                    }
                }
                Text(userId, color = Color.White, fontSize = 12.sp, fontFamily = Figtree)
            }
        }
    }
}

/** Logo dengan alas 3D mengikuti bentuknya. */
@Composable
private fun Logo(modifier: Modifier) {
    val logo = painterResource(R.drawable.mivio_logo)
    Box(modifier) {
        for (z in 6 downTo 1) for (a in 0 until 360 step 45) Image(
            logo, null,
            Modifier.fillMaxSize().offset((cos(a * RAD) * 1.5f + z * .25f).dp, (sin(a * RAD) * 1.5f + z * .25f).dp),
            colorFilter = ColorFilter.tint(Color(if (z == 1) 0xFF3A2D27 else 0xFF17110F))
        )
        Image(logo, null, Modifier.fillMaxSize())
    }
}

@Composable
private fun Orb(time: () -> Float, modifier: Modifier) {
    val dots = remember {
        List(420) { i ->
            val y = 1f - 2f * (i + .5f) / 420f
            val q = sqrt(1f - y * y); val a = i * 2.39996f
            Triple(cos(a) * q, y, sin(a) * q)
        }
    }
    Canvas(modifier.clipToBounds()) {
        val t = time(); val dp = density
        val beat = max(0f, sin(t * 6.2f)).pow(8)
        val radius = size.height * .34f
        val cs = cos(t * .6f); val sn = sin(t * .6f)
        for ((px, y, pz) in dots) {
            val x = px * cs + pz * sn
            val depth = (pz * cs - px * sn + 1) / 2
            val wave = sin(y * 7 + t * 5) * sin(px * 5 - t * 3.3f)
            val r = radius * (1 + wave * (.1f + beat * .14f) + beat * .05f)
            drawCircle(
                Color.White.copy(alpha = (.15f + depth * .85f).coerceIn(0f, 1f)),
                (.5f + depth * 1.1f + max(0f, wave) * beat) * dp,
                Offset(size.width + x * r, size.height / 2 + y * r)
            )
        }
    }
}

/**
 * [Mivio] Panggung kartu untuk layar Kamu: latar MIVIO bergerak selayar penuh + kartu 3D.
 * [area] = tinggi (px) daerah di atas panel, kartu berada di tengahnya. [fade] = kejelasan kartu (0..1).
 * Memakai Motion, Gyro, Background, dan Card3D di atas tanpa perubahan.
 */
@Composable
fun MivioCardStage(
    avatar: @Composable (Modifier) -> Unit, name: String, date: String, userId: String,
    area: () -> Float, fade: () -> Float,
    modifier: Modifier = Modifier
) {
    val m = remember { Motion() }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var first = 0L
        var last = 0L
        while (true) withInfiniteAnimationFrameNanos { now ->
            if (first == 0L) { first = now; last = now }
            m.step(min((now - last) / 16_670_000f, 3f))
            last = now
            time = (now - first) / 1e9f
        }
    }
    Gyro(m)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = minOf(maxWidth.value * .86f / 340f, 1.4f)
        Background { time }
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, c ->
                    val height = area().roundToInt().coerceIn(0, c.maxHeight)
                    val placeable = measurable.measure(c.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                }
                .graphicsLayer { alpha = fade() },
            Alignment.Center,
        ) {
            Card3D(m, { time }, scale, avatar, name, date, userId)
        }
    }
}
