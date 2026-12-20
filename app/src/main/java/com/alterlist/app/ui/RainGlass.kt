package com.alterlist.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.WindowManager
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Simulasi tetesan hujan di kaca. Tetes kecil menempel; tetes yang menerima air baru (bertabrakan atau digabung)
 * membesar sampai gaya beratnya melawan lekatan kaca, lalu meluncur searah gravitasi sebenarnya (sensor ponsel):
 * tersendat di cacat kaca, sedikit berkelok, menyerap tetes yang disentuh sehingga makin cepat, dan meninggalkan jejak
 * basah serta tetes-tetes kecil sambil menyusut. Setiap tetes memantulkan latar secara terbalik seperti lensa.
 */
class RainGlassSim(private val dp: Float) {
    class Drop(var x: Float, var y: Float, var r: Float) {
        var sliding = false
        var crit = 0f
        var speed = 0f
        var pin = 0f
        var phase = 0f
        var travel = 0f
        var trailAcc = 0f
        var dirX = 0f
        var dirY = 1f
        val tx = FloatArray(TRAIL)
        val ty = FloatArray(TRAIL)
        var tn = 0
    }

    var level = 1
    private var w = 0f
    private var h = 0f
    private val drops = ArrayList<Drop>()
    private val rnd = Random(System.nanoTime())
    private var gx = 0f
    private var gy = 1f
    private var cgx = 0f
    private var cgy = 1f
    private var spawnAcc = 0f
    private var warmed = false
    private val dead = ArrayList<Drop>()

    // ---- gambar
    private var shader: BitmapShader? = null
    private var sceneW = 1
    private val lensPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val lens = Matrix()
    private val unit = Matrix()
    private val rimShader = RadialGradient(0f, 0f, 1f, intArrayOf(0x00000000, 0x00000000, 0x55000000, 0xC8000000.toInt()), floatArrayOf(0f, 0.62f, 0.9f, 1f), Shader.TileMode.CLAMP)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = rimShader }
    private val shadeShader = LinearGradient(0f, -1f, 0f, 1f, intArrayOf(0x3A000000, 0x00000000, 0x34FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = shadeShader }
    private val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x30000000 }
    private val trailEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0x26000000
    }
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val trailMatrix = Matrix()
    private val spritePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val sprite: Bitmap by lazy { makeSprite() }
    private val oval = RectF()
    private val dst = RectF()
    private val path = Path()

    fun setGravity(dx: Float, dy: Float) {
        val l = hypot(dx, dy)
        if (l < 1e-3f) return
        gx = dx / l
        gy = dy / l
    }

    fun setScene(bitmap: Bitmap?) {
        shader = bitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        sceneW = bitmap?.width ?: 1
    }

    fun resize(width: Float, height: Float) {
        if (width <= 0f || height <= 0f) return
        w = width
        h = height
        if (!warmed) {
            warmed = true
            // isi kaca dengan tetes yang sudah "basah" beberapa detik supaya tidak mulai dari kosong
            repeat(160) { update(0.04f) }
        }
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    private fun spawn() {
        val big = rnd.nextFloat() < BIG[level]
        val r = (if (big) lerp(4.2f, 7.4f, rnd.nextFloat()) else lerp(0.9f, 3.1f, rnd.nextFloat().pow(2f))) * dp
        val x = rnd.nextFloat() * w
        val y = rnd.nextFloat() * h
        for (d in drops) {
            if (d.sliding) continue
            val dx = d.x - x
            val dy = d.y - y
            val reach = d.r + r
            if (dx * dx + dy * dy < reach * reach * 0.8f) {
                d.r = sqrt(d.r * d.r + r * r) // air baru jatuh di tetes ini: membesar
                return
            }
        }
        drops.add(Drop(x, y, r).apply { crit = lerp(4.4f, 6.5f, rnd.nextFloat()) * dp })
    }

    fun update(dtRaw: Float) {
        if (w <= 0f) return
        val dt = min(dtRaw, 0.05f)
        val k = 1f - exp(-dt * 5f)
        cgx += (gx - cgx) * k
        cgy += (gy - cgy) * k
        val gl = hypot(cgx, cgy)
        if (gl > 1e-3f) {
            cgx /= gl
            cgy /= gl
        }
        val area = (w / dp) * (h / dp) / 288_000f
        spawnAcc += SPAWN[level] * area * dt
        while (spawnAcc >= 1f) {
            spawnAcc -= 1f
            spawn()
        }
        dead.clear()
        // iterasi dengan indeks karena slide() bisa menambah tetes jejak
        var i = 0
        while (i < drops.size) {
            val d = drops[i]
            if (d.sliding) {
                if (!slide(d, dt)) dead.add(d)
            } else if (d.r >= d.crit) {
                d.sliding = true
                d.pin = rnd.nextFloat() * 0.3f
                d.phase = rnd.nextFloat() * 6.28f
                d.speed = 0f
                d.tn = 0
            }
            i++
        }
        merge()
        if (dead.isNotEmpty()) drops.removeAll(dead.toSet())
        var statics = 0
        for (d in drops) if (!d.sliding) statics++
        var over = statics - CAP[level]
        if (over > 0) {
            val it = drops.iterator()
            while (it.hasNext() && over > 0) {
                if (!it.next().sliding) {
                    it.remove()
                    over--
                }
            }
        }
    }

    private fun slide(d: Drop, dt: Float): Boolean {
        val rdp = d.r / dp
        // kecepatan akhir naik dengan ukuran tetes
        val vt = (6f + 17f * (rdp - 2.6f).coerceAtLeast(0f)) * dp
        var target = vt * (0.55f + 0.45f * (0.5f + 0.5f * sin(d.travel / dp * 0.05f + d.phase)))
        if (d.pin > 0f) {
            d.pin -= dt
            target = 0f
        } else if (rnd.nextFloat() < dt * (0.8f + 1.2f / max(rdp - 2f, 0.6f))) {
            d.pin = lerp(0.06f, 0.45f, rnd.nextFloat()) // tersangkut cacat kaca
        }
        d.speed += (target - d.speed) * (1f - exp(-dt * (if (d.pin > 0f) 16f else 4.5f)))
        val wob = sin(d.travel / dp * 0.07f + d.phase) * 0.16f + sin(d.travel / dp * 0.021f + d.phase * 1.7f) * 0.12f
        var ddx = cgx - cgy * wob
        var ddy = cgy + cgx * wob
        val l = hypot(ddx, ddy)
        ddx /= l
        ddy /= l
        d.dirX += (ddx - d.dirX) * 0.25f
        d.dirY += (ddy - d.dirY) * 0.25f
        val dl = hypot(d.dirX, d.dirY)
        if (dl > 1e-3f) {
            d.dirX /= dl
            d.dirY /= dl
        }
        val step = d.speed * dt
        d.x += d.dirX * step
        d.y += d.dirY * step
        d.travel += step
        d.trailAcc += step
        val every = d.r * 1.7f
        while (d.trailAcc >= every) {
            d.trailAcc -= every
            if (d.tn == TRAIL) {
                System.arraycopy(d.tx, 1, d.tx, 0, TRAIL - 1)
                System.arraycopy(d.ty, 1, d.ty, 0, TRAIL - 1)
                d.tn = TRAIL - 1
            }
            d.tx[d.tn] = d.x
            d.ty[d.tn] = d.y
            d.tn++
            // tetes kecil tertinggal di belakang; tetes utama menyusut sebesar itu
            val tr = d.r * lerp(0.14f, 0.26f, rnd.nextFloat())
            if (tr > 0.8f * dp && drops.size < CAP[level] + 120) {
                val side = (rnd.nextFloat() - 0.5f) * d.r * 0.5f
                drops.add(
                    Drop(d.x - d.dirX * d.r * 0.85f - d.dirY * side, d.y - d.dirY * d.r * 0.85f + d.dirX * side, tr)
                        .apply { crit = lerp(4.4f, 6.5f, rnd.nextFloat()) * dp },
                )
            }
            d.r = sqrt(max(d.r * d.r - tr * tr * 1.2f, 0f))
        }
        if (d.r < 2.4f * dp) {
            // terlalu kecil: kembali menempel
            d.sliding = false
            d.speed = 0f
            d.tn = 0
            d.crit = d.r + 2.2f * dp
            return true
        }
        val m = 60f * dp
        return d.x > -m && d.x < w + m && d.y > -m && d.y < h + m
    }

    /** Tetes yang meluncur menyerap tetes lain yang disentuhnya, lalu melaju sedikit lebih cepat. */
    private fun merge() {
        for (s in drops) {
            if (!s.sliding || s in dead) continue
            for (o in drops) {
                if (o === s || o in dead) continue
                if (o.sliding && o.r > s.r) continue
                val dx = o.x - s.x
                val dy = o.y - s.y
                val reach = (s.r + o.r) * 0.78f
                if (dx * dx + dy * dy < reach * reach) {
                    s.r = sqrt(s.r * s.r + o.r * o.r * 0.9f)
                    s.speed *= 1.12f
                    dead.add(o)
                }
            }
        }
    }

    fun draw(c: Canvas) {
        if (w <= 0f) return
        val sh = shader
        // jejak basah: kabut terhapus sehingga latar tampak tajam di sepanjang lintasan tetes
        if (sh != null) {
            trailMatrix.setScale(w / sceneW, w / sceneW)
            sh.setLocalMatrix(trailMatrix)
            trailPaint.shader = sh
        }
        for (d in drops) {
            if (!d.sliding || d.tn < 1) continue
            path.reset()
            path.moveTo(d.tx[0], d.ty[0])
            for (k in 1 until d.tn) path.lineTo(d.tx[k], d.ty[k])
            path.lineTo(d.x, d.y)
            val width = max(1.4f * dp, d.r * 0.72f)
            trailEdgePaint.strokeWidth = width + 1.6f * dp
            c.drawPath(path, trailEdgePaint)
            if (sh != null) {
                trailPaint.strokeWidth = width
                trailPaint.alpha = 235
                c.drawPath(path, trailPaint)
            }
        }
        for (pass in 0..1) {
            for (d in drops) {
                if (d.sliding != (pass == 1)) continue
                if (d.r < 1.3f * dp || sh == null) drawSprite(c, d) else drawLens(c, d, sh)
            }
        }
    }

    private fun drawSprite(c: Canvas, d: Drop) {
        val half = d.r / 0.875f
        dst.set(d.x - half, d.y - half, d.x + half, d.y + half)
        c.drawBitmap(sprite, null, dst, spritePaint)
    }

    private fun drawLens(c: Canvas, d: Drop, sh: BitmapShader) {
        val rx = d.r * if (d.sliding) 0.88f else 1f
        val ry = d.r * if (d.sliding) 1.10f else 1f
        val ang = if (d.sliding) Math.toDegrees(atan2(d.dirY.toDouble(), d.dirX.toDouble())).toFloat() - 90f else 0f
        // lensa sudut lebar: memperlihatkan area latar yang lebih luas, terbalik
        val s = w / sceneW
        val m = 1.9f + (d.r / dp) * 0.11f
        lens.setScale(-s / m, -s / m)
        lens.postTranslate(d.x * (1f + m) / m, d.y * (1f + m) / m)
        lens.postRotate(-ang, d.x, d.y)
        sh.setLocalMatrix(lens)
        lensPaint.shader = sh
        lensPaint.alpha = 228
        c.save()
        c.rotate(ang, d.x, d.y)
        oval.set(d.x - rx, d.y - ry + ry * 0.10f, d.x + rx, d.y + ry + ry * 0.10f)
        c.drawOval(oval, shadowPaint)
        oval.set(d.x - rx, d.y - ry, d.x + rx, d.y + ry)
        c.drawOval(oval, lensPaint)
        unit.setScale(rx, ry)
        unit.postTranslate(d.x, d.y)
        rimShader.setLocalMatrix(unit)
        c.drawOval(oval, rimPaint)
        shadeShader.setLocalMatrix(unit)
        c.drawOval(oval, shadePaint)
        hiPaint.alpha = 235
        oval.set(d.x - rx * 0.56f, d.y - ry * 0.64f, d.x - rx * 0.14f, d.y - ry * 0.36f)
        c.drawOval(oval, hiPaint)
        hiPaint.alpha = 90
        c.drawCircle(d.x + rx * 0.38f, d.y + ry * 0.46f, max(1f, rx * 0.09f), hiPaint)
        c.restore()
    }

    private fun makeSprite(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(32f, 32f, 28f, intArrayOf(0x22FFFFFF, 0x12FFFFFF, 0x78000000), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(32f, 32f, 28f, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 4f
        p.color = 0x40FFFFFF
        oval.set(14f, 14f, 50f, 50f)
        c.drawArc(oval, 30f, 120f, false, p)
        p.style = Paint.Style.FILL
        p.color = 0xE8FFFFFF.toInt()
        c.drawCircle(24f, 22f, 6f, p)
        p.color = 0x66FFFFFF
        c.drawCircle(41f, 42f, 2.5f, p)
        return bmp
    }

    companion object {
        const val TRAIL = 22
        private val SPAWN = floatArrayOf(6f, 16f, 36f)
        private val BIG = floatArrayOf(0.035f, 0.07f, 0.13f)
        private val CAP = intArrayOf(110, 190, 300)
    }
}

/** Gravitasi layar dari sensor: tetes mengalir ke arah "bawah" yang sebenarnya walau ponsel dimiringkan. */
@Composable
private fun GravityEffect(onGravity: (Float, Float) -> Unit) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val listener =
            object : SensorEventListener {
                override fun onSensorChanged(e: SensorEvent) {
                    val gx = e.values[0]
                    val gy = e.values[1]
                    @Suppress("DEPRECATION")
                    val rotation = wm.defaultDisplay.rotation
                    // arah "bawah" di koordinat layar (x ke kanan, y ke bawah)
                    val dx: Float
                    val dy: Float
                    when (rotation) {
                        Surface.ROTATION_90 -> {
                            dx = gy
                            dy = gx
                        }
                        Surface.ROTATION_180 -> {
                            dx = gx
                            dy = -gy
                        }
                        Surface.ROTATION_270 -> {
                            dx = -gy
                            dy = -gx
                        }
                        else -> {
                            dx = -gx
                            dy = gy
                        }
                    }
                    val len = hypot(dx, dy)
                    // ponsel hampir datar: arah tidak jelas, kembali ke lurus ke bawah
                    val t = ((len / 9.81f - 0.15f) / 0.35f).coerceIn(0f, 1f)
                    val l = max(len, 1e-3f)
                    onGravity(dx / l * t, dy / l * t + (1f - t))
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }
        sensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(listener) }
    }
}

/** Lapisan kaca berhujan di atas seluruh layar; tidak menangkap sentuhan. [scene] = latar yang dipantulkan di tiap tetes. */
@Composable
fun RainGlassLayer(scene: Bitmap?, level: Int, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val sim = remember { RainGlassSim(density) }
    sim.level = level
    LaunchedEffect(scene) { sim.setScene(scene) }
    GravityEffect { dx, dy -> sim.setGravity(dx, dy) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            sim.update((now - last) / 1_000_000_000f)
            last = now
            tick = now
        }
    }
    ComposeCanvas(modifier) {
        tick // membaca state ini membuat kanvas digambar ulang tiap frame
        sim.resize(size.width, size.height)
        drawIntoCanvas { sim.draw(it.nativeCanvas) }
    }
}

private fun mix(a: Int, b: Int, t: Float): Int =
    Color.argb(
        255,
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

/** Dua lapis latar: [fog] kabut buram di balik kaca, [sharp] pemandangan tajam yang terlihat lewat tetes dan jejak. */
internal class RainScene(val fog: Bitmap, val sharp: Bitmap)

/**
 * Latar "malam berhujan" dari sampul. Kabut buram dipakai sebagai latar layar; versi yang lebih tajam (dengan bokeh
 * lampu) hanya terlihat di dalam tetes dan jejak, terbalik seperti lensa. Kontras buram-vs-tajam inilah yang membuat
 * tetesan tampak seperti kaca sungguhan.
 */
internal suspend fun buildRainScene(art: String?, primary: Int, secondary: Int, w: Int = 320, h: Int = 144): RainScene =
    withContext(Dispatchers.Default) {
        val night = 0xFF0A1420.toInt()
        val cover = art?.let { runCatching { loadSmallBitmap(it) }.getOrNull() }

        fun layer(tinyW: Int, bokehAlpha: Int, bokehScale: Float, haze: Int, darken: Int): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            p.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), mix(primary, night, 0.6f), mix(secondary, night, 0.72f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            p.shader = null
            if (cover != null) {
                // pita tengah sampul seukuran layar; makin kecil tinyW makin kabur
                val tinyH = (tinyW * h / w).coerceAtLeast(3)
                val bandH = (cover.width * h.toFloat() / w).toInt().coerceIn(1, cover.height)
                val src = Rect(0, (cover.height - bandH) / 2, cover.width, (cover.height + bandH) / 2)
                val tiny = Bitmap.createBitmap(tinyW, tinyH, Bitmap.Config.ARGB_8888)
                Canvas(tiny).drawBitmap(cover, src, Rect(0, 0, tinyW, tinyH), p)
                var step = tiny
                var sw = tinyW
                while (sw * 3 < w) {
                    sw *= 3
                    step = Bitmap.createScaledBitmap(step, sw, (sw * h / w).coerceAtLeast(2), true)
                }
                p.alpha = 170
                c.drawBitmap(Bitmap.createScaledBitmap(step, w, h, true), 0f, 0f, p)
                p.alpha = 255
            }
            val rnd = Random(art.hashCode())
            repeat(22) {
                val r = (4 + rnd.nextInt(18)) * bokehScale * w / 320f
                val x = rnd.nextFloat() * w
                val y = rnd.nextFloat() * h
                val tint = mix(if (rnd.nextBoolean()) primary else secondary, Color.WHITE, 0.6f)
                val a = bokehAlpha / 2 + rnd.nextInt(bokehAlpha)
                p.shader = RadialGradient(
                    x, y, r,
                    intArrayOf(Color.argb(a, Color.red(tint), Color.green(tint), Color.blue(tint)), Color.argb(a * 2 / 3, Color.red(tint), Color.green(tint), Color.blue(tint)), 0x00000000),
                    floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP,
                )
                c.drawCircle(x, y, r, p)
            }
            p.shader = null
            p.color = darken
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            if (haze != 0) {
                p.color = haze // kabut embun: kerudung terang kebiruan
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            }
            p.shader = RadialGradient(w / 2f, h / 2f, w * 0.62f, intArrayOf(0x00000000, 0x00000000, 0x90000000.toInt()), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
            return out
        }

        // kabut: sangat buram dan sedikit pucat; tajam: detail jelas dan lebih terang
        RainScene(
            fog = layer(tinyW = 10, bokehAlpha = 40, bokehScale = 2.2f, haze = 0x2A8FA6BC, darken = 0x4D0A1824),
            sharp = layer(tinyW = 48, bokehAlpha = 150, bokehScale = 1.0f, haze = 0, darken = 0x1E0A1824),
        )
    }
