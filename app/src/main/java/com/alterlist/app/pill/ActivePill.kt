// Disalin dari LiquidGlass.zip (pill aktif / lensa kaca). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.pill

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import android.view.TextureView
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pill aktif. Lapisan transparan di atas bar yang digambar di thread sendiri.
 * Posisi x dalam dp, dihitung dari tepi dalam bar.
 */
class ActivePill(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private val kepadatan = resources.displayMetrics.density

    /** Piksel buffer per dp, dibatasi 3 seperti di HTML. */
    val dpr = min(kepadatan, 3f)

    private var utas: HandlerThread? = null
    private var handler: Handler? = null

    // Saat thread GL hidup, semua di bawah ini hanya disentuh dari thread itu.
    private val fisika = PillPhysics()
    private var renderer: PillRenderer? = null
    private var ikon: Bitmap? = null
    private var berjalan = false
    private var terakhir = 0L

    /** [Mivio] dipanggil di thread utama bila OpenGL tidak bisa dipakai di perangkat ini; pemanggil menampilkan ikon biasa. */
    var saatGagal: (() -> Unit)? = null
    private var gagal = false
    private val utama = Handler(android.os.Looper.getMainLooper())

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            val r = renderer
            if (r == null) {
                berjalan = false
                return
            }
            val n = if (terakhir == 0L) 1f else ((frameTimeNanos - terakhir) / 16_666_667f).coerceIn(0.25f, 2f)
            terakhir = frameTimeNanos
            val lanjut = fisika.langkah(n)
            r.gambar(fisika)
            if (lanjut) Choreographer.getInstance().postFrameCallback(this) else berjalan = false
        }
    }

    init {
        isOpaque = false
        surfaceTextureListener = this
    }

    fun loncat(x: Float) = diThreadGl { fisika.loncat(x) }

    fun tekan(x: Float) = diThreadGl {
        fisika.ditekan = true
        fisika.target = x
    }

    fun geser(x: Float) = diThreadGl { fisika.target = x }

    /** [Mivio] sembunyikan atau tampilkan pill (ikon tetap tampil). */
    fun sembunyikan(ya: Boolean) = diThreadGl { fisika.tersembunyi = ya }

    fun lepas(x: Float) = diThreadGl {
        fisika.ditekan = false
        fisika.target = x
    }

    fun pasangIkon(bitmap: Bitmap) = diThreadGl {
        ikon = bitmap
        renderer?.unggahIkon(bitmap)
    }

    private fun diThreadGl(aksi: () -> Unit) {
        val h = handler
        if (h == null) {
            aksi()
        } else {
            h.post {
                aksi()
                mintaFrame()
            }
        }
    }

    private fun mintaFrame() {
        if (!berjalan && renderer != null) {
            berjalan = true
            terakhir = 0L
            Choreographer.getInstance().postFrameCallback(frame)
        }
    }

    /** Atur ukuran buffer dulu, baru renderer dibuat (sekali) di thread GL. */
    private fun aturBuffer(st: SurfaceTexture, lebar: Int, tinggi: Int) {
        val lebarPx = (lebar / kepadatan * dpr).roundToInt()
        val tinggiPx = (tinggi / kepadatan * dpr).roundToInt()
        st.setDefaultBufferSize(lebarPx, tinggiPx)
        handler?.post {
            if (gagal) return@post
            try {
                val r = renderer ?: PillRenderer(st).also { baru ->
                    renderer = baru
                    ikon?.let(baru::unggahIkon)
                }
                r.ukuran(lebarPx, tinggiPx, lebar / kepadatan, tinggi / kepadatan, dpr)
                mintaFrame()
            } catch (e: Throwable) {
                // [Mivio] EGL/shader gagal: jangan crash, minta tampilan cadangan
                gagal = true
                renderer = null
                utama.post { saatGagal?.invoke() }
            }
        }
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
        val baru = HandlerThread("pill-gl").apply { start() }
        utas = baru
        handler = Handler(baru.looper)
        aturBuffer(st, width, height)
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
        aturBuffer(st, width, height)
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        handler?.post {
            Choreographer.getInstance().removeFrameCallback(frame)
            berjalan = false
            renderer?.lepas()
            renderer = null
        }
        utas?.quitSafely()
        utas?.join()
        utas = null
        handler = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}
