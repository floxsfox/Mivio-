package com.mivio.poster

import android.app.Activity
import android.app.Dialog
import android.content.ContentValues
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.provider.MediaStore
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import android.widget.*
import java.io.File
import kotlin.math.*

class PosterActivity : Activity() {
    private lateinit var engine: PosterEngine
    private lateinit var tilt: Tilt
    private lateinit var stage: Stage
    private lateinit var body: LinearLayout
    private lateinit var status: TextView
    private var tab = 0; private var tiltMode = false; private var brush = 0; private var brushSize = 45f
    private fun now() = SystemClock.elapsedRealtime() / 1000f
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        engine = PosterEngine(this)
        PosterConfig.playlist.take(PosterConfig.MAX_PANEL).forEach { engine.add(it) }
        engine.selected = engine.panels.getOrNull(1)
        tilt = Tilt(this, engine); stage = Stage(this); status = label("Unggah foto, subjek dipotong otomatis.")
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF0B0C10.toInt()); setPadding(dp(12), dp(8), dp(12), dp(12)); fitsSystemWindows = true }
        val top = LinearLayout(this)
        top.addView(label("Poster ${PosterConfig.BRAND}").apply { textSize = 18f; setTextColor(Color.WHITE) }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(chip("✕", false) { close() }, LinearLayout.LayoutParams(dp(44), dp(40)))
        root.addView(top)
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body)
        setContentView(root); ui()
    }
    override fun onResume() { super.onResume(); tilt.start() }
    override fun onPause() { super.onPause(); tilt.stop() }
    private val accent = 0xFF00E5FF.toInt()
    private fun close() = sheet("Tutup editor?", "Perubahan yang belum disimpan akan hilang.", "Tutup" to { finish() })

    /** Lembar bawah bergaya Mivio, pengganti dialog bawaan Android. */
    private fun sheet(title: String, msg: String, vararg actions: Pair<String, () -> Unit>) {
        val d = Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(16))
            background = GradientDrawable().apply { cornerRadius = dp(28).toFloat(); setColor(0xFF15171E.toInt()); setStroke(dp(1), 0x26FFFFFF) }
        }
        box.addView(label(title).apply { textSize = 20f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD })
        box.addView(label(msg))
        (actions.toList() + ("Batal" to {})).forEachIndexed { i, (name, run) ->
            box.addView(chip(name, i == 0) { d.dismiss(); run() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        }
        d.setContentView(FrameLayout(this).apply { setPadding(dp(12), 0, dp(12), dp(12)); addView(box) })
        d.window?.apply { setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT)); setGravity(Gravity.BOTTOM) }
        d.show(); d.window?.setLayout(-1, -2)
    }

    @Deprecated("") override fun onBackPressed() = close()

    private fun label(t: String) = TextView(this).apply { text = t; setTextColor(0xFFAAAAAA.toInt()); setPadding(0, dp(6), 0, dp(4)) }
    private fun chip(t: String, on: Boolean, f: () -> Unit) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; setPadding(dp(12), dp(9), dp(12), dp(9)); setTextColor(if (on) Color.BLACK else Color.WHITE)
        background = GradientDrawable().apply { setCornerRadius(dp(16).toFloat()); setColor(if (on) 0xFF00E5FF.toInt() else 0xFF1A1C23.toInt()) }
        setOnClickListener { f() }
    }
    private fun row(box: LinearLayout, names: List<String>, sel: Int, pick: (Int) -> Unit) {
        val r = LinearLayout(this)
        names.forEachIndexed { i, n -> r.addView(chip(n, i == sel) { pick(i); ui() }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }) }
        box.addView(HorizontalScrollView(this).apply { isFillViewport = true; addView(r) })
    }
    private fun slider(box: LinearLayout, name: String, lo: Float, hi: Float, v: Float, set: (Float) -> Unit) {
        val r = LinearLayout(this)
        r.addView(label(name), LinearLayout.LayoutParams(dp(90), -2))
        r.addView(SeekBar(this).apply { thumbTintList = ColorStateList.valueOf(accent); progressTintList = ColorStateList.valueOf(accent)
            max = 1000; progress = ((v - lo) / (hi - lo) * 1000).toInt()
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) set(lo + (hi - lo) * p / 1000) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            }) }, LinearLayout.LayoutParams(0, -2, 1f))
        box.addView(r)
    }

    private fun ui() {
        body.removeAllViews()
        row(body, listOf("Lagu", "Posisi", "Efek", "Stiker", "Gambar"), tab) { tab = it; if (it != 4) brush = 0 }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(ScrollView(this).apply { addView(box) }, LinearLayout.LayoutParams(-1, dp(190)))
        val n = engine.selected
        when (tab) {
            0 -> {
                box.addView(label("Playlist · panel ${engine.panels.size}/${PosterConfig.MAX_PANEL}"))
                PosterConfig.playlist.forEach { s ->
                    val shown = engine.panels.find { it.song == s }
                    box.addView(chip(s.title + if (shown != null) "  ✓" else "  ＋", shown != null) {
                        if (shown != null) { engine.panels.remove(shown); engine.selected = engine.panels.firstOrNull() }
                        else if (!engine.add(s)) Toast.makeText(this, "Maksimal 6 panel", Toast.LENGTH_SHORT).show()
                        ui() }.apply {
                        text = (if (shown != null) "✓  " else "＋  ") + s.title + "\n     " + s.artist
                        gravity = Gravity.CENTER_VERTICAL; setTextColor(if (shown != null) accent else Color.WHITE)
                        background = GradientDrawable().apply { cornerRadius = dp(14).toFloat(); setColor(0xFF15171E.toInt()); if (shown != null) setStroke(dp(1), accent) }
                    }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
                }
                box.addView(chip("Tambah lagu dari HP", false) { pick("audio/*", 2) })
            }
            1 -> if (n != null) {
                row(box, listOf("Geser", "Miringkan"), if (tiltMode) 1 else 0) { tiltMode = it == 1 }
                slider(box, "Miring ↔", -65f, 65f, n.ry) { n.ry = it }; slider(box, "Miring ↕", -65f, 65f, n.rx) { n.rx = it }
                slider(box, "Putar", -180f, 180f, n.rz) { n.rz = it }; slider(box, "Ukuran", .5f, 1.6f, n.s) { n.s = it }
                row(box, listOf("Atur ulang"), -1) { n.reset() }
            }
            2 -> {
                box.addView(label("Warna")); row(box, listOf("Normal", "Tajam", "Hangat", "Dramatis"), engine.effect) { engine.effect = it }
                box.addView(label("Animasi panel")); row(box, listOf("Diam", "Melayang", "Ayun", "Denyut"), engine.anim) { engine.anim = it }
                slider(box, "Kecepatan", 1f, 8f, engine.speed) { engine.speed = it }
                box.addView(label("Kilap panel")); row(box, listOf("Nyala", "Mati"), if (engine.shine) 0 else 1) { engine.shine = it == 0 }
            }
            3 -> if (n != null) {
                box.addView(label("Stiker panel terpilih")); row(box, listOf("Tanpa", "Bintang", "Hati", "Bunga", "Mahkota", "Petir"), n.sticker) { n.sticker = it }
                box.addView(label("Sudut")); row(box, listOf("Kiri atas", "Kanan atas", "Kiri bawah", "Kanan bawah"), n.corner) { n.corner = it }
                row(box, listOf("Pakai di semua panel"), -1) { engine.panels.forEach { it.sticker = n.sticker; it.corner = n.corner } }
            }
            4 -> {
                row(box, listOf("Unggah gambar"), -1) { pickImage() }
                row(box, listOf("Karakter di atas panel", "Background biasa"), if (engine.front) 0 else 1) { engine.front = it == 0 }
                box.addView(label("Gyro")); row(box, listOf("Aktif", "Nonaktif"), if (engine.gyro) 0 else 1) { engine.gyro = it == 0 }
                (status.parent as? ViewGroup)?.removeView(status); box.addView(status)
                row(box, listOf("Atur panel", "Kuas hapus", "Pulihkan"), brush) { brush = it }
                slider(box, "Kuas", 10f, 120f, brushSize) { brushSize = it }
                row(box, listOf("Utuh", "Penuhi layar"), if (engine.cover) 1 else 0) { engine.cover = it == 1 }
                slider(box, "Zoom", .5f, 3f, engine.zoom) { engine.zoom = it }; slider(box, "Naik turun", 0f, 1f, engine.posY) { engine.posY = it }
            }
        }
        body.addView(chip("Simpan", true) { saveSheet() }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    }

    private fun saveSheet() = sheet("Simpan poster", "Pilih hasil yang kamu mau.",
        "Download ke Galeri" to { savePng() },
        "Live Wallpaper" to {
            engine.save()
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, PosterWallpaper::class.java)))
        })
    private fun savePng() {
        runCatching {
            val out = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); val keep = engine.selected
            engine.selected = null; engine.render(Canvas(out), now()); engine.selected = keep
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "mivio-poster-${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Mivio")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            contentResolver.openOutputStream(uri)!!.use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }.onSuccess { Toast.makeText(this, "Tersimpan di Galeri", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(this, "Gagal: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    private fun pickImage() = startActivityForResult(Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI), 1)
    private fun pick(type: String, code: Int) = startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(type), code)

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (result != RESULT_OK) return
        runCatching {
            when (code) {
                1 -> loadImage(uri)
                2 -> addSong(uri)
            }
        }.onFailure { Toast.makeText(this, "Gagal: ${it.message}", Toast.LENGTH_LONG).show() }
    }
    private fun loadImage(uri: Uri) {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, o) }
        var s = 1; while (max(o.outWidth, o.outHeight) / s > 2048) s *= 2
        val b = contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = s }) }!!
        engine.setImage(b); status.text = "Memotong subjek…"
        Cutter.cut(b) { cut, msg -> if (engine.source === b) { if (cut != null) engine.cut = cut; status.text = msg } }
    }
    private fun addSong(uri: Uri) {
        val m = MediaMetadataRetriever()
        m.setDataSource(this, uri)
        val cover = m.embeddedPicture?.let { bytes -> File(filesDir, "cover_${uri.hashCode()}").apply { writeBytes(bytes) }.path }
        PosterConfig.playlist.add(0, PosterConfig.Song(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: "Lagu dari HP",
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Tanpa artis",
            (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 200000L).toInt() / 1000, cover))
        m.release(); ui()
    }

    inner class Stage(c: Context) : View(c) {
        private var k = 1f; private var ox = 0f; private var oy = 0f
        private var lx = 0f; private var ly = 0f; private var dist = 0f; private var angle = 0f
        override fun onDraw(c: Canvas) {
            k = min(width / 1080f, height / 1920f); ox = (width - 1080 * k) / 2; oy = (height - 1920 * k) / 2
            c.save(); c.translate(ox, oy); c.scale(k, k); engine.render(c, now()); c.restore()
            postInvalidateDelayed(33)
        }
        private fun paint(x: Float, y: Float) {
            val box = engine.box(); val s = box.width() / engine.source.width
            val c = Canvas(engine.cut); val px = (x - box.left) / s; val py = (y - box.top) / s
            val q = Paint(Paint.ANTI_ALIAS_FLAG)
            if (brush == 1) { q.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); c.drawCircle(px, py, brushSize / s, q) }
            else { q.shader = BitmapShader(engine.source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); c.drawCircle(px, py, brushSize / s, q) }
        }
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val x = (e.getX(0) - ox) / k; val y = (e.getY(0) - oy) / k
            if (brush > 0) { if (e.actionMasked != MotionEvent.ACTION_UP) paint(x, y); return true }
            val two = e.pointerCount > 1
            val d = if (two) hypot(e.getX(1) - e.getX(0), e.getY(1) - e.getY(0)) else 0f
            val a = if (two) Math.toDegrees(atan2(e.getY(1) - e.getY(0), e.getX(1) - e.getX(0)).toDouble()).toFloat() else 0f
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> engine.hit(x, y, now())?.let { engine.selected = it; engine.panels.remove(it); engine.panels.add(it) } ?: return false
                MotionEvent.ACTION_MOVE -> engine.selected?.let { n ->
                    if (two) { if (dist > 0) { n.s = (n.s * d / dist).coerceIn(.5f, 1.6f); n.rz += (a - angle + 540) % 360 - 180 } }
                    else if (tiltMode) { n.ry = (n.ry + (x - lx) * .25f).coerceIn(-65f, 65f); n.rx = (n.rx - (y - ly) * .25f).coerceIn(-65f, 65f) }
                    else { n.x += x - lx; n.y += y - ly }
                }
                MotionEvent.ACTION_UP -> ui()
            }
            // setelah salah satu jari diangkat, ambil ulang titik acuan agar kartu tidak meloncat
            if (e.actionMasked == MotionEvent.ACTION_POINTER_UP) { val i = if (e.actionIndex == 0) 1 else 0; lx = (e.getX(i) - ox) / k; ly = (e.getY(i) - oy) / k; dist = 0f }
            else { lx = x; ly = y; dist = d; angle = a }
            return true
        }
    }
}
