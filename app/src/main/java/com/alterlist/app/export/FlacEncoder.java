package com.alterlist.app.export;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Encoder FLAC 16-bit (prediktor tetap orde 0-4 + Rice), tanpa kehilangan kualitas. Header diisi di akhir. */
public final class FlacEncoder implements Closeable {
    private static final int BLOCK = 4096;
    private final RandomAccessFile file;
    private final int sampleRate;
    private final int channels;
    private final int[][] block;
    private int filled = 0;
    private long frameNumber = 0;
    private long totalSamples = 0;
    private final MessageDigest md5;
    private final long streamInfoPos = 8; // setelah "fLaC" (4) + judul blok (4)
    private final BitOut bits = new BitOut();

    public FlacEncoder(File out, int sampleRate, int channels, List<String> comments, byte[] cover) throws IOException {
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.block = new int[channels][BLOCK];
        try {
            md5 = MessageDigest.getInstance("MD5");
        } catch (Exception e) {
            throw new IOException(e);
        }
        file = new RandomAccessFile(out, "rw");
        file.setLength(0);
        file.write(new byte[] {'f', 'L', 'a', 'C'});
        writeBlockHeader(0, 34, false);
        file.write(new byte[34]); // STREAMINFO diisi saat selesai
        ByteArrayOutputStream vc = new ByteArrayOutputStream();
        byte[] vendor = "Alterlist".getBytes(StandardCharsets.UTF_8);
        le32(vc, vendor.length);
        vc.write(vendor);
        le32(vc, comments.size());
        for (String c : comments) {
            byte[] b = c.getBytes(StandardCharsets.UTF_8);
            le32(vc, b.length);
            vc.write(b);
        }
        writeBlockHeader(4, vc.size(), cover == null);
        file.write(vc.toByteArray());
        if (cover != null) {
            ByteArrayOutputStream pic = new ByteArrayOutputStream();
            byte[] mime = "image/jpeg".getBytes(StandardCharsets.UTF_8);
            be32(pic, 3);
            be32(pic, mime.length);
            pic.write(mime);
            be32(pic, 0);
            be32(pic, 0);
            be32(pic, 0);
            be32(pic, 16);
            be32(pic, 0);
            be32(pic, cover.length);
            pic.write(cover);
            writeBlockHeader(6, pic.size(), true);
            file.write(pic.toByteArray());
        }
    }

    private void writeBlockHeader(int type, int length, boolean last) throws IOException {
        file.write((last ? 0x80 : 0) | type);
        file.write(length >> 16);
        file.write(length >> 8);
        file.write(length);
    }

    private static void le32(ByteArrayOutputStream o, int v) {
        o.write(v);
        o.write(v >> 8);
        o.write(v >> 16);
        o.write(v >> 24);
    }

    private static void be32(ByteArrayOutputStream o, int v) {
        o.write(v >> 24);
        o.write(v >> 16);
        o.write(v >> 8);
        o.write(v);
    }

    /** Tulis [frames] sampel per kanal dari PCM 16-bit interleaved. */
    public void write(short[] pcm, int frames) throws IOException {
        byte[] raw = new byte[frames * channels * 2];
        for (int i = 0; i < frames * channels; i++) {
            raw[2 * i] = (byte) pcm[i];
            raw[2 * i + 1] = (byte) (pcm[i] >> 8);
        }
        md5.update(raw);
        for (int i = 0; i < frames; i++) {
            for (int c = 0; c < channels; c++) block[c][filled] = pcm[i * channels + c];
            if (++filled == BLOCK) flushBlock();
        }
    }

    private void flushBlock() throws IOException {
        if (filled == 0) return;
        int n = filled;
        bits.reset();
        bits.put(0xFFF8, 16);
        bits.put(0x7, 4); // ukuran blok 16-bit di akhir header
        bits.put(0x0, 4); // laju sampel dari STREAMINFO
        bits.put(channels - 1, 4);
        bits.put(0x4, 3); // 16-bit
        bits.put(0, 1);
        utf8(frameNumber++);
        bits.put(n - 1, 16);
        bits.put(crc8(bits.bytes(), bits.length()), 8);
        for (int c = 0; c < channels; c++) subframe(block[c], n);
        bits.align();
        bits.put(crc16(bits.bytes(), bits.length()), 16);
        file.write(bits.bytes(), 0, bits.length());
        totalSamples += n;
        filled = 0;
    }

    private void utf8(long v) {
        if (v < 0x80) {
            bits.put((int) v, 8);
            return;
        }
        int extra = v < 0x800 ? 1 : v < 0x10000 ? 2 : v < 0x200000 ? 3 : v < 0x4000000 ? 4 : 5;
        bits.put((0xFF00 >> (extra + 1)) & 0xFF | (int) (v >> (6 * extra)), 8);
        for (int i = extra - 1; i >= 0; i--) bits.put(0x80 | (int) ((v >> (6 * i)) & 0x3F), 8);
    }

    private final int[] resid = new int[BLOCK];
    private final int[] bestResid = new int[BLOCK];

    private void subframe(int[] x, int n) {
        boolean constant = true;
        for (int i = 1; i < n; i++) if (x[i] != x[0]) { constant = false; break; }
        if (constant) {
            bits.put(0, 8);
            bits.put(x[0], 16);
            return;
        }
        int bestOrder = -1; // -1 = verbatim
        long bestBits = 8L + 16L * n;
        int bestPart = 0;
        for (int order = 0; order <= 4 && order < n; order++) {
            computeResidual(x, n, order);
            for (int p = 0; p <= 4; p += 2) {
                if ((n & ((1 << p) - 1)) != 0 || (n >> p) <= order) continue;
                long cost = 8L + 16L * order + 6 + riceCost(resid, n, order, p, null);
                if (cost < bestBits) {
                    bestBits = cost;
                    bestOrder = order;
                    bestPart = p;
                    System.arraycopy(resid, 0, bestResid, 0, n);
                }
            }
        }
        if (bestOrder < 0) {
            bits.put(0x02, 8);
            for (int i = 0; i < n; i++) bits.put(x[i], 16);
            return;
        }
        bits.put((0x08 | bestOrder) << 1, 8);
        for (int i = 0; i < bestOrder; i++) bits.put(x[i], 16);
        bits.put(0, 2);
        bits.put(bestPart, 4);
        riceCost(bestResid, n, bestOrder, bestPart, bits);
    }

    private void computeResidual(int[] x, int n, int order) {
        for (int i = order; i < n; i++) {
            int p;
            switch (order) {
                case 0: p = 0; break;
                case 1: p = x[i - 1]; break;
                case 2: p = 2 * x[i - 1] - x[i - 2]; break;
                case 3: p = 3 * x[i - 1] - 3 * x[i - 2] + x[i - 3]; break;
                default: p = 4 * x[i - 1] - 6 * x[i - 2] + 4 * x[i - 3] - x[i - 4];
            }
            resid[i] = x[i] - p;
        }
    }

    /** Hitung jumlah bit sisa; bila [w] tidak null, sekaligus menuliskannya. */
    private long riceCost(int[] r, int n, int order, int p, BitOut w) {
        int parts = 1 << p;
        int per = n >> p;
        long total = 0;
        for (int part = 0; part < parts; part++) {
            int from = part == 0 ? order : part * per;
            int to = (part + 1) * per;
            long sum = 0;
            for (int i = from; i < to; i++) sum += zig(r[i]);
            int count = to - from;
            int k = 0;
            while (k < 14 && ((long) count << (k + 1)) < sum) k++;
            long bestBits = Long.MAX_VALUE;
            int bestK = k;
            for (int kk = Math.max(0, k - 1); kk <= Math.min(14, k + 1); kk++) {
                long b = (long) count * (kk + 1);
                for (int i = from; i < to; i++) b += zig(r[i]) >>> kk;
                if (b < bestBits) {
                    bestBits = b;
                    bestK = kk;
                }
            }
            total += 4 + bestBits;
            if (w != null) {
                w.put(bestK, 4);
                for (int i = from; i < to; i++) {
                    long u = zig(r[i]);
                    long q = u >>> bestK;
                    w.zeros(q);
                    w.put(1, 1);
                    if (bestK > 0) w.put((int) (u & ((1L << bestK) - 1)), bestK);
                }
            }
        }
        return total;
    }

    private static long zig(int v) {
        return ((long) v << 1 ^ (v >> 31)) & 0xFFFFFFFFL;
    }

    private static int crc8(byte[] b, int n) {
        int crc = 0;
        for (int i = 0; i < n; i++) {
            crc ^= b[i] & 0xFF;
            for (int j = 0; j < 8; j++) crc = (crc & 0x80) != 0 ? ((crc << 1) ^ 0x07) & 0xFF : (crc << 1) & 0xFF;
        }
        return crc;
    }

    private static int crc16(byte[] b, int n) {
        int crc = 0;
        for (int i = 0; i < n; i++) {
            crc ^= (b[i] & 0xFF) << 8;
            for (int j = 0; j < 8; j++) crc = (crc & 0x8000) != 0 ? ((crc << 1) ^ 0x8005) & 0xFFFF : (crc << 1) & 0xFFFF;
        }
        return crc;
    }

    @Override
    public void close() throws IOException {
        flushBlock();
        byte[] info = new byte[34];
        int maxBlock = (int) Math.min(BLOCK, Math.max(16, totalSamples));
        info[0] = (byte) (maxBlock >> 8);
        info[1] = (byte) maxBlock;
        info[2] = info[0];
        info[3] = info[1];
        long packed = ((long) sampleRate << 44) | ((long) (channels - 1) << 41) | ((long) 15 << 36) | (totalSamples & 0xFFFFFFFFFL);
        for (int i = 0; i < 8; i++) info[10 + i] = (byte) (packed >> (56 - 8 * i));
        System.arraycopy(md5.digest(), 0, info, 18, 16);
        file.seek(streamInfoPos);
        file.write(info);
        file.close();
    }

    /** Penulis bit sederhana. */
    private static final class BitOut {
        private byte[] buf = new byte[1 << 16];
        private int len = 0;
        private long acc = 0;
        private int nacc = 0;

        void reset() {
            len = 0;
            acc = 0;
            nacc = 0;
        }

        void put(int value, int count) {
            if (count == 0) return;
            acc = (acc << count) | (value & ((1L << count) - 1));
            nacc += count;
            while (nacc >= 8) {
                nacc -= 8;
                ensure();
                buf[len++] = (byte) (acc >> nacc);
            }
            acc &= (1L << nacc) - 1;
        }

        void zeros(long count) {
            while (count >= 32) {
                put(0, 32);
                count -= 32;
            }
            put(0, (int) count);
        }

        void align() {
            if (nacc > 0) put(0, 8 - nacc);
        }

        private void ensure() {
            if (len == buf.length) buf = java.util.Arrays.copyOf(buf, buf.length * 2);
        }

        byte[] bytes() {
            return buf;
        }

        int length() {
            return len;
        }
    }
}
