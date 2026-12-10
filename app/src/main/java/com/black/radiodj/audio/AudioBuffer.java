package com.black.radiodj.audio;

/**
 * Penimbal gelang (ring buffer) PCM 16-bit yang selamat untuk dua thread.
 * Semua kaedah disegerakkan pada objek ini.
 */
public final class AudioBuffer {

    private final short[] data;
    private int head;
    private int tail;
    private int count;
    private boolean closed;
    private long droppedSamples;

    public AudioBuffer(int capacitySamples) {
        this.data = new short[Math.max(1, capacitySamples)];
    }

    public synchronized int available() {
        return count;
    }

    /** Baca sehingga len sampel tanpa menunggu. Mengembalikan bilangan sampel yang dibaca. */
    public synchronized int read(short[] dst, int off, int len) {
        int n = Math.min(len, count);
        for (int i = 0; i < n; i++) {
            dst[off + i] = data[head];
            head = (head + 1) % data.length;
        }
        count -= n;
        if (n > 0) {
            notifyAll();
        }
        return n;
    }

    /**
     * Tulis semua sampel, menunggu ruang jika penuh (digunakan oleh decoder muzik).
     * @return false jika buffer ditutup semasa menunggu.
     */
    public synchronized boolean writeBlocking(short[] src, int off, int len) {
        int pos = off;
        int remaining = len;
        while (remaining > 0) {
            while (!closed && count == data.length) {
                try {
                    wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            if (closed) {
                return false;
            }
            int n = Math.min(data.length - count, remaining);
            for (int i = 0; i < n; i++) {
                data[tail] = src[pos + i];
                tail = (tail + 1) % data.length;
            }
            pos += n;
            remaining -= n;
            count += n;
            notifyAll();
        }
        return true;
    }

    /** Tulis tanpa menunggu. Jika penuh, sampel lama dibuang untuk kekalkan latency rendah (digunakan oleh mikrofon). */
    public synchronized void writeDropOldest(short[] src, int off, int len) {
        for (int i = 0; i < len; i++) {
            if (count == data.length) {
                head = (head + 1) % data.length;
                count--;
                droppedSamples++;
            }
            data[tail] = src[off + i];
            tail = (tail + 1) % data.length;
            count++;
        }
    }

    /** Buang sehingga n sampel tertua tanpa membacanya (mengawal kelewatan). @return bilangan yang dibuang. */
    public synchronized int discard(int n) {
        int d = Math.max(0, Math.min(n, count));
        head = (head + d) % data.length;
        count -= d;
        droppedSamples += d;
        if (d > 0) {
            notifyAll();
        }
        return d;
    }

    /** Jumlah sampel yang dibuang kerana penimbal penuh. */
    public synchronized long getDroppedSamples() {
        return droppedSamples;
    }

    public synchronized void clear() {
        head = 0;
        tail = 0;
        count = 0;
        notifyAll();
    }

    /** Tutup buffer dan bangunkan penulis yang sedang menunggu. */
    public synchronized void close() {
        closed = true;
        notifyAll();
    }

    /** Buka semula buffer selepas ditutup. */
    public synchronized void reopen() {
        closed = false;
    }
}
