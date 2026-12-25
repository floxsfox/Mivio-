package com.mivio.poster

import android.content.Context
import android.graphics.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.*

class Panel(var song: PosterConfig.Song, val slot: Int) {
    var x = SLOTS[slot][0]; var y = SLOTS[slot][1]; var ry = SLOTS[slot][2]; var rz = SLOTS[slot][3]
    var rx = 0f; var s = 1f; var sticker = 0; var corner = 1
    val face: Bitmap = Bitmap.createBitmap(340, 510, Bitmap.Config.ARGB_8888)
    var stamp = -1
    fun reset() { x = SLOTS[slot][0]; y = SLOTS[slot][1]; ry = SLOTS[slot][2]; rz = SLOTS[slot][3]; rx = 0f; s = 1f }
    companion object {
        val SLOTS = arrayOf(floatArrayOf(200f, 380f, 28f, -8f), floatArrayOf(540f, 330f, 0f, 0f), floatArrayOf(880f, 390f, -26f, 8f),
            floatArrayOf(190f, 980f, 26f, 5f), floatArrayOf(895f, 1000f, -26f, -6f), floatArrayOf(210f, 1500f, -22f, -5f))
    }
}

/** Semua gambar digambar di kanvas 1080x1920, dipakai editor, ekspor PNG, dan live wallpaper. */
class PosterEngine(private val ctx: Context) {
    val panels = ArrayList<Panel>()
    var selected: Panel? = null
    var front = true; var cover = false; var zoom = 1f; var posY = 1f
    var effect = 0; var anim = 1; var speed = 4f; var shine = true; var gyro = true
    var tiltX = 0f; var tiltY = 0f
    var backdrop = 0; var glass = 1f; var light = 0f; var lightColor = 0; var vignette = 0f
    var caption = ""; var captionSize = 64f; var captionY = .9f; var brand = true; var layout = -1
    var captionX = 540f; var captionColor = -1; var captionFont = 0; var outline = false; var shadow = true
    var paused = false; private var frozen = 0f
    fun clock(t: Float): Float { if (!paused) frozen = t; return frozen }
    fun arrange(l: Int) {
        layout = l
        panels.forEachIndexed { i, n ->
            val v = place(l, i, panels.size)
            n.x = v[0]; n.y = v[1]; n.rz = v[2]; n.s = v[3]; n.rx = 0f; n.ry = if (l == 3) (540f - v[0]) / 16f else 0f
        }
    }
    companion object {
        val BACKDROPS = intArrayOf(0, 0xFF2F3033.toInt(), 0xFF5A2E00.toInt(), 0xFF22345A.toInt(), 0xFF4A242C.toInt(), 0xFF0F3D3A.toInt())
        val LIGHTS = intArrayOf(0xFFFFFF, 0xFFB259, 0x59C8FF, 0xFF5C8A)
        /** x, y, putar, ukuran */
        fun place(l: Int, i: Int, n: Int): FloatArray = when (l) {
            0 -> floatArrayOf(if (i % 2 == 0) 330f else 750f, 400f + (i / 2) * 540f, 0f, .95f)
            1 -> floatArrayOf(120f + i * 840f / max(1, n - 1), 1450f, 0f, .5f)
            2 -> floatArrayOf(if (i % 2 == 0) 500f else 580f, 250f + i * 1400f / max(1, n - 1), if (i % 2 == 0) -5f else 5f, .55f)
            3 -> floatArrayOf(540f + (i - (n - 1) / 2f) * 150f, 960f + (i % 2) * 40f, (i - (n - 1) / 2f) * 9f, 1.15f)
            else -> Panel.SLOTS[i % 6].let { floatArrayOf(it[0], it[1], it[3], 1f) }
        }
    }
    private val icon = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888).also { b ->
        val d = ctx.getDrawable(PosterConfig.ICON)!!
        d.setBounds(0, 0, 512, 512); d.draw(Canvas(b))
    }
    private var art = BitmapFactory.decodeResource(ctx.resources, PosterConfig.ART)
    var cut: Bitmap = BitmapFactory.decodeResource(ctx.resources, PosterConfig.ART_CUT).copy(Bitmap.Config.ARGB_8888, true)
    private var blurred: Bitmap? = null
    val source get() = art
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val covers = HashMap<String, Bitmap?>()

    fun setImage(b: Bitmap) {
        art = b; cut = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888); zoom = 1f; posY = .5f
        blurred = Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(b, 18, 32, true), 90, 160, true)
    }
    fun add(song: PosterConfig.Song): Boolean {
        if (panels.size >= PosterConfig.MAX_PANEL) return false
        val slot = (0 until 6).first { i -> panels.none { it.slot == i } }
        Panel(song, slot).also { panels.add(it); selected = it }
        return true
    }
    fun box(): RectF {
        val a = 1080f / art.width; val b = 1920f / art.height
        val k = (if (cover) max(a, b) else min(a, b)) * zoom
        val l = (1080 - art.width * k) / 2; val t = (1920 - art.height * k) * posY
        return RectF(l, t, l + art.width * k, t + art.height * k)
    }

    private fun face(n: Panel, sec: Int) {
        val key = sec * 2 + if (n === selected) 1 else 0
        if (n.stamp == key) return
        n.stamp = key
        val c = Canvas(n.face); n.face.eraseColor(0)
        val q = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        fun round(l: Float, t: Float, w: Float, h: Float, r: Float, col: Int) { q.shader = null; q.style = Paint.Style.FILL; q.color = col; c.drawRoundRect(RectF(l, t, l + w, t + h), r, r, q) }
        q.shader = LinearGradient(0f, 0f, 340f, 510f, intArrayOf(0xFF4A4D55.toInt(), 0xFF1B1C21.toInt(), 0xFF0D0E11.toInt(), 0xFF26272D.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(RectF(2f, 2f, 338f, 508f), 44f, 44f, q); q.shader = null
        q.style = Paint.Style.STROKE; q.strokeWidth = if (n === selected) 6f else 3f; q.color = if (n === selected) Color.WHITE else 0x66FFFFFF
        c.drawRoundRect(RectF(4f, 4f, 336f, 506f), 42f, 42f, q)
        q.style = Paint.Style.FILL; q.color = Color.BLACK // alpha penuh agar sampul terang
        val img = n.song.cover?.let { f -> covers.getOrPut(f) { BitmapFactory.decodeFile(f) } } ?: icon
        c.save(); c.clipPath(Path().apply { addRoundRect(RectF(30f, 24f, 310f, 304f), 30f, 30f, Path.Direction.CW) })
        c.drawBitmap(img, null, RectF(30f, 24f, 310f, 304f), q); c.restore()
        fun text(t: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean = false, right: Boolean = false) {
            q.style = Paint.Style.FILL; q.color = col; q.textSize = size
            q.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; q.textAlign = if (right) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(if (t.length > 19) t.take(18) + "…" else t, x, y, q)
        }
        fun time(s: Int) = "%d:%02d".format(s / 60, s % 60)
        val d = max(1, n.song.seconds); val now = (sec + 40 + n.slot * 17) % d
        text(PosterConfig.BRAND.uppercase(), 32f, 329f, 13f, 0xFF8D919C.toInt(), true)
        text(n.song.title, 32f, 358f, 25f, Color.WHITE, true); text(n.song.artist, 32f, 381f, 16f, 0xFFA9ADB8.toInt())
        q.style = Paint.Style.STROKE; q.strokeWidth = 2.5f; q.color = Color.WHITE
        c.drawPath(Path().apply { moveTo(296f, 352f); cubicTo(274f, 338f, 286f, 322f, 296f, 334f); cubicTo(306f, 322f, 318f, 338f, 296f, 352f) }, q); q.style = Paint.Style.FILL
        fun bar(x: Float, y: Float, w: Float, v: Float) { round(x, y, w, 6f, 3f, 0x2EFFFFFF); round(x, y, w * v, 6f, 3f, Color.WHITE) }
        bar(32f, 397f, 276f, now.toFloat() / d); c.drawCircle(32 + 276f * now / d, 400f, 8f, q)
        text(time(now), 32f, 424f, 12f, 0xFF8D919C.toInt()); text("-" + time(d - now), 308f, 424f, 12f, 0xFF8D919C.toInt(), right = true)
        q.color = Color.WHITE; c.drawCircle(170f, 447f, 29f, q)
        round(160f, 436f, 7f, 22f, 2f, 0xFF111111.toInt()); round(173f, 436f, 7f, 22f, 2f, 0xFF111111.toInt())
        q.color = Color.WHITE
        fun tri(vararg v: Float) = c.drawPath(Path().apply { moveTo(v[0], v[1]); lineTo(v[2], v[3]); lineTo(v[4], v[5]); close() }, q)
        tri(92f, 435f, 75f, 447f, 92f, 459f); tri(111f, 435f, 94f, 447f, 111f, 459f)
        tri(229f, 435f, 246f, 447f, 229f, 459f); tri(248f, 435f, 265f, 447f, 248f, 459f)
        bar(52f, 485f, 232f, .65f); tri(44f, 478f, 32f, 488f, 44f, 498f)
    }

    /** titik kartu (u,v) -> posisi di poster, dengan perspektif */
    fun project(n: Panel, u: Float, v: Float, t: Float): PointF {
        val x = (u - .5f) * 340; val y = (v - .5f) * 510
        val ry = Math.toRadians((n.ry + tiltX * 16).toDouble()).toFloat(); val rx = Math.toRadians((n.rx - tiltY * 12).toDouble()).toFloat()
        val xx = x * cos(ry); var z = -x * sin(ry)
        val yy = y * cos(rx) - z * sin(rx); z = y * sin(rx) + z * cos(rx)
        val k = 1100 / (1100 - z); var s = n.s * k; var a = Math.toRadians(n.rz.toDouble()).toFloat(); var dy = 0f
        val w = t * 6.283f / (9 - speed) + n.slot
        when (anim) { 1 -> dy = sin(w) * 16; 2 -> a += sin(w) * .07f; 3 -> s *= 1 + sin(w) * .035f }
        return PointF(n.x + (xx * cos(a) - yy * sin(a)) * s, n.y + dy + (xx * sin(a) + yy * cos(a)) * s)
    }
    private fun quad(n: Panel, t: Float) = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f).let { uv ->
        FloatArray(8).also { o -> for (i in 0..3) { val q = project(n, uv[i * 2], uv[i * 2 + 1], t); o[i * 2] = q.x; o[i * 2 + 1] = q.y } }
    }
    fun hit(px: Float, py: Float, t: Float): Panel? = panels.lastOrNull { n ->
        val q = quad(n, t); var inside = false; var j = 3
        for (i in 0..3) { val ax = q[i * 2]; val ay = q[i * 2 + 1]; val bx = q[j * 2]; val by = q[j * 2 + 1]
            if ((ay > py) != (by > py) && px < (bx - ax) * (py - ay) / (by - ay) + ax) inside = !inside; j = i }
        inside
    }

    private val corners = arrayOf(floatArrayOf(.09f, .05f), floatArrayOf(.91f, .05f), floatArrayOf(.09f, .95f), floatArrayOf(.91f, .95f))
    private fun star(n: Int, a: Float, b: Float) = Path().apply {
        for (i in 0 until n * 2) { val r = if (i % 2 == 0) a else b; val w = i * PI / n - PI / 2
            val x = (cos(w) * r).toFloat(); val y = (sin(w) * r).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
        close()
    }
    private fun poly(vararg v: Float) = Path().apply { moveTo(v[0], v[1]); for (i in 2 until v.size step 2) lineTo(v[i], v[i + 1]); close() }
    private val stickers by lazy { listOf(
        star(5, 19f, 8.5f) to 0xFFFFD23F.toInt(),
        Path().apply { moveTo(0f, 16f); cubicTo(-30f, -4f, -10f, -25f, 0f, -8f); cubicTo(10f, -25f, 30f, -4f, 0f, 16f); close() } to 0xFFFF4D6D.toInt(),
        Path().apply { for (i in 0 until 6) addCircle((cos(i * PI / 3) * 10).toFloat(), (sin(i * PI / 3) * 10).toFloat(), 7f, Path.Direction.CW); addCircle(0f, 0f, 8f, Path.Direction.CW) } to 0xFFFF9AD5.toInt(),
        poly(-17f, 12f, -19f, -12f, -8f, -2f, 0f, -16f, 8f, -2f, 19f, -12f, 17f, 12f) to 0xFFFFB020.toInt(),
        poly(4f, -20f, -13f, 4f, -2f, 4f, -5f, 20f, 13f, -5f, 2f, -5f) to 0xFF5AD1FF.toInt()) }

    fun render(c: Canvas, time: Float) {
        val t = clock(time)
        val frame = RectF(0f, 0f, 1080f, 1920f)
        val fx = Paint()
        val m = ColorMatrix()
        fun contrast(k: Float) = ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, 128 * (1 - k), 0f, k, 0f, 0f, 128 * (1 - k), 0f, 0f, k, 0f, 128 * (1 - k), 0f, 0f, 0f, 1f, 0f))
        when (effect) {
            1 -> { m.setSaturation(1.55f); m.postConcat(contrast(1.25f)) }
            2 -> { m.setSaturation(1.2f); m.postConcat(ColorMatrix().apply { setScale(1.12f, 1.0f, .82f, 1f) }) }
            3 -> { m.setSaturation(.82f); m.postConcat(contrast(1.18f)) }
            4 -> m.setSaturation(0f)
        }
        fx.colorFilter = ColorMatrixColorFilter(m)
        c.save(); c.clipRect(frame)
        val layer = if (effect > 0) c.saveLayer(frame, fx, Canvas.ALL_SAVE_FLAG) else -1
        c.drawColor(0xFF0E0F13.toInt())
        if (backdrop == 0) {
            blurred?.let { c.drawBitmap(it, null, frame, p); c.drawColor(0x77000000) }
            c.drawBitmap(art, null, box(), p)
        } else {
            p.shader = RadialGradient(540f, 760f, 1300f, BACKDROPS[backdrop], 0xFF08090B.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(frame, p); p.shader = null
        }
        if (light > 0f) {
            val rgb = LIGHTS[lightColor]
            p.shader = RadialGradient(540f + tiltX * 300, 700f, 900f, ((light * 200).toInt() shl 24) or rgb, rgb, Shader.TileMode.CLAMP)
            c.drawRect(frame, p); p.shader = null
        }
        val sec = t.toInt(); val mat = Matrix(); val w = 340f; val h = 510f
        for (n in panels) {
            face(n, sec)
            val q = quad(n, t)
            mat.setPolyToPoly(floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0, q, 0, 4)
            val shadow = Matrix(mat).apply { postTranslate(-14f, 18f) }
            c.save(); c.concat(shadow); p.color = 0x55000000; c.drawRoundRect(RectF(8f, 8f, w - 8, h - 8), 44f, 44f, p); c.restore()
            p.color = (glass * 255).toInt() shl 24
            c.save(); c.concat(mat); c.drawBitmap(n.face, 0f, 0f, p)
            if (shine) {
                val pos = (((t / 4 + n.slot * .17f + tiltX * .5f) % 1.6f) + 1.6f) % 1.6f - .3f
                p.shader = LinearGradient((pos - .3f) * w, 0f, (pos + .3f) * w, h * .35f, intArrayOf(0x00FFFFFF, 0x4DFFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(2f, 2f, w - 2, h - 2), 44f, 44f, p); p.shader = null
            }
            c.restore()
            if (shine) { val a = project(n, .08f, .03f, t); c.save(); c.translate(a.x, a.y); p.color = Color.WHITE; c.drawPath(star(4, 34f, 5f), p); c.restore() }
            if (n.sticker > 0) {
                val (u, v) = corners[n.corner].let { it[0] to it[1] }
                val a = project(n, u, v, t); val b = project(n, u + .1f, v, t)
                val k = hypot(b.x - a.x, b.y - a.y) / 34 * 3
                val (path, col) = stickers[n.sticker - 1]
                c.save(); c.translate(a.x, a.y); c.rotate(Math.toDegrees(atan2(b.y - a.y, b.x - a.x).toDouble()).toFloat()); c.scale(k, k)
                p.style = Paint.Style.STROKE; p.strokeWidth = 7f; p.strokeJoin = Paint.Join.ROUND; p.color = Color.WHITE; c.drawPath(path, p)
                p.style = Paint.Style.FILL; p.color = col; c.drawPath(path, p)
                if (n.sticker == 3) { p.color = Color.WHITE; c.drawCircle(0f, 0f, 4f, p) }
                c.restore()
            }
            p.color = Color.BLACK
        }
        if (front) c.drawBitmap(cut, null, box(), p)
        if (effect == 2) c.drawColor(0x22FF8A1F)
        if (effect == 3) { p.shader = RadialGradient(540f, 920f, 1150f, intArrayOf(0, 0, 0xAA000000.toInt()), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP); c.drawRect(frame, p); p.shader = null }
        p.shader = LinearGradient(0f, 1640f, 0f, 1920f, 0, 0xEE000000.toInt(), Shader.TileMode.CLAMP); c.drawRect(0f, 1640f, 1080f, 1920f, p); p.shader = null
        if (vignette > 0f) {
            p.shader = RadialGradient(540f, 960f, 1150f, intArrayOf(0, 0, (vignette * 255).toInt() shl 24), floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(frame, p); p.shader = null
        }
        p.color = Color.WHITE; p.typeface = Typeface.DEFAULT_BOLD
        if (caption.isNotEmpty()) {
            val family = listOf("sans-serif-black", "serif", "monospace", "sans-serif-condensed")[captionFont]
            p.textSize = captionSize; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.create(family, Typeface.BOLD)
            val y = 120f + captionY * 1620f
            if (shadow) p.setShadowLayer(14f, 0f, 8f, 0xCC000000.toInt())
            if (outline) {
                p.style = Paint.Style.STROKE; p.strokeWidth = captionSize * .14f; p.strokeJoin = Paint.Join.ROUND
                p.color = if (captionColor == Color.BLACK) Color.WHITE else Color.BLACK
                c.drawText(caption, captionX, y, p); p.clearShadowLayer(); p.style = Paint.Style.FILL
            }
            p.color = captionColor; c.drawText(caption, captionX, y, p); p.clearShadowLayer()
            p.textAlign = Paint.Align.LEFT; p.color = Color.WHITE; p.typeface = Typeface.DEFAULT_BOLD
        }
        if (brand) {
            c.drawBitmap(icon, null, RectF(400f, 1800f, 470f, 1870f), p)
            p.textSize = 52f; c.drawText(PosterConfig.BRAND, 492f, 1854f, p)
        }
        if (layer >= 0) c.restoreToCount(layer)
        c.restore()
    }

    fun save() {
        fun write(b: Bitmap, n: String) = File(ctx.filesDir, n).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        write(art, "poster_bg.png"); write(cut, "poster_fg.png")
        val a = JSONArray()
        panels.forEach { a.put(JSONObject().put("t", it.song.title).put("a", it.song.artist).put("d", it.song.seconds).put("c", it.song.cover).put("i", it.slot)
            .put("x", it.x).put("y", it.y).put("rx", it.rx).put("ry", it.ry).put("rz", it.rz).put("s", it.s).put("st", it.sticker).put("co", it.corner)) }
        val o = JSONObject().put("p", a).put("front", front).put("cover", cover).put("zoom", zoom).put("posY", posY).put("effect", effect)
            .put("anim", anim).put("speed", speed).put("shine", shine).put("gyro", gyro).put("custom", blurred != null)
            .put("bd", backdrop).put("gl", glass).put("li", light).put("lc", lightColor).put("vg", vignette)
            .put("cap", caption).put("cs", captionSize).put("cy", captionY).put("br", brand)
            .put("cx", captionX).put("cc", captionColor).put("cf", captionFont).put("ol", outline).put("sh", shadow)
        File(ctx.filesDir, "poster.json").writeText(o.toString())
    }
    fun load(): Boolean = runCatching {
        val o = JSONObject(File(ctx.filesDir, "poster.json").readText())
        val bg = BitmapFactory.decodeFile(File(ctx.filesDir, "poster_bg.png").path)
        if (o.getBoolean("custom")) setImage(bg)
        cut = BitmapFactory.decodeFile(File(ctx.filesDir, "poster_fg.png").path, BitmapFactory.Options().apply { inMutable = true })
        front = o.getBoolean("front"); cover = o.getBoolean("cover"); zoom = o.getDouble("zoom").toFloat(); posY = o.getDouble("posY").toFloat()
        effect = o.getInt("effect"); anim = o.getInt("anim"); speed = o.getDouble("speed").toFloat(); shine = o.getBoolean("shine"); gyro = o.getBoolean("gyro")
        backdrop = o.optInt("bd"); glass = o.optDouble("gl", 1.0).toFloat(); light = o.optDouble("li", 0.0).toFloat()
        lightColor = o.optInt("lc"); vignette = o.optDouble("vg", 0.0).toFloat(); caption = o.optString("cap")
        captionSize = o.optDouble("cs", 64.0).toFloat(); captionY = o.optDouble("cy", .9).toFloat(); brand = o.optBoolean("br", true)
        captionX = o.optDouble("cx", 540.0).toFloat(); captionColor = o.optInt("cc", -1); captionFont = o.optInt("cf"); outline = o.optBoolean("ol"); shadow = o.optBoolean("sh", true)
        panels.clear(); val a = o.getJSONArray("p")
        for (i in 0 until a.length()) a.getJSONObject(i).let { j ->
            fun f(k: String) = j.getDouble(k).toFloat()
            panels.add(Panel(PosterConfig.Song(j.getString("t"), j.getString("a"), j.getInt("d"), if (j.has("c")) j.getString("c") else null), j.getInt("i")).apply {
                x = f("x"); y = f("y"); rx = f("rx"); ry = f("ry"); rz = f("rz"); s = f("s"); sticker = j.getInt("st"); corner = j.getInt("co") })
        }
    }.isSuccess
}
