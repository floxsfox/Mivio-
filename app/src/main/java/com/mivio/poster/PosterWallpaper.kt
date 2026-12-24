package com.mivio.poster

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
            if (v) { poster.load(); poster.selected = null; tilt.start(); draw() } else tilt.stop()
        }
        override fun onSurfaceDestroyed(h: SurfaceHolder) { visible = false; handler.removeCallbacks(frame); tilt.stop() }
    }
}
