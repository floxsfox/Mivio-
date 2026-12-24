// Disalin dari LiquidGlass.zip (pill aktif / lensa kaca). Perubahan dari aslinya ditandai "[Mivio]".
package com.alterlist.app.pill

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Menggambar pill kaca. Semua fungsi harus dipanggil dari thread GL yang sama. */
internal class PillRenderer(surfaceTexture: SurfaceTexture) {
    private val egl = EglWindow(surfaceTexture)
    private val program = buatProgram()

    private val uSize = lokasi("size")
    private val uPusat = lokasi("c")
    private val uSetengah = lokasi("hs")
    private val uDpr = lokasi("dpr")
    private val uAktivasi = lokasi("p")

    private var tinggiDp = 0f

    init {
        GLES20.glUseProgram(program)

        // satu segitiga besar yang menutup seluruh layar
        val titik = ByteBuffer.allocateDirect(6 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        titik.put(floatArrayOf(-1f, -1f, 3f, -1f, -1f, 3f)).position(0)
        val buffer = IntArray(1)
        GLES20.glGenBuffers(1, buffer, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer[0])
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, 6 * 4, titik, GLES20.GL_STATIC_DRAW)
        val a = GLES20.glGetAttribLocation(program, "a")
        GLES20.glEnableVertexAttribArray(a)
        GLES20.glVertexAttribPointer(a, 2, GLES20.GL_FLOAT, false, 0, 0)

        val tekstur = IntArray(1)
        GLES20.glGenTextures(1, tekstur, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tekstur[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    }

    fun ukuran(lebarPx: Int, tinggiPx: Int, lebarDp: Float, tinggiDp: Float, dpr: Float) {
        this.tinggiDp = tinggiDp
        GLES20.glViewport(0, 0, lebarPx, tinggiPx)
        GLES20.glUniform2f(uSize, lebarDp, tinggiDp)
        GLES20.glUniform1f(uDpr, dpr)
    }

    /** Ikon masuk sebagai tekstur supaya ikut dibiaskan kaca. */
    fun unggahIkon(bitmap: Bitmap) {
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
    }

    fun gambar(fisika: PillPhysics) {
        GLES20.glUniform2f(uPusat, fisika.pusatX, tinggiDp / 2f)
        // [Mivio] pill disembunyikan dengan ukuran hampir nol (ikon tetap digambar)
        if (fisika.tersembunyi) GLES20.glUniform2f(uSetengah, 0.01f, 0.01f) else GLES20.glUniform2f(uSetengah, fisika.setengahLebar, fisika.setengahTinggi)
        GLES20.glUniform1f(uAktivasi, fisika.aktivasi)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 3)
        egl.tampilkan()
    }

    fun lepas() = egl.lepas()

    private fun lokasi(nama: String) = GLES20.glGetUniformLocation(program, nama)

    private fun buatProgram(): Int {
        val program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, kompilasi(GLES20.GL_VERTEX_SHADER, PillShader.VERTEX))
        GLES20.glAttachShader(program, kompilasi(GLES20.GL_FRAGMENT_SHADER, PillShader.FRAGMENT))
        GLES20.glLinkProgram(program)
        val status = IntArray(1)
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
        check(status[0] != 0) { "Link shader gagal: " + GLES20.glGetProgramInfoLog(program) }
        return program
    }

    private fun kompilasi(jenis: Int, kode: String): Int {
        val shader = GLES20.glCreateShader(jenis)
        GLES20.glShaderSource(shader, kode)
        GLES20.glCompileShader(shader)
        val status = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { "Kompilasi shader gagal: " + GLES20.glGetShaderInfoLog(shader) }
        return shader
    }
}
