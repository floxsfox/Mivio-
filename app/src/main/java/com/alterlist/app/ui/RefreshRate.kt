package com.alterlist.app.ui

import com.alterlist.app.MainActivity
import kotlin.math.abs

/**
 * Cadangan untuk [PerfDialog]: menerapkan refresh rate layar sesuai level [Perf].
 *
 * Bila MainActivity sudah punya fungsi anggota `aturRefreshRate()`, fungsi anggota itu yang dipakai (di Kotlin anggota
 * selalu menang atas ekstensi). Berkas ini menjaga build tetap lolos bila MainActivity belum memilikinya.
 */
@Suppress("EXTENSION_SHADOWED_BY_MEMBER")
fun MainActivity.aturRefreshRate() {
    @Suppress("DEPRECATION")
    val screen = windowManager.defaultDisplay
    val current = screen.mode
    val modes =
        screen.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
    // level Max mengunci sekitar 60 Hz, selain itu pakai yang tercepat
    val best =
        if (Perf.level >= 4) {
            modes.minByOrNull { abs(it.refreshRate - 60f) }
        } else {
            modes.maxByOrNull { it.refreshRate }
        } ?: return
    window.attributes =
        window.attributes.apply {
            preferredDisplayModeId = best.modeId
            preferredRefreshRate = best.refreshRate
        }
}
