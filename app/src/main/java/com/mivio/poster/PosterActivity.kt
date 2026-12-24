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
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(chip("‹", false) { close() })
        top.addView(label("Poster lagu").apply { textSize = 20f; setTextColor(Color.WHITE); setPadding(dp(10), 0, 0, 0) }, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(chip("↺", false) { resetAll() })
        top.addView(chip("⇪", false) { savePng(true) }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(6), 0, dp(6), 0) })
        top.addView(chip("Simpan", true) { saveSheet() })
        root.addView(top)
        bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        root.addView(bar)
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body)
        setContentView(root); ui()
    }
    override fun onResume() { super.onResume(); tilt.start() }
    override fun onPause() { super.onPause(); tilt.stop() }
    private val accent = Color.WHITE
    private lateinit var bar: LinearLayout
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
        d.show(); d.window?.setLayout(-1, -2)
    }

    @Deprecated("") override fun onBackPressed() = close()

    private fun label(t: String) = TextView(this).apply { text = t; setTextColor(0xFFAAAAAA.toInt()); setPadding(0, dp(6), 0, dp(4)) }
    private fun chip(t: String, on: Boolean, f: () -> Unit) = TextView(this).apply {
        text = t; gravity = Gravity.CENTER; setPadding(dp(12), dp(9), dp(12), dp(9)); setTextColor(if (on) Color.BLACK else Color.WHITE)
        background = GradientDrawable().apply { setCornerRadius(dp(16).toFloat()); setColor(if (on) Color.WHITE else 0xFF1A1C23.toInt()) }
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

    private fun tile(name: String, on: Boolean, color: Int, rects: List<FloatArray>, f: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, 0, dp(10), 0)
        val icon = object : View(context) {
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
                MotionEvent.ACTION_DOWN -> engine.hit(x, y, engine.clock(now()))?.let { engine.selected = it; engine.panels.remove(it); engine.panels.add(it) } ?: return false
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
