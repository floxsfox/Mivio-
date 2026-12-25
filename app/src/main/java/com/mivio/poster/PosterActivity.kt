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
        engine.backdrop = 1; engine.front = false; engine.light = .15f
        tilt = Tilt(this, engine); stage = Stage(this); status = label("Unggah foto, subjek dipotong otomatis.")
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xFF0E1012.toInt()); setPadding(dp(12), dp(8), dp(12), dp(12)); fitsSystemWindows = true }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(10)) }
        top.addView(iconButton("back") { close() })
        top.addView(label("Editor poster").apply { textSize = 19f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(14), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(iconButton("save") { saveSheet() })
        root.addView(top)
        screen = root
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body)
        setContentView(root); ui()
    }
    override fun onResume() { super.onResume(); tilt.start() }
    override fun onPause() { super.onPause(); tilt.stop() }
    private val accent = Color.WHITE
    private lateinit var screen: LinearLayout
    private var open = true; private var dragText = false
    private var ratio = 0
    private val RATIOS = listOf("9:16 Story" to 1920, "4:5 Feed" to 1350, "1:1 Kotak" to 1080)
    /** Poster 9:16 dimuat utuh di dalam bingkai rasio yang dipilih. */
    private fun draw(c: Canvas, t: Float) {
        val h = RATIOS[ratio].second; val m = h / 1920f
        c.save(); c.clipRect(0, 0, 1080, h); c.drawColor(if (engine.backdrop == 0) 0xFF0E0F13.toInt() else 0xFF08090B.toInt())
        c.translate((1080 - 1080 * m) / 2, 0f); c.scale(m, m); engine.render(c, t); c.restore()
    }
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
        d.window?.setWindowAnimations(android.R.style.Animation_InputMethod)
        d.show(); d.window?.setLayout(-1, -2)
    }

    @Deprecated("") override fun onBackPressed() = close()

    private var scrollY = 0
    private fun shape(color: Int, r: Int = 16) = GradientDrawable().apply { cornerRadius = dp(r).toFloat(); setColor(color) }
    private fun label(t: String) = TextView(this).apply { text = t; textSize = 14f; setTextColor(0xFF8B929B.toInt()); setPadding(0, dp(6), 0, dp(4)) }
    private fun chip(t: String, on: Boolean, f: () -> Unit) = TextView(this).apply {
        text = t; textSize = 15f; gravity = Gravity.CENTER; minHeight = dp(48); setPadding(dp(16), dp(8), dp(16), dp(8))
        setTextColor(if (on) 0xFF0E1012.toInt() else 0xFFF2F3F5.toInt())
        background = shape(if (on) Color.WHITE else 0xFF262A2F.toInt())
        setOnClickListener { f() }; press(this)
    }
    private fun press(v: View) = v.setOnTouchListener { view, e ->
        val k = if (e.actionMasked == MotionEvent.ACTION_DOWN) .93f else 1f
        if (e.actionMasked != MotionEvent.ACTION_MOVE) view.animate().scaleX(k).scaleY(k).setDuration(110).start()
        false
    }
    private fun iconButton(kind: String, f: () -> Unit) = ImageView(this).apply {
        setImageDrawable(PosterIcon(kind, Color.WHITE, dp(22))); scaleType = ImageView.ScaleType.CENTER
        background = shape(0xFF1D2024.toInt(), 24); layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)); contentDescription = kind
        setOnClickListener { f() }; press(this)
    }
    private fun pill(kind: String, t: String, f: () -> Unit) = chip(t, false, f).apply {
        setCompoundDrawablesRelativeWithIntrinsicBounds(PosterIcon(kind, Color.WHITE, dp(18)), null, null, null); compoundDrawablePadding = dp(8)
    }
    /** Susun tampilan dalam kisi; sisa kolom diisi ruang kosong agar tetap rata. */
    private fun grid(box: LinearLayout, items: List<View>, cols: Int) {
        items.chunked(cols).forEach { part ->
            val r = LinearLayout(this)
            for (i in 0 until cols) r.addView(part.getOrNull(i) ?: View(this), LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            box.addView(r)
        }
    }
    private fun row(box: LinearLayout, names: List<String>, sel: Int, pick: (Int) -> Unit) {
        val cols = when (names.size) { 1 -> 1; 2, 4 -> 2; else -> 3 }
        grid(box, names.mapIndexed { i, n -> chip(n, i == sel) { pick(i); ui() } }, cols)
    }
    private fun slider(box: LinearLayout, name: String, lo: Float, hi: Float, v: Float, set: (Float) -> Unit) {
        val head = LinearLayout(this).apply { setPadding(dp(4), dp(10), dp(4), 0) }
        val value = label("${((v - lo) / (hi - lo) * 100).toInt()}%")
        head.addView(label(name).apply { setTextColor(0xFFF2F3F5.toInt()) }, LinearLayout.LayoutParams(0, -2, 1f)); head.addView(value)
        box.addView(head)
        box.addView(SeekBar(this).apply {
            thumbTintList = ColorStateList.valueOf(Color.WHITE); progressTintList = ColorStateList.valueOf(Color.WHITE)
            max = 1000; progress = ((v - lo) / (hi - lo) * 1000).toInt(); setPadding(dp(14), dp(12), dp(14), dp(12))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) { if (user) { set(lo + (hi - lo) * p / 1000); value.text = "${p / 10}%" } }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }, LinearLayout.LayoutParams(-1, dp(48)))
    }
    private fun tile(name: String, on: Boolean, color: Int, rects: List<FloatArray>, f: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val art = object : View(context) {
            override fun onMeasure(w: Int, h: Int) { val side = MeasureSpec.getSize(w); setMeasuredDimension(side, side * 4 / 5) }
            override fun onDraw(c: Canvas) {
                val q = Paint(Paint.ANTI_ALIAS_FLAG); q.color = color
                val r = dp(18).toFloat()
                c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, q)
                if (on) { q.style = Paint.Style.STROKE; q.strokeWidth = dp(3).toFloat(); q.color = Color.WHITE; val d = dp(2).toFloat(); c.drawRoundRect(d, d, width - d, height - d, r, r, q) }
                q.style = Paint.Style.FILL; q.color = Color.WHITE
                rects.forEach { v ->
                    c.save(); c.translate(width / 2f + (v[0] - 540f) / 1080f * height * .62f, height * (.1f + .8f * v[1] / 1920f)); c.rotate(v[2])
                    val w = height * .075f * v[3]; c.drawRoundRect(-w, -w * 1.35f, w, w * 1.35f, 3f, 3f, q); c.restore()
                }
            }
        }
        addView(art, LinearLayout.LayoutParams(-1, -2))
        addView(label(name).apply { gravity = Gravity.CENTER; if (on) setTextColor(Color.WHITE) }, LinearLayout.LayoutParams(-1, -2))
        setOnClickListener { f(); ui() }
    }
    private fun tiles(box: LinearLayout, items: List<View>) = grid(box, items, 3)
    private fun head(box: LinearLayout, t: String) = box.addView(label(t).apply { textSize = 17f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; setPadding(dp(4), dp(8), 0, dp(6)) })
    private val TABS = listOf("Kanvas", "Latar", "Susun", "Efek", "Teks", "Stiker", "Lagu")
    /** Ketuk alat aktif untuk menutup panel, seperti PixelLab. */
    private fun go(to: Int) {
        android.transition.TransitionManager.beginDelayedTransition(screen, android.transition.AutoTransition().setDuration(220))
        open = to != tab || !open
        if (to != tab) scrollY = 0
        tab = to; if (tab != 1 || !open) brush = 0
        ui(true)
    }
    private fun style(bg: Int, fx: Int, lay: Int, glow: Float, color: Int) {
        engine.backdrop = bg; engine.effect = fx; engine.light = glow; engine.lightColor = color; engine.front = false; engine.arrange(lay)
    }
    private fun shuffle() = style((1..5).random(), (0..4).random(), (0..4).random(), (0..6).random() / 10f, (0..3).random())
    private fun resetAll() = sheet("Atur ulang?", "Susunan dan efek kembali ke awal.", "Atur ulang" to {
        engine.backdrop = 0; engine.effect = 0; engine.light = 0f; engine.vignette = 0f; engine.glass = 1f; engine.caption = ""
        engine.front = true; engine.layout = -1; engine.anim = 1; engine.speed = 4f; engine.shine = true; engine.gyro = true; engine.lightColor = 0
        engine.cover = false; engine.zoom = 1f; engine.posY = 1f; engine.brand = true; engine.captionX = 540f; engine.captionY = .9f; engine.captionSize = 64f
        engine.captionColor = Color.WHITE; engine.captionFont = 0; engine.outline = false; engine.shadow = true; engine.paused = false; engine.panels.forEach { it.reset(); it.sticker = 0 }; ui()
    })
    private fun ui(animate: Boolean = false) {
        (body.findViewWithTag<View>("scroll") as? ScrollView)?.let { if (!animate) scrollY = it.scrollY }
        body.removeAllViews()
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(16)) }
        if (open) {
            val scroll = ScrollView(this).apply { tag = "scroll"; isVerticalScrollBarEnabled = false; background = shape(0xFF181B1E.toInt(), 20); clipToOutline = true; addView(box) }
            body.addView(scroll, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * .32f).toInt()).apply { topMargin = dp(8) })
            scroll.post { scroll.scrollTo(0, scrollY) }
            if (animate) { box.alpha = 0f; box.translationY = dp(28).toFloat(); box.animate().alpha(1f).translationY(0f).setDuration(220).start() }
        }
        val n = engine.selected
        when (tab) {
            0 -> {
                head(box, "Rasio")
                row(box, RATIOS.map { it.first }, ratio) { ratio = it }
                row(box, listOf("Acak gaya", if (engine.paused) "Putar animasi" else "Jeda animasi", "Atur ulang"), -1) {
                    when (it) { 0 -> shuffle(); 1 -> engine.paused = !engine.paused; else -> resetAll() }
                    Unit
                }
                head(box, "Gaya siap")
                val none = emptyList<FloatArray>()
                fun shape(l: Int, count: Int) = List(count) { PosterEngine.place(l, it, count) }
                tiles(box, listOf(
                    tile("Konser", false, PosterEngine.BACKDROPS[1], shape(3, 3)) { style(1, 1, 3, .3f, 0) },
                    tile("Kamar", false, PosterEngine.BACKDROPS[2], shape(3, 2)) { style(2, 2, 3, .3f, 1) },
                    tile("Hujan", false, PosterEngine.BACKDROPS[3], shape(4, 1)) { style(3, 3, 4, .2f, 2) },
                    tile("Kota", false, PosterEngine.BACKDROPS[4], shape(2, 3)) { style(4, 1, 2, .2f, 3) }))
                box.addView(label("Ketuk kartu untuk mengubahnya"))
            }
            1 -> {
                head(box, "Latar")
                val names = listOf("Foto", "Konser", "Kamar", "Hujan", "Kota", "Laut")
                tiles(box, names.mapIndexed { i, s -> tile(s, engine.backdrop == i, if (i == 0) 0xFF22262B.toInt() else PosterEngine.BACKDROPS[i], emptyList()) { engine.backdrop = i; engine.front = i == 0 } })
                row(box, listOf("Unggah gambar"), -1) { pickImage() }
                row(box, listOf("Karakter di atas panel", "Background biasa"), if (engine.front) 0 else 1) { engine.front = it == 0 }
                (status.parent as? ViewGroup)?.removeView(status); box.addView(status)
                row(box, listOf("Atur panel", "Kuas hapus", "Pulihkan"), brush) { brush = it }
                slider(box, "Kuas", 10f, 120f, brushSize) { brushSize = it }
                if (engine.backdrop == 0) {
                row(box, listOf("Utuh", "Penuhi layar"), if (engine.cover) 1 else 0) { engine.cover = it == 1 }
                slider(box, "Zoom", .5f, 3f, engine.zoom) { engine.zoom = it }; slider(box, "Naik turun", 0f, 1f, engine.posY) { engine.posY = it }
                }
            }
            2 -> {
                head(box, "Susunan")
                tiles(box, listOf("Kisi", "Rak", "Menara", "Utama", "Lingkar").mapIndexed { l, s ->
                    tile(s, engine.layout == l, 0xFF22262B.toInt(), List(6) { PosterEngine.place(l, it, 6) }) { engine.arrange(l) } })
                if (n != null) {
                    row(box, listOf("Geser", "Miringkan"), if (tiltMode) 1 else 0) { tiltMode = it == 1 }
                    slider(box, "Miring samping", -65f, 65f, n.ry) { n.ry = it }; slider(box, "Miring atas", -65f, 65f, n.rx) { n.rx = it }
                    slider(box, "Putar", -180f, 180f, n.rz) { n.rz = it }; slider(box, "Ukuran", .4f, 1.6f, n.s) { n.s = it }
                }
            }
            3 -> {
                head(box, "Kaca")
                slider(box, "Kepekatan", .35f, 1f, engine.glass) { engine.glass = it }
                row(box, listOf("Kilap nyala", "Kilap mati"), if (engine.shine) 0 else 1) { engine.shine = it == 0 }
                            head(box, "Cahaya")
                slider(box, "Terang", 0f, 1f, engine.light) { engine.light = it }
                row(box, listOf("Putih", "Senja", "Biru", "Merah muda"), engine.lightColor) { engine.lightColor = it }
                row(box, listOf("Gyro aktif", "Gyro mati"), if (engine.gyro) 0 else 1) { engine.gyro = it == 0 }
                            head(box, "Film"); row(box, listOf("Normal", "Tajam", "Hangat", "Dramatis", "Mono"), engine.effect) { engine.effect = it }
                slider(box, "Vinyet", 0f, 1f, engine.vignette) { engine.vignette = it }
                head(box, "Animasi panel"); row(box, listOf("Diam", "Melayang", "Ayun", "Denyut"), engine.anim) { engine.anim = it }
                slider(box, "Kecepatan", 1f, 8f, engine.speed) { engine.speed = it }
                        }
            4 -> {
                head(box, "Teks")
                box.addView(EditText(this).apply {
                    setText(engine.caption); hint = "Tulis judul poster"; setTextColor(Color.WHITE); setHintTextColor(0xFF777777.toInt()); isSingleLine = true
                    addTextChangedListener(object : android.text.TextWatcher {
                        override fun afterTextChanged(e: android.text.Editable) { engine.caption = e.toString() }
                        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                    })
                })
                slider(box, "Ukuran", 36f, 140f, engine.captionSize) { engine.captionSize = it }
                head(box, "Warna")
                val colors = intArrayOf(-1, 0xFF000000.toInt(), 0xFFFFD23F.toInt(), 0xFFFF4D6D.toInt(), 0xFF5AD1FF.toInt(), 0xFF7CE38B.toInt(), 0xFFB18CFF.toInt())
                val strip = LinearLayout(this)
                colors.forEach { col -> strip.addView(View(this).apply {
                    background = shape(col, 22).apply { setStroke(dp(if (engine.captionColor == col) 3 else 1), if (col == -1) 0xFF5AD1FF.toInt() else Color.WHITE) }
                    setOnClickListener { engine.captionColor = col; ui() }; press(this)
                }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(8) }) }
                box.addView(HorizontalScrollView(this).apply { addView(strip) })
                head(box, "Huruf")
                row(box, listOf("Tebal", "Serif", "Mono", "Ramping"), engine.captionFont) { engine.captionFont = it }
                row(box, listOf("Garis tepi", "Bayangan"), -1) { if (it == 0) engine.outline = !engine.outline else engine.shadow = !engine.shadow; Unit }
                box.addView(label("Seret teks di kanvas untuk memindahkannya"))
                slider(box, "Posisi", 0f, 1f, engine.captionY) { engine.captionY = it }
                row(box, listOf("Logo tampil", "Logo sembunyi"), if (engine.brand) 0 else 1) { engine.brand = it == 0 }
            }
            5 -> if (n != null) {
                head(box, "Stiker panel terpilih"); row(box, listOf("Tanpa", "Bintang", "Hati", "Bunga", "Mahkota", "Petir"), n.sticker) { n.sticker = it }
                row(box, listOf("Kiri atas", "Kanan atas", "Kiri bawah", "Kanan bawah"), n.corner) { n.corner = it }
                row(box, listOf("Pakai di semua panel"), -1) { engine.panels.forEach { it.sticker = n.sticker; it.corner = n.corner } }
            }
            6 -> {
                head(box, "Lagu di poster: ${engine.panels.size} dari ${PosterConfig.MAX_PANEL}")
                box.addView(chip("Tambah lagu dari HP", false) { pick("audio/*", 2) })
                PosterConfig.playlist.forEach { s ->
                    val shown = engine.panels.find { it.song == s }
                    box.addView(pill(if (shown != null) "check" else "plus", s.title) {
                        if (shown != null) { engine.panels.remove(shown); engine.selected = engine.panels.firstOrNull() }
                        else if (!engine.add(s)) Toast.makeText(this, "Maksimal 6 panel", Toast.LENGTH_SHORT).show()
                        if (engine.layout >= 0) engine.arrange(engine.layout)
                        ui()
                    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
                }
            }
        }
        val tabs = LinearLayout(this)
        var active: View? = null
        TABS.forEachIndexed { i, t ->
            val on = i == tab && open
            val color = if (on) 0xFF0E1012.toInt() else 0xFFC3C8CF.toInt()
            val item = TextView(this).apply {
                text = t; textSize = 12f; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(6)); setTextColor(color)
                setCompoundDrawablesWithIntrinsicBounds(null, PosterIcon(t, color, dp(24)), null, null); compoundDrawablePadding = dp(6)
                if (on) background = shape(Color.WHITE, 18)
                setOnClickListener { go(i) }; press(this)
            }
            if (i == tab) active = item
            if (on && animate) { item.scaleX = .8f; item.scaleY = .8f; item.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(android.view.animation.OvershootInterpolator()).start() }
            tabs.addView(item, LinearLayout.LayoutParams(dp(68), dp(66)).apply { marginEnd = dp(4) })
        }
        val strip = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(tabs) }
        body.addView(strip, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        strip.post { active?.let { strip.scrollTo(it.left - (strip.width - it.width) / 2, 0) } }
    }
    private fun saveSheet() = sheet("Simpan poster", "Pilih hasil yang kamu mau.",
        "Simpan ke Galeri" to { savePng(false) },
        "Bagikan" to { savePng(true) },
        "Wallpaper biasa (diam)" to { wallpaperSheet() },
        "Live Wallpaper" to {
            engine.save()
            getSharedPreferences("mivio_live", 0).edit().putLong("applied", System.currentTimeMillis()).apply()
            startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, PosterWallpaper::class.java)))
        })
    /** Wallpaper diam. Memasangnya juga menggantikan live wallpaper di layar yang dipilih. */
    private fun wallpaperSheet() = sheet("Wallpaper biasa", "Pasang di layar mana?",
        "Layar utama" to { setStatic(WallpaperManager.FLAG_SYSTEM) },
        "Layar kunci" to { setStatic(WallpaperManager.FLAG_LOCK) },
        "Keduanya" to { setStatic(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK) })

    private fun setStatic(which: Int) {
        engine.save()
        val screen = android.util.DisplayMetrics()
        @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(screen)
        val out = Bitmap.createBitmap(screen.widthPixels, screen.heightPixels, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val k = max(out.width / 1080f, out.height / 1920f)
        c.translate((out.width - 1080 * k) / 2, (out.height - 1920 * k) / 2); c.scale(k, k)
        val keep = engine.selected
        engine.selected = null; engine.render(c, now()); engine.selected = keep
        val app = applicationContext
        Thread {
            val ok = runCatching { WallpaperManager.getInstance(app).setBitmap(out, null, true, which) != 0 }.getOrDefault(false)
            runOnUiThread { Toast.makeText(app, if (ok) "Wallpaper terpasang" else "Gagal memasang wallpaper", Toast.LENGTH_SHORT).show() }
        }.start()
    }
    private fun savePng(share: Boolean) {
        runCatching {
            val out = Bitmap.createBitmap(1080, RATIOS[ratio].second, Bitmap.Config.ARGB_8888); val keep = engine.selected
            engine.selected = null; draw(Canvas(out), now()); engine.selected = keep
            val v = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "mivio-poster-${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Mivio")
            }
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)!!
            contentResolver.openOutputStream(uri)!!.use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (share) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Bagikan poster"))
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
        engine.backdrop = 0; engine.setImage(b); ui(); status.text = "Memotong subjek…"
        Cutter.cut(b) { cut, msg -> if (engine.source === b) { if (cut != null) engine.cut = cut; status.text = msg } }
    }
    private fun addSong(uri: Uri) {
        val m = MediaMetadataRetriever()
        m.setDataSource(this, uri)
        val cover = m.embeddedPicture?.let { bytes -> File(filesDir, "cover_${uri.hashCode()}").apply { writeBytes(bytes) }.path }
        PosterConfig.playlist.add(0, PosterConfig.Song(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: "Lagu dari HP",
            m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: "Tanpa artis",
            (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 200000L).toInt() / 1000, cover))
        m.release(); engine.add(PosterConfig.playlist[0]); if (engine.layout >= 0) engine.arrange(engine.layout); ui()
    }

    inner class Stage(c: Context) : View(c) {
        private var k = 1f; private var ox = 0f; private var oy = 0f
        private var lx = 0f; private var ly = 0f; private var dist = 0f; private var angle = 0f
        override fun onDraw(c: Canvas) {
            val h = RATIOS[ratio].second; val m = h / 1920f
            val fit = min(width / 1080f, height / h.toFloat())
            val left = (width - 1080 * fit) / 2; val top = (height - h * fit) / 2
            // koordinat sentuh memakai ruang poster 1080x1920
            k = fit * m; ox = left + (1080 - 1080 * m) / 2 * fit; oy = top
            c.save(); c.translate(left, top); c.scale(fit, fit); draw(c, now()); c.restore()
            postInvalidateDelayed(16)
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
                MotionEvent.ACTION_DOWN -> {
                    val hit = engine.hit(x, y, engine.clock(now()))
                    dragText = hit == null && engine.caption.isNotEmpty() && abs(y - (120f + engine.captionY * 1620f - engine.captionSize / 3)) < engine.captionSize
                    if (hit != null) { engine.selected = hit; engine.panels.remove(hit); engine.panels.add(hit) } else if (!dragText) return false
                }
                MotionEvent.ACTION_MOVE -> if (dragText) { engine.captionX = (engine.captionX + x - lx).coerceIn(0f, 1080f); engine.captionY = (engine.captionY + (y - ly) / 1620f).coerceIn(0f, 1f) } else engine.selected?.let { n ->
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
