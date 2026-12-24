package com.alterlist.app.pill

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Lapisan ikon dan lensa kaca untuk bar navigasi Mivio.
 *
 * Mengikuti NavBar milik LiquidGlass.zip (tab, sentuhan: tekan, geser, lepas; pill ActivePill), tapi bar-nya sendiri
 * tidak digambar di sini: kaca gelap bar digambar Compose (MivioNav). Lapisan ini menggambar ikon dan lensa, jadi
 * ikon tidak digambar dua kali di Compose. Ukuran: selebar bar, setinggi 96dp (bar 64dp di tengah, lensa boleh keluar 16dp
 * di atas dan bawah).
 *
 * Semua posisi dalam dp dari tepi kiri lapisan, sama dengan satuan di PillPhysics dan shader.
 */
class MivioPillBar(context: Context) : FrameLayout(context) {

    /** Pasangan ikon: gambar biasa dan gambar terisi saat aktif. */
    class Tab(val ikon: Int, val ikonAktif: Int)

    /** Dipanggil setelah pengguna memilih tab dengan sentuhan. */
    var saatDipilih: ((Int) -> Unit)? = null

    /** Dipanggil bila OpenGL tidak bisa dipakai; pemanggil lalu menampilkan ikon biasa. */
    var saatGagal: (() -> Unit)?
        get() = pill.saatGagal
        set(v) {
            pill.saatGagal = v
        }

    var aktif = -1
        private set

    private val d = resources.displayMetrics.density
    private val pill = ActivePill(context)
    private var tab: List<Tab> = emptyList()
    private var lebarDp = 0f
    private var ditekan = false

    init {
        clipChildren = false
        addView(pill, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun pasangTab(daftar: List<Tab>) {
        if (daftar.size == tab.size && daftar.indices.all { tab[it].ikon == daftar[it].ikon && tab[it].ikonAktif == daftar[it].ikonAktif }) return
        tab = daftar
        lukisIkon()
    }

    /** Dipanggil dari luar (mis. rute berganti). -1 berarti bukan tab utama: pill disembunyikan. */
    fun aturAktif(i: Int) {
        if (i == aktif) return
        aktif = i
        lukisIkon()
        pill.sembunyikan(i < 0)
        if (i >= 0 && tab.isNotEmpty()) pill.lepas(pusat(i))
    }

    // ---- posisi, dalam dp dari tepi kiri ----

    private val lebarTab get() = (lebarDp - PADDING * 2) / tab.size.coerceAtLeast(1)
    private fun pusat(i: Int) = PADDING + lebarTab * i + lebarTab / 2
    private fun jepit(x: Float) = x.coerceIn(pusat(0), pusat(tab.lastIndex))
    private fun terdekat(x: Float) = floor((x - PADDING) / lebarTab).toInt().coerceIn(0, tab.lastIndex)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        lebarDp = w / d
        lukisIkon()
        pill.loncat(if (aktif >= 0 && tab.isNotEmpty()) pusat(aktif) else lebarDp / 2f)
        pill.sembunyikan(aktif < 0)
    }

    private fun lukisIkon() {
        if (width == 0 || tab.isEmpty()) return
        val lebarPx = (lebarDp * pill.dpr).roundToInt()
        val tinggiPx = (TINGGI_TOTAL * pill.dpr).roundToInt()
        val bitmap = Bitmap.createBitmap(lebarPx, tinggiPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val pxPerDp = pill.dpr
        val sisi = (UKURAN_IKON * pxPerDp).roundToInt()
        tab.forEachIndexed { i, t ->
            val aktifIni = i == aktif
            val gambar = ContextCompat.getDrawable(context, if (aktifIni) t.ikonAktif else t.ikon)?.mutate() ?: return@forEachIndexed
            // aktif putih penuh, tidak aktif abu terang, seperti di LiquidGlass.zip
            gambar.setTint(if (aktifIni) 0xFFFFFFFF.toInt() else 0xFFC4C4C6.toInt())
            val kiri = ((pusat(i) - UKURAN_IKON / 2f) * pxPerDp).roundToInt()
            val atas = ((TINGGI_TOTAL / 2f - UKURAN_IKON / 2f) * pxPerDp).roundToInt()
            gambar.setBounds(kiri, atas, kiri + sisi, atas + sisi)
            gambar.draw(canvas)
        }
        pill.pasangIkon(bitmap)
    }

    // ---- sentuhan: tekan, geser, lepas (dari NavBar.onTouchEvent di LiquidGlass.zip) ----

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (tab.isEmpty()) return false
        val x = event.x / d
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val y = event.y / d
                if (y < SISA_ATAS || y > SISA_ATAS + TINGGI_BAR || x < 0f || x > lebarDp) return false
                ditekan = true
                parent?.requestDisallowInterceptTouchEvent(true)
                pill.sembunyikan(false)
                pill.tekan(jepit(x))
            }
            MotionEvent.ACTION_MOVE -> if (ditekan) pill.geser(jepit(x))
            MotionEvent.ACTION_UP -> if (ditekan) {
                ditekan = false
                val pilih = terdekat(x)
                aktif = pilih
                lukisIkon()
                pill.sembunyikan(false)
                pill.lepas(pusat(pilih))
                saatDipilih?.invoke(pilih)
            }
            MotionEvent.ACTION_CANCEL -> {
                ditekan = false
                if (aktif >= 0) pill.lepas(pusat(aktif)) else pill.sembunyikan(true)
            }
        }
        return true
    }

    companion object {
        const val PADDING = 8f        // padding kiri dan kanan di dalam bar
        const val TINGGI_BAR = 64f
        const val TINGGI_TOTAL = 96f  // tinggi lapisan: lensa boleh keluar dari bar
        const val SISA_ATAS = 16f     // jarak tepi atas bar dari tepi atas lapisan
        const val UKURAN_IKON = 25f
    }
}
