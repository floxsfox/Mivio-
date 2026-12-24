// Disalin dari LiquidGlass.zip (pill aktif / lensa kaca). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.pill

import kotlin.math.pow
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Gerak pill. Satuan dp (setara px di CSS).
 * Satu langkah() = satu frame layar, sama seperti requestAnimationFrame di versi HTML.
 */
class PillPhysics {
    var target = 0f
    var ditekan = false

    /** [Mivio] true saat halaman bukan salah satu tab utama: pill tidak digambar. */
    var tersembunyi = false

    private var depan = 0f   // ujung depan, bergerak cepat
    private var j = 0f       // regangan kenyal
    private var jv = 0f

    private var ekor = 0f    // ekor yang menyusul pelan

    /** Seberapa aktif kacanya, 0 sampai 1. */
    var aktivasi = 0f
        private set

    var pusatX = 0f
        private set
    var setengahLebar = 40f
        private set
    var setengahTinggi = 26f
        private set

    /** Pindah langsung tanpa animasi. */
    fun loncat(x: Float) {
        target = x
        depan = x
        ekor = x
    }

    /** @return true kalau masih perlu frame berikutnya. */
    fun langkah(n: Float): Boolean {
        // n = lama frame dalam satuan frame 60 Hz, supaya gerak sama di layar berapa pun
        fun ikut(k: Float) = 1f - (1f - k).pow(n)
        val lama = depan
        depan += (target - depan) * ikut(if (ditekan) 0.34f else 0.2f)
        val v = (depan - lama) / n
        ekor += (depan - ekor) * ikut(0.16f)

        val regang = min(abs(depan - ekor), 42f)
        val tujuan = min(1f, abs(v) / 3f + (if (ditekan) 0.55f else 0f))
        aktivasi += (tujuan - aktivasi) * ikut(if (abs(v) > 0.3f || ditekan) 0.25f else 0.09f)
        jv += (regang - j) * 0.22f * n
        jv *= 0.78f.pow(n)
        j += jv * n

        val p = aktivasi
        pusatX = (depan + ekor) / 2f
        setengahLebar = max(34f, 40f + p * 9f + j * 0.55f)
        setengahTinggi = min(42f, 26f + p * 13f - j * 0.08f)

        return ditekan ||
            abs(target - depan) + abs(depan - ekor) > 0.1f ||
            abs(j) + abs(jv) > 0.05f ||
            p > 0.005f
    }
}
