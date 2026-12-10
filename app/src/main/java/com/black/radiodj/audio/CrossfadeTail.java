package com.black.radiodj.audio;

/**
 * Garis lengah (FIFO) untuk crossfade: menahan sampel stereo 16-bit terakhir sesuatu lagu supaya penghujungnya
 * boleh dicampur dengan permulaan lagu seterusnya. Logik tulen tanpa Android, boleh diuji di JVM.
 *
 * Aliran tanpa penahanan: push() mengembalikan sampel yang melepasi kapasiti (yang lebih lama) untuk ditulis
 * serta-merta; apabila lagu tamat, yang tinggal ialah penghujung lagu sepanjang kapasiti (tidak lebih).
 */
public final class CrossfadeTail {

    private final short[] buf;
    private final int cap;
    private int head;
    private int size;

    /** @param capacityShorts bilangan sampel (dua setiap frame); dibundarkan ke bawah kepada nombor genap. */
    public CrossfadeTail(int capacityShorts) {
        int c = Math.max(0, capacityShorts);
        cap = c - (c % 2);
        buf = new short[cap];
    }

    public int capacity() {
        return cap;
    }

    public int size() {
        return size;
    }

    public boolean isFull() {
        return cap > 0 && size == cap;
    }

    /** Sampel ke-i (0 = tertua) dalam garis lengah. */
    public short get(int i) {
        return buf[(head + i) % cap];
    }

    /**
     * Masukkan sampel baharu. @return sampel tertua yang melepasi kapasiti, mengikut tertib, untuk ditulis
     * ke output. Jika kapasiti 0, semua sampel dikembalikan terus.
     */
    public short[] push(short[] c) {
        if (cap == 0) {
            return c;
        }
        int len = c.length;
        int over = Math.max(0, size + len - cap);
        short[] out = new short[over];
        int o = 0;
        int fromTail = Math.min(over, size);
        for (int i = 0; i < fromTail; i++) {
            out[o++] = buf[head];
            head = (head + 1) % cap;
            size--;
        }
        int skipChunk = over - fromTail;
        for (int i = 0; i < skipChunk; i++) {
            out[o++] = c[i];
        }
        for (int i = skipChunk; i < len; i++) {
            buf[(head + size) % cap] = c[i];
            size++;
        }
        return out;
    }

    /** Keluarkan semua sampel yang ditahan mengikut tertib dan kosongkan. */
    public short[] drain() {
        short[] out = new short[size];
        for (int i = 0; i < size; i++) {
            out[i] = buf[(head + i) % cap];
        }
        clear();
        return out;
    }

    public void clear() {
        head = 0;
        size = 0;
    }

    /**
     * Campur incomingFrames frame lagu baharu dengan frame garis lengah bermula pada offsetFrames, kuasa sama
     * (equal power: lagu lama cos, lagu baharu sin) supaya kelantangan kekal sepanjang peralihan.
     *
     * @param totalFrames panjang keseluruhan crossfade (frame) untuk pengiraan lengkung
     */
    public short[] mixIn(short[] incoming, int incomingFrames, int offsetFrames, int totalFrames) {
        short[] out = new short[incomingFrames * 2];
        for (int k = 0; k < incomingFrames; k++) {
            double t = (offsetFrames + k + 0.5) / totalFrames;
            double gOut = Math.cos(t * Math.PI / 2.0);
            double gIn = Math.sin(t * Math.PI / 2.0);
            int pos = (offsetFrames + k) * 2;
            out[2 * k] = clip(get(pos) * gOut + incoming[2 * k] * gIn);
            out[2 * k + 1] = clip(get(pos + 1) * gOut + incoming[2 * k + 1] * gIn);
        }
        return out;
    }

    /** Baki garis lengah (dari offsetFrames) yang dipudarkan sahaja, apabila lagu baharu tamat sebelum waktunya. */
    public short[] fadeOutFrom(int offsetFrames, int totalFrames) {
        int frames = size / 2 - offsetFrames;
        if (frames <= 0) {
            return new short[0];
        }
        short[] out = new short[frames * 2];
        for (int k = 0; k < frames; k++) {
            double t = (offsetFrames + k + 0.5) / totalFrames;
            double gOut = Math.cos(Math.min(1.0, t) * Math.PI / 2.0);
            int pos = (offsetFrames + k) * 2;
            out[2 * k] = clip(get(pos) * gOut);
            out[2 * k + 1] = clip(get(pos + 1) * gOut);
        }
        return out;
    }

    private static short clip(double v) {
        long r = Math.round(v);
        return (short) Math.max(-32768L, Math.min(32767L, r));
    }
}
