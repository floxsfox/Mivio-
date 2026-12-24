// Disalin dari LiquidGlass.zip (pill aktif / lensa kaca). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.pill

import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig

/** Konteks OpenGL ES 2 di atas SurfaceTexture, latar tembus pandang. */
internal class EglWindow(surfaceTexture: SurfaceTexture) {
    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val context: android.opengl.EGLContext
    private val surface: android.opengl.EGLSurface

    init {
        val versi = IntArray(2)
        check(EGL14.eglInitialize(display, versi, 0, versi, 1)) { "eglInitialize gagal" }

        val atribut = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_NONE,
        )
        val pilihan = arrayOfNulls<EGLConfig>(1)
        val jumlah = IntArray(1)
        check(EGL14.eglChooseConfig(display, atribut, 0, pilihan, 0, 1, jumlah, 0) && jumlah[0] > 0) {
            "Konfigurasi EGL tidak ada"
        }
        val config = pilihan[0]

        context = EGL14.eglCreateContext(
            display, config, EGL14.EGL_NO_CONTEXT,
            intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0,
        )
        surface = EGL14.eglCreateWindowSurface(display, config, surfaceTexture, intArrayOf(EGL14.EGL_NONE), 0)
        check(EGL14.eglMakeCurrent(display, surface, surface, context)) { "eglMakeCurrent gagal" }
    }

    fun tampilkan() {
        EGL14.eglSwapBuffers(display, surface)
    }

    fun lepas() {
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, surface)
        EGL14.eglDestroyContext(display, context)
        // Display dipakai bersama sistem dan pill lain, jadi tidak di-terminate.
    }
}
