package com.alterlist.app.export

import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WebM/Opus dari YouTube -> berkas .opus (Ogg) lengkap dengan tag dan sampul. Paket Opus disalin tanpa diubah. */
object OpusRemux {
    /** True bila berhasil. False (dan [dst] dihapus) bila berkas bukan Opus atau gagal dibaca. */
    fun remux(src: File, dst: File, comments: List<String>, cover: ByteArray?): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(src.absolutePath)
            val index = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == "audio/opus" }
                ?: return false
            val format = extractor.getTrackFormat(index)
            extractor.selectTrack(index)
            val head = opusHead(format)
            val preSkip = (head[10].toInt() and 0xFF) or ((head[11].toInt() and 0xFF) shl 8)
            val tags = ArrayList(comments)
            if (cover != null && cover.isNotEmpty()) tags += OggOpusWriter.pictureComment(cover, "image/jpeg")
            val writer = OggOpusWriter(BufferedOutputStream(FileOutputStream(dst), 1 shl 16), head, tags)
            if (format.containsKey(MediaFormat.KEY_DURATION)) writer.setEndGranule(preSkip + format.getLong(MediaFormat.KEY_DURATION) * 48 / 1000)
            val buffer = ByteBuffer.allocate(1 shl 17)
            var packets = 0
            while (true) {
                buffer.clear()
                val n = extractor.readSampleData(buffer, 0)
                if (n < 0) break
                val packet = ByteArray(n)
                System.arraycopy(buffer.array(), buffer.arrayOffset(), packet, 0, n)
                writer.writeAudio(packet, OggOpusWriter.packetSamples(packet))
                packets++
                extractor.advance()
            }
            writer.close()
            if (packets == 0) {
                dst.delete()
                false
            } else {
                true
            }
        } catch (e: Exception) {
            dst.delete()
            false
        } finally {
            extractor.release()
        }
    }

    private fun opusHead(format: MediaFormat): ByteArray {
        format.getByteBuffer("csd-0")?.let { b ->
            val bytes = ByteArray(b.remaining())
            b.duplicate().get(bytes)
            if (bytes.size >= 19 && String(bytes, 0, 8, Charsets.US_ASCII) == "OpusHead") return bytes
        }
        val channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        var preSkip = 312
        format.getByteBuffer("csd-1")?.let { b ->
            if (b.remaining() >= 8) preSkip = (b.duplicate().order(ByteOrder.LITTLE_ENDIAN).getLong() * 48000L / 1_000_000_000L).toInt()
        }
        val h = ByteBuffer.allocate(19).order(ByteOrder.LITTLE_ENDIAN)
        h.put("OpusHead".toByteArray(Charsets.US_ASCII)).put(1).put(channels.toByte()).putShort(preSkip.toShort()).putInt(48000).putShort(0).put(0)
        return h.array()
    }
}
