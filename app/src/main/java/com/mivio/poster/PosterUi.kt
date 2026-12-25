package com.mivio.poster

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.*
import android.widget.*
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Ikon garis di kisi 24x24, digambar sendiri supaya tajam di semua ponsel. */
class PosterIcon(private val kind: String, private val color: Int, private val size: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.9f; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    override fun getIntrinsicWidth() = size
    override fun getIntrinsicHeight() = size
    override fun draw(c: Canvas) {
        p.color = color; p.style = Paint.Style.STROKE
        c.save(); c.translate(bounds.left.toFloat(), bounds.top.toFloat()); c.scale(bounds.width() / 24f, bounds.height() / 24f)
        fun line(vararg v: Float) { val q = Path(); q.moveTo(v[0], v[1]); for (i in 2 until v.size step 2) q.lineTo(v[i], v[i + 1]); c.drawPath(q, p) }
        fun box(l: Float, t: Float, r: Float, b: Float, k: Float = 2f) = c.drawRoundRect(RectF(l, t, r, b), k, k, p)
        fun fill() { p.style = Paint.Style.FILL }
        when (kind) {
            "save" -> { line(12f, 3f, 12f, 15f); line(7f, 10f, 12f, 15f, 17f, 10f); line(5f, 20f, 19f, 20f) }
            "check" -> line(5f, 12f, 10f, 17f, 19f, 7f)
            "plus" -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            "back" -> line(15f, 4f, 7f, 12f, 15f, 20f)
            "reset" -> { c.drawArc(RectF(4f, 4f, 20f, 20f), -60f, 300f, false, p); line(4f, 4f, 5f, 9f, 10f, 8f) }
            "share" -> { line(12f, 15f, 12f, 3f); line(8f, 7f, 12f, 3f, 16f, 7f); line(8f, 11f, 5f, 11f, 5f, 21f, 19f, 21f, 19f, 11f, 16f, 11f) }
            "shuffle" -> { line(3f, 7f, 7f, 7f, 16f, 17f, 21f, 17f); line(3f, 17f, 7f, 17f, 16f, 7f, 21f, 7f); line(18f, 4f, 21f, 7f, 18f, 10f); line(18f, 14f, 21f, 17f, 18f, 20f) }
            "pause" -> { fill(); box(6f, 5f, 10f, 19f, 1f); box(14f, 5f, 18f, 19f, 1f) }
            "play" -> { fill(); line(7f, 4f, 20f, 12f, 7f, 20f, 7f, 4f) }
            "ratio", "Kanvas" -> box(7f, 3f, 17f, 21f)
            "Latar" -> { box(3f, 4f, 21f, 20f, 3f); c.drawCircle(9f, 10f, 1.8f, p); line(5f, 19f, 14f, 12f, 21f, 17f) }
            "Susun" -> { box(3f, 3f, 10f, 10f); box(14f, 3f, 21f, 10f); box(3f, 14f, 10f, 21f); box(14f, 14f, 21f, 21f) }
            "Kaca" -> { line(12f, 3f, 21f, 8f, 12f, 13f, 3f, 8f, 12f, 3f); line(3f, 12f, 12f, 17f, 21f, 12f); line(3f, 16f, 12f, 21f, 21f, 16f) }
            "Cahaya", "Efek" -> { c.drawCircle(12f, 12f, 4f, p); for (i in 0 until 8) { val a = i * 0.7854f; line(12f + cos(a) * 7.5f, 12f + sin(a) * 7.5f, 12f + cos(a) * 9.5f, 12f + sin(a) * 9.5f) } }
            "Film" -> { c.drawCircle(12f, 12f, 9f, p); fill(); c.drawArc(RectF(3f, 3f, 21f, 21f), -90f, 180f, true, p) }
            "Teks" -> { line(5f, 7f, 5f, 4f, 19f, 4f, 19f, 7f); line(12f, 4f, 12f, 20f); line(9f, 20f, 15f, 20f) }
            "Stiker" -> line(14f, 21f, 4f, 21f, 4f, 3f, 20f, 3f, 20f, 15f, 14f, 21f, 14f, 15f, 20f, 15f)
            "Lagu" -> { line(9f, 18f, 9f, 5f, 19f, 3f, 19f, 16f); c.drawCircle(6.5f, 18f, 2.5f, p); c.drawCircle(16.5f, 16f, 2.5f, p) }
        }
        c.restore()
    }
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(f: ColorFilter?) {}
    @Deprecated("") override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** Area kategori: geser kiri/kanan untuk pindah. Geseran yang dimulai di slider diabaikan. */
class SwipeBox(c: Context, private val onSwipe: (Int) -> Unit) : FrameLayout(c) {
    private var x0 = 0f; private var y0 = 0f; private var blocked = false
    private val slop = ViewConfiguration.get(c).scaledTouchSlop * 2
    private fun onSlider(v: View, x: Float, y: Float): Boolean {
        val r = Rect()
        if (v is SeekBar) return v.getGlobalVisibleRect(r) && r.contains(x.toInt(), y.toInt())
        return v is ViewGroup && (0 until v.childCount).any { onSlider(v.getChildAt(it), x, y) }
    }
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; blocked = onSlider(this, x0, y0) }
            MotionEvent.ACTION_MOVE -> return !blocked && abs(e.rawX - x0) > slop && abs(e.rawX - x0) > abs(e.rawY - y0) * 1.5f
        }
        return false
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && !blocked && abs(e.rawX - x0) > slop * 2) onSwipe(if (e.rawX < x0) 1 else -1)
        return true
    }
}
