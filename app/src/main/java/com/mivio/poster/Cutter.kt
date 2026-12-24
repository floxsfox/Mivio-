package com.mivio.poster

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions

/** Pemisah subjek on-device (ML Kit). Tepi dihaluskan dari confidence mask. */
object Cutter {
    fun cut(src: Bitmap, done: (Bitmap?, String) -> Unit) {
        val seg = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundConfidenceMask().build())
        seg.process(InputImage.fromBitmap(src, 0))
            .addOnSuccessListener { r ->
                val mask = r.foregroundConfidenceMask
                if (mask == null) { done(null, "Subjek tidak ditemukan"); return@addOnSuccessListener }
                val w = src.width; val h = src.height; val px = IntArray(w * h)
                src.getPixels(px, 0, w, 0, 0, w, h); mask.rewind()
                for (i in px.indices) {
                    val t = ((mask.get() - .3f) / .4f).coerceIn(0f, 1f)
                    val a = (t * t * (3 - 2 * t) * 255).toInt()
                    px[i] = (px[i] and 0xFFFFFF) or (a shl 24)
                }
                done(Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).copy(Bitmap.Config.ARGB_8888, true), "Selesai. Rapikan dengan kuas bila perlu.")
            }
            .addOnFailureListener { done(null, "Model belum siap. Pastikan internet aktif, lalu coba lagi.") }
    }
}
