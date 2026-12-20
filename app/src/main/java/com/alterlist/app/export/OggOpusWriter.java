package com.alterlist.app.export;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/** Penulis berkas Ogg Opus (RFC 7845) dari paket Opus mentah, lengkap dengan tag dan sampul. */
public final class OggOpusWriter implements Closeable {
    private static final int[] CRC = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int r = i << 24;
            for (int j = 0; j < 8; j++) r = (r & 0x80000000) != 0 ? (r << 1) ^ 0x04C11DB7 : r << 1;
            CRC[i] = r;
        }
    }

    private final OutputStream out;
    private final int serial = 0x414C5430;
    private int seq = 0;
    private long granule = 0;
    private final ByteArrayOutputStream body = new ByteArrayOutputStream();
    private final int[] lace = new int[255];
    private int laceCount = 0;
    private boolean continued = false;
    private boolean first = true;
    private boolean completedHere = false;
    private long pageGranule = -1;
    private long endGranule = -1;

    public OggOpusWriter(OutputStream out, byte[] opusHead, List<String> comments) throws IOException {
        this.out = out;
        addPacket(opusHead, 0);
        flushPage(false);
        addPacket(buildTags(comments), 0);
        flushPage(false);
    }

    /** Jumlah sampel (48 kHz) dalam satu paket Opus, dibaca dari bait TOC. */
    public static int packetSamples(byte[] p) {
        if (p.length == 0) return 0;
        int toc = p[0] & 0xFF;
        int config = toc >> 3;
        int size; // dalam sampel 48 kHz
        if (config < 12) size = new int[] {480, 960, 1920, 2880}[config & 3];
        else if (config < 16) size = (config & 1) == 0 ? 480 : 960;
        else size = new int[] {120, 240, 480, 960}[config & 3];
        int code = toc & 3;
        int frames = code == 0 ? 1 : code == 3 ? (p.length > 1 ? p[1] & 0x3F : 1) : 2;
        return size * frames;
    }

    public static String pictureComment(byte[] image, String mime) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] m = mime.getBytes(StandardCharsets.UTF_8);
        be32(o, 3);
        be32(o, m.length);
        o.write(m, 0, m.length);
        be32(o, 0);
        be32(o, 0);
        be32(o, 0);
        be32(o, 24);
        be32(o, 0);
        be32(o, image.length);
        o.write(image, 0, image.length);
        return "METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(o.toByteArray());
    }

    private static void be32(ByteArrayOutputStream o, int v) {
        o.write(v >> 24);
        o.write(v >> 16);
        o.write(v >> 8);
        o.write(v);
    }

    private static void le32(ByteArrayOutputStream o, int v) {
        o.write(v);
        o.write(v >> 8);
        o.write(v >> 16);
        o.write(v >> 24);
    }

    private static byte[] buildTags(List<String> comments) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] magic = "OpusTags".getBytes(StandardCharsets.US_ASCII);
        o.write(magic, 0, magic.length);
        byte[] vendor = "Alterlist".getBytes(StandardCharsets.UTF_8);
        le32(o, vendor.length);
        o.write(vendor, 0, vendor.length);
        le32(o, comments.size());
        for (String c : comments) {
            byte[] b = c.getBytes(StandardCharsets.UTF_8);
            le32(o, b.length);
            o.write(b, 0, b.length);
        }
        return o.toByteArray();
    }

    /** Tambah satu paket audio; [samples] = durasinya dalam sampel 48 kHz. */
    public void writeAudio(byte[] packet, int samples) throws IOException {
        if (laceCount >= 200 || body.size() >= 6000) flushPage(false);
        granule += samples;
        addPacket(packet, granule);
    }

    private void addPacket(byte[] p, long granuleAfter) throws IOException {
        int off = 0;
        int n = p.length;
        while (true) {
            if (laceCount == 255) {
                flushPage(true);
                continued = true;
            }
            int room = 255 - laceCount;
            int needed = (n - off) / 255 + 1;
            if (needed <= room) {
                for (int i = 0; i < (n - off) / 255; i++) lace[laceCount++] = 255;
                lace[laceCount++] = (n - off) % 255;
                body.write(p, off, n - off);
                completedHere = true;
                pageGranule = granuleAfter;
                return;
            }
            for (int i = 0; i < room; i++) lace[laceCount++] = 255;
            body.write(p, off, room * 255);
            off += room * 255;
        }
    }

    /** Batas sampel (termasuk pre-skip) supaya padding di paket terakhir dipotong pemutar. */
    public void setEndGranule(long samples) {
        endGranule = samples;
    }

    private void flushPage(boolean endsMidPacket) throws IOException {
        writePage(endsMidPacket, false);
    }

    private void writePage(boolean endsMidPacket, boolean eos) throws IOException {
        byte[] data = body.toByteArray();
        byte[] page = new byte[27 + laceCount + data.length];
        page[0] = 'O';
        page[1] = 'g';
        page[2] = 'g';
        page[3] = 'S';
        page[5] = (byte) ((continued ? 1 : 0) | (first ? 2 : 0) | (eos ? 4 : 0));
        long g = completedHere && !endsMidPacket ? pageGranule : -1L;
        if (eos && endGranule > 0 && g > endGranule) g = endGranule;
        for (int i = 0; i < 8; i++) page[6 + i] = (byte) (g >> (8 * i));
        for (int i = 0; i < 4; i++) page[14 + i] = (byte) (serial >> (8 * i));
        for (int i = 0; i < 4; i++) page[18 + i] = (byte) (seq >> (8 * i));
        page[26] = (byte) laceCount;
        for (int i = 0; i < laceCount; i++) page[27 + i] = (byte) lace[i];
        System.arraycopy(data, 0, page, 27 + laceCount, data.length);
        int crc = 0;
        for (byte b : page) crc = (crc << 8) ^ CRC[((crc >>> 24) ^ (b & 0xFF)) & 0xFF];
        for (int i = 0; i < 4; i++) page[22 + i] = (byte) (crc >> (8 * i));
        out.write(page);
        seq++;
        first = false;
        body.reset();
        laceCount = 0;
        continued = false;
        completedHere = false;
        pageGranule = -1;
    }

    @Override
    public void close() throws IOException {
        if (laceCount > 0 || body.size() > 0) writePage(false, true);
        out.flush();
        out.close();
    }
}
