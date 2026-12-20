package com.alterlist.app.export

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import com.alterlist.app.fx.ColorAudioProcessor
import com.alterlist.app.fx.FxState
import com.alterlist.app.fx.ReverbAudioProcessor
import com.alterlist.app.fx.SpatialAudioProcessor
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Mengubah berkas audio apa pun (Opus, M4A, MP3, ...) menjadi MP3 atau FLAC. Bila [FxState] diberikan, audio lebih dulu
 * melewati mesin efek aplikasi (spasial 3D/8D, reverb, warna suara, lalu kecepatan/nada) sama seperti saat diputar.
 * Equalizer/bass dari sistem Android tidak ikut karena hanya bekerja pada pemutar langsung.
 */
object AudioExporter {
    private interface PcmSink {
        fun write(pcm: ShortArray, frames: Int)

        fun finish()
    }

    private class Mp3Sink(rate: Int, channels: Int, file: File) : PcmSink {
        private val encoder = Mp3Encoder(rate, channels, 320)
        private val output = BufferedOutputStream(FileOutputStream(file), 1 shl 16)

        override fun write(pcm: ShortArray, frames: Int) {
            val buffer = ByteArray(Mp3Encoder.outputSize(frames))
            output.write(buffer, 0, encoder.encode(pcm, frames, buffer))
        }

        override fun finish() {
            val buffer = ByteArray(8192)
            output.write(buffer, 0, encoder.finish(buffer))
            output.close()
        }
    }

    private class FlacSink(rate: Int, channels: Int, file: File, comments: List<String>, cover: ByteArray?) : PcmSink {
        private val encoder = FlacEncoder(file, rate, channels, comments, cover)

        override fun write(pcm: ShortArray, frames: Int) = encoder.write(pcm, frames)

        override fun finish() = encoder.close()
    }

    /** Rantai prosesor efek, urutannya sama dengan PlaybackService. */
    private class Chain(rate: Int, fx: FxState) {
        private val processors = ArrayList<AudioProcessor>()

        init {
            var format = AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT)
            val sonic = SonicAudioProcessor().apply {
                setSpeed(fx.speed)
                setPitch(fx.playbackPitch)
            }
            for (p in listOf<AudioProcessor>(SpatialAudioProcessor(), ReverbAudioProcessor(), ColorAudioProcessor(), sonic)) {
                val configured = runCatching { p.configure(format) }.getOrNull() ?: continue
                if (p.isActive) {
                    format = configured
                    p.flush(AudioProcessor.StreamMetadata.DEFAULT)
                    processors += p
                }
            }
        }

        val isEmpty get() = processors.isEmpty()

        fun process(input: ByteBuffer, emit: (ByteBuffer) -> Unit) = feed(0, input, emit)

        private fun feed(index: Int, buffer: ByteBuffer, emit: (ByteBuffer) -> Unit) {
            if (index == processors.size) {
                emit(buffer)
                return
            }
            val p = processors[index]
            while (buffer.hasRemaining()) {
                p.queueInput(buffer)
                drain(index, emit)
            }
        }

        private fun drain(index: Int, emit: (ByteBuffer) -> Unit) {
            val p = processors[index]
            while (true) {
                val out = p.output
                if (!out.hasRemaining()) break
                feed(index + 1, out, emit)
            }
        }

        fun end(emit: (ByteBuffer) -> Unit) {
            for (i in processors.indices) {
                processors[i].queueEndOfStream()
                drain(i, emit)
            }
        }

        fun release() = processors.forEach { it.reset() }
    }

    @Throws(IOException::class)
    fun convert(
        src: File,
        out: File,
        format: ExportFormat,
        fx: FxState?,
        comments: List<String>,
        cover: ByteArray?,
        onProgress: (Int) -> Unit,
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var sink: PcmSink? = null
        var chain: Chain? = null
        try {
            extractor.setDataSource(src.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                ?: throw IOException("Tidak ada jalur audio")
            extractor.selectTrack(track)
            val inFormat = extractor.getTrackFormat(track)
            val durationUs = if (inFormat.containsKey(MediaFormat.KEY_DURATION)) inFormat.getLong(MediaFormat.KEY_DURATION) else 0L
            codec = MediaCodec.createDecoderByType(inFormat.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(inFormat, null, null, 0)
            codec.start()

            var rate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var float = false
            val tmpMp3 = File(out.parentFile, out.name + ".tmp")
            var outChannels = 2

            fun emit(b: ByteBuffer) {
                val n = b.remaining() / 2
                val pcm = ShortArray(n)
                b.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm)
                b.position(b.limit())
                sink?.write(pcm, n / outChannels)
            }

            fun ensureSink() {
                if (sink != null) return
                outChannels = if (fx != null) 2 else minOf(channels, 2)
                chain = fx?.let { Chain(rate, it) }?.takeIf { !it.isEmpty }
                sink =
                    when (format) {
                        ExportFormat.MP3 -> Mp3Sink(rate, outChannels, tmpMp3)
                        ExportFormat.FLAC -> FlacSink(rate, outChannels, out, comments, cover)
                    }
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var lastPercent = -1
            while (!outputDone) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val n = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    o >= 0 -> {
                        if (info.size > 0) {
                            ensureSink()
                            val raw = codec.getOutputBuffer(o)!!.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                            raw.position(info.offset)
                            raw.limit(info.offset + info.size)
                            val total = if (float) info.size / 4 else info.size / 2
                            val samples = ShortArray(total)
                            if (float) {
                                val fb = raw.asFloatBuffer()
                                for (k in 0 until total) samples[k] = (fb.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                            } else {
                                raw.asShortBuffer().get(samples)
                            }
                            val frames = total / channels
                            // mono -> stereo (untuk efek) dan lebih dari 2 kanal -> dua kanal pertama
                            val pcm =
                                if (channels == outChannels) {
                                    samples
                                } else {
                                    ShortArray(frames * outChannels).also { r ->
                                        for (f in 0 until frames) for (c in 0 until outChannels) r[f * outChannels + c] = samples[f * channels + minOf(c, channels - 1)]
                                    }
                                }
                            val active = chain
                            if (active == null) {
                                sink!!.write(pcm, frames)
                            } else {
                                val bytes = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                                bytes.asShortBuffer().put(pcm)
                                active.process(bytes, ::emit)
                            }
                            if (durationUs > 0) {
                                val percent = (info.presentationTimeUs * 100 / durationUs).toInt().coerceIn(0, 99)
                                if (percent != lastPercent) {
                                    lastPercent = percent
                                    onProgress(percent)
                                }
                            }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                    }
                }
            }
            chain?.end(::emit)
            val finished = sink ?: throw IOException("Audio kosong")
            sink = null
            finished.finish()
            if (format == ExportFormat.MP3) {
                try {
                    com.alterlist.app.download.Id3Tagger.tag(
                        tmpMp3,
                        out,
                        comments.valueOf("TITLE"),
                        comments.valueOf("ARTIST"),
                        comments.valueOf("ALBUMARTIST"),
                        comments.valueOf("ALBUM"),
                        comments.valueOf("COMMENT"),
                        cover,
                    )
                } catch (e: Exception) {
                    tmpMp3.copyTo(out, overwrite = true)
                } finally {
                    tmpMp3.delete()
                }
            }
        } catch (e: Exception) {
            runCatching { sink?.finish() }
            out.delete()
            File(out.parentFile, out.name + ".tmp").delete()
            throw if (e is IOException) e else IOException(e.message ?: "Gagal mengubah format", e)
        } finally {
            chain?.release()
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun List<String>.valueOf(key: String): String? = firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
}
