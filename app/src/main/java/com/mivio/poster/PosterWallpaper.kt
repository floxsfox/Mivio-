package com.mivio.poster

import android.app.WallpaperManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import kotlin.math.max

class PosterWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = Live()
    inner class Live : Engine() {
        private val poster = PosterEngine(this@PosterWallpaper)
        private val tilt = Tilt(this@PosterWallpaper, poster)
        private val handler = Handler(Looper.getMainLooper())
        private var visible = false

        // Lepas sendiri bila pengguna memasang wallpaper lain (Galeri, Pengaturan, atau aplikasi lain).
        // Pemasangan di layar utama sudah ditangani Android; yang perlu dipantau layar kunci,
        // karena di sebagian HP gambar hanya masuk ke sana dan layar utama tetap live.
        private val wm by lazy { WallpaperManager.getInstance(applicationContext) }
        private val prefs by lazy { getSharedPreferences("mivio_live", 0) }
        private var baseLock = 0
        private var ready = false
        private val check = Runnable { releaseIfReplaced() }
        private var listener: WallpaperManager.OnColorsChangedListener? = null
        private fun lockId() = wm.getWallpaperId(WallpaperManager.FLAG_LOCK)

        override fun onCreate(holder: SurfaceHolder) {
            super.onCreate(holder)
            if (isPreview) return
            prefs.edit().remove("applied").apply()
            // tunggu sistem selesai memasang sebelum mencatat keadaan awal
            handler.postDelayed({ baseLock = lockId(); ready = true }, 5000)
            if (Build.VERSION.SDK_INT >= 27) {
                listener = WallpaperManager.OnColorsChangedListener { _, _ -> scheduleCheck() }
                    .also { wm.addOnColorsChangedListener(it, handler) }
            }
        }

        private fun scheduleCheck() { handler.removeCallbacks(check); handler.postDelayed(check, 1500) }

        private fun releaseIfReplaced() {
            if (!ready) return
            val id = lockId()
            if (id <= baseLock) return
            baseLock = id
            // pengguna baru saja memasang ulang poster ini sendiri: jangan dilepas
            val applied = prefs.getLong("applied", 0L)
            prefs.edit().remove("applied").apply()
            if (System.currentTimeMillis() - applied < 60_000) return
            if (wm.wallpaperInfo?.packageName == packageName) runCatching { wm.clear(WallpaperManager.FLAG_SYSTEM) }
        }

        override fun onDestroy() {
            if (Build.VERSION.SDK_INT >= 27) listener?.let { wm.removeOnColorsChangedListener(it) }
            handler.removeCallbacksAndMessages(null)
            super.onDestroy()
        }
        private val frame: Runnable = Runnable { draw() }
        private fun draw() {
            if (!visible) return
            val c = surfaceHolder.lockHardwareCanvas() ?: return
            try {
                val k = max(c.width / 1080f, c.height / 1920f)
                c.translate((c.width - 1080 * k) / 2, (c.height - 1920 * k) / 2); c.scale(k, k)
                poster.render(c, SystemClock.elapsedRealtime() / 1000f)
            } finally { surfaceHolder.unlockCanvasAndPost(c) }
            handler.postDelayed(frame, 33)
        }
        override fun onVisibilityChanged(v: Boolean) {
            visible = v; handler.removeCallbacks(frame)
            if (v && !isPreview) scheduleCheck()
            if (v) { poster.load(); poster.selected = null; tilt.start(); draw() } else tilt.stop()
        }
        override fun onSurfaceDestroyed(h: SurfaceHolder) { visible = false; handler.removeCallbacks(frame); tilt.stop() }
    }
}
