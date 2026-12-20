package com.alterlist.app.export;

import ru.wowa.jump3r.mp3.BitStream;
import ru.wowa.jump3r.mp3.GainAnalysis;
import ru.wowa.jump3r.mp3.ID3Tag;
import ru.wowa.jump3r.mp3.Lame;
import ru.wowa.jump3r.mp3.LameGlobalFlags;
import ru.wowa.jump3r.mp3.Presets;
import ru.wowa.jump3r.mp3.Quantize;
import ru.wowa.jump3r.mp3.QuantizePVT;
import ru.wowa.jump3r.mp3.Reservoir;
import ru.wowa.jump3r.mp3.Takehiro;
import ru.wowa.jump3r.mp3.VBRTag;
import ru.wowa.jump3r.mp3.Version;
import ru.wowa.jump3r.mpg.Common;
import ru.wowa.jump3r.mpg.Interface;
import ru.wowa.jump3r.mpg.MPGLib;

/** Encoder MP3 (LAME versi Java murni, LGPL) untuk PCM 16-bit interleaved. Tanpa tag; tag ditambahkan terpisah. */
public final class Mp3Encoder {
    private final Lame lame;
    private final LameGlobalFlags gfp;
    private final int channels;

    public Mp3Encoder(int sampleRate, int channels, int kbps) {
        this.channels = channels;
        Version ver = new Version();
        GainAnalysis ga = new GainAnalysis();
        VBRTag vbr = new VBRTag();
        Takehiro tak = new Takehiro();
        Common common = new Common();
        Interface intf = new Interface(common);
        MPGLib mpg = new MPGLib(intf, common);
        BitStream bs = new BitStream(ga, mpg, ver, vbr);
        ID3Tag id3 = new ID3Tag(bs, ver);
        Presets presets = new Presets();
        QuantizePVT qupvt = new QuantizePVT(tak);
        Reservoir rv = new Reservoir(bs);
        Quantize qu = new Quantize(bs, rv, qupvt, tak);
        lame = new Lame(ga, bs, presets, qupvt, qu, vbr, ver, id3, mpg);
        id3.setModules(bs, ver);
        tak.setModules(qupvt);
        vbr.setModules(lame, bs, ver);
        gfp = Lame.lame_init();
        gfp.num_channels = channels;
        gfp.in_samplerate = sampleRate;
        gfp.brate = kbps;
        gfp.quality = 5;
        ID3Tag.id3tag_init(gfp);
        gfp.write_id3tag_automatic = false;
        gfp.findReplayGain = false;
        if (lame.lame_init_params(gfp) < 0) throw new IllegalArgumentException("Parameter MP3 tidak didukung");
    }

    /** Ukuran buffer keluaran yang cukup untuk [frames] sampel per kanal. */
    public static int outputSize(int frames) {
        return (int) (1.25 * frames) + 7200;
    }

    public int encode(short[] pcm, int frames, byte[] out) {
        int[] left = new int[frames];
        int[] right = new int[frames];
        if (channels == 2) {
            for (int i = 0; i < frames; i++) {
                left[i] = pcm[2 * i] << 16;
                right[i] = pcm[2 * i + 1] << 16;
            }
        } else {
            for (int i = 0; i < frames; i++) {
                left[i] = pcm[i] << 16;
                right[i] = left[i];
            }
        }
        int n = lame.lame_encode_buffer_int(gfp, left, right, frames, out, 0, out.length);
        if (n < 0) throw new IllegalStateException("Galat encoder MP3: " + n);
        return n;
    }

    public int finish(byte[] out) {
        int n = lame.lame_encode_flush(gfp, out, 0, out.length);
        Lame.lame_close(gfp);
        return Math.max(n, 0);
    }
}
