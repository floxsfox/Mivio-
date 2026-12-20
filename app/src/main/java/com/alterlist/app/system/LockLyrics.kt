package com.alterlist.app.system

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.alterlist.app.AlterApp
import com.alterlist.app.ui.AlterTheme
import com.alterlist.app.ui.LockLyricsScreen

/**
 * Lirik di layar kunci (Fitur debug). Saat layar mati dan musik sedang diputar, halaman [LockLyricsActivity] diluncurkan
 * supaya begitu layar menyala, lirik bergerak dan vinyl (mode landscape) tampil di atas layar kunci. Membuka kunci
 * (geser ke atas lalu PIN / sidik jari) menutupnya.
 *
 * Android membatasi aplikasi latar belakang membuka halaman, jadi fitur ini memerlukan izin "Tampil di atas aplikasi
 * lain" (sudah dipakai Dynamic Bar) dan menaruh satu jendela transparan 1 piksel selama aktif.
 */
object LockLyricsController {
    private var receiver: BroadcastReceiver? = null
    private var anchor: View? = null

    fun sync(context: Context) {
        val app = context.applicationContext
        val on = AlterApp.instance.settings.state.value.lockLyrics && Settings.canDrawOverlays(app)
        if (on) register(app) else unregister(app)
    }

    private fun register(app: Context) {
        if (receiver != null) return
        val r =
            object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    when (i.action) {
                        Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON -> launch(c)
                        Intent.ACTION_USER_PRESENT -> LockLyricsActivity.finishIfShowing()
                    }
                }
            }
        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }
        app.registerReceiver(r, filter)
        receiver = r
        addAnchor(app)
    }

    private fun unregister(app: Context) {
        receiver?.let { runCatching { app.unregisterReceiver(it) } }
        receiver = null
        removeAnchor(app)
    }

    private fun launch(c: Context) {
        val st = AlterApp.instance.settings.state.value
        if (!st.lockLyrics) return
        // hanya saat musik sedang diputar
        if (!AlterApp.instance.player.state.value.isPlaying) return
        try {
            c.startActivity(
                Intent(c, LockLyricsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            )
        } catch (e: Exception) {
            // diblokir sistem (mis. izin overlay dicabut): dilewati, tidak perlu mengganggu pengguna
        }
    }

    /** Jendela transparan 1 piksel: membuat sistem menganggap aplikasi punya jendela tampil, sehingga boleh membuka halaman dari latar belakang. */
    private fun addAnchor(app: Context) {
        if (anchor != null) return
        runCatching {
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val v = View(app)
            val lp =
                WindowManager.LayoutParams(
                    1,
                    1,
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT,
                ).apply { gravity = Gravity.TOP or Gravity.START }
            wm.addView(v, lp)
            anchor = v
        }
    }

    private fun removeAnchor(app: Context) {
        val v = anchor ?: return
        runCatching { (app.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) }
        anchor = null
    }
}

class LockLyricsActivity : ComponentActivity() {
    companion object {
        @Volatile private var current: LockLyricsActivity? = null

        fun finishIfShowing() {
            current?.finishAndRemoveTask()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // layar penuh: bar sistem disembunyikan, muncul sebentar bila diusap dari tepi
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                it.hide(WindowInsets.Type.systemBars())
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
        current = this
        setContent { AlterTheme { LockLyricsScreen(onUnlock = ::unlock) } }
    }

    override fun onResume() {
        super.onResume()
        // sudah tidak terkunci (mis. layar dinyalakan tanpa kunci): tidak ada gunanya menutupi layar
        val km = getSystemService(KeyguardManager::class.java)
        if (!km.isKeyguardLocked) finishAndRemoveTask()
    }

    private fun unlock() {
        val km = getSystemService(KeyguardManager::class.java)
        km.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    finishAndRemoveTask()
                }
            },
        )
    }

    override fun onDestroy() {
        if (current === this) current = null
        super.onDestroy()
    }
}
