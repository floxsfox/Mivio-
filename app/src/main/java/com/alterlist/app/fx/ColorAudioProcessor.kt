package com.alterlist.app.fx

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Efek warna suara tambahan (menu Efek suara > Efek lain), semuanya satu rantai di sini:
 *  - Lo-fi: low-pass, sample-rate dikurangi, bit dikurangi, plus derak piringan hitam;
 *  - Muffled: low-pass dalam, suara seperti dari balik dinding;
 *  - Echo: gema berulang (jeda ~0,33 dtk) yang makin gelap tiap pantulan;
 *  - Loudness: penguat volume dengan pembatas lembut supaya tidak pecah.
 * Bila semua nol, audio dilewatkan apa adanya. Format selain PCM 16-bit stereo dilewati.
 */
class ColorAudioProcessor : BaseAudioProcessor() {
    private var rate = 44100
    private var active = false

    private val loL = OnePole()
    private val loR = OnePole()
    private val muL1 = OnePole()
    private val muL2 = OnePole()
    private val muR1 = OnePole()
    private val muR2 = OnePole()
    private val fbL = OnePole()
    private val fbR = OnePole()
    private var echoL = DelayLine(2)
    private var echoR = DelayLine(2)
    private var holdL = 0f
    private var holdR = 0f
    private var holdCount = 0
    private var crackle = 0f
    private var rng = 12345

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount != 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        rate = inputAudioFormat.sampleRate
        echoL = DelayLine((rate * 0.7f).toInt())
        echoR = DelayLine((rate * 0.7f).toInt())
        active = false
        return inputAudioFormat
    }

    private fun clearStates() {
        loL.clear()
        loR.clear()
        muL1.clear()
        muL2.clear()
        muR1.clear()
        muR2.clear()
        fbL.clear()
        fbR.clear()
        echoL.clear()
        echoR.clear()
        holdL = 0f
        holdR = 0f
        holdCount = 0
        crackle = 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val fx = AudioFx.state.value
        val loud = fx.loudness
        val lofi = fx.lofi
        val echo = fx.echo
        val muffle = fx.muffle

        if (loud <= 0.001f && lofi <= 0.001f && echo <= 0.001f && muffle <= 0.001f) {
            if (active) {
                clearStates()
                active = false
            }
            out.put(inputBuffer)
            out.flip()
            return
        }
        active = true

        val gain = 1f + 1.3f * loud
        val muffleOn = muffle > 0.001f
        val muffleA = if (muffleOn) Dsp.lpCoef(18000f * 0.045f.pow(muffle), rate) else 1f
        val lofiOn = lofi > 0.001f
        val lofiA = Dsp.lpCoef(14000f - 11000f * lofi, rate)
        val hold = 1 + (3f * lofi).toInt()
        val q = 2f.pow(15f - 8f * lofi)
        val lofiMix = min(1f, lofi * 1.5f)
        val echoOn = echo > 0.001f
        val delay = rate * 0.33f
        val wet = echo * 0.6f
        val fb = 0.25f + 0.35f * echo

        val frames = size / 4
        var pos = inputBuffer.position()
        for (i in 0 until frames) {
            var l = inputBuffer.getShort(pos) / 32768f
            var r = inputBuffer.getShort(pos + 2) / 32768f
            pos += 4

            if (lofiOn) {
                val fl = loL.lowpass(l, lofiA)
                val fr = loR.lowpass(r, lofiA)
                if (holdCount <= 0) {
                    holdL = fl
                    holdR = fr
                    holdCount = hold
                }
                holdCount--
                var cl = (holdL * q).roundToInt() / q
                var cr = (holdR * q).roundToInt() / q
                // derak piringan hitam: impuls acak yang cepat memudar
                rng = rng * 1664525 + 1013904223
                val n = ((rng ushr 8) and 0xFFFF) / 65536f
                if (n < 0.00035f * lofi) crackle = 0.03f + 0.05f * (((rng ushr 3) and 7) / 7f) * lofi
                val c = if ((rng and 1) == 0) crackle else -crackle
                crackle *= 0.85f
                cl += c
                cr += c
                l += (cl - l) * lofiMix
                r += (cr - r) * lofiMix
            }
            if (muffleOn) {
                l = muL2.lowpass(muL1.lowpass(l, muffleA), muffleA)
                r = muR2.lowpass(muR1.lowpass(r, muffleA), muffleA)
            }
            if (echoOn) {
                val el = echoL.read(delay)
                val er = echoR.read(delay)
                echoL.write(l + fbL.lowpass(el, 0.45f) * fb)
                echoR.write(r + fbR.lowpass(er, 0.45f) * fb)
                l += el * wet
                r += er * wet
            }
            if (loud > 0.001f) {
                l = Dsp.softLimit(l * gain)
                r = Dsp.softLimit(r * gain)
            }
            out.putShort((l.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
            out.putShort((r.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
        }
        inputBuffer.position(pos)
        // sisa byte (bila ada) disalin apa adanya supaya panjang keluaran = panjang masukan
        out.put(inputBuffer)
        out.flip()
    }

    override fun onFlush() {
        clearStates()
        active = false
    }

    override fun onReset() {
        clearStates()
        active = false
    }
}
