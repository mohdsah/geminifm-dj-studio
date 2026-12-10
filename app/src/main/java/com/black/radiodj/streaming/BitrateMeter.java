package com.black.radiodj.streaming;

import java.util.ArrayDeque;

/**
 * Pengukur kadar upload sebenar daripada jumlah byte yang telah ditulis ke transport.
 * Menggunakan tetingkap gelongsor supaya nilai stabil dan jatuh ke 0 apabila penghantaran terhenti.
 * Tiada nilai rekaan: tanpa sekurang-kurangnya dua sampel dalam tetingkap, hasilnya 0.
 */
public final class BitrateMeter {

    private static final long MIN_SAMPLE_GAP_MS = 200L;

    private final long windowMs;
    private final ArrayDeque<long[]> samples = new ArrayDeque<>();

    public BitrateMeter(long windowMs) {
        this.windowMs = Math.max(1000L, windowMs);
    }

    /** Rekod jumlah byte terkumpul pada masa nowMs (milisaat, jam monotonik). */
    public synchronized void record(long nowMs, long totalBytes) {
        long[] last = samples.peekLast();
        if (last != null && nowMs - last[0] < MIN_SAMPLE_GAP_MS) {
            last[1] = totalBytes;
            return;
        }
        samples.addLast(new long[] {nowMs, totalBytes});
        trim(nowMs);
    }

    /** @return kbps (kilobit sesaat) dalam tetingkap terkini; 0 jika tiada data mencukupi. */
    public synchronized double kbps(long nowMs) {
        trim(nowMs);
        if (samples.size() < 2) {
            return 0.0;
        }
        long[] first = samples.peekFirst();
        long[] last = samples.peekLast();
        long elapsed = nowMs - first[0];
        long delta = last[1] - first[1];
        if (elapsed <= 0L || delta <= 0L) {
            return 0.0;
        }
        // byte x 8 / milisaat = kilobit/saat
        return delta * 8.0 / elapsed;
    }

    public synchronized void reset() {
        samples.clear();
    }

    private void trim(long nowMs) {
        while (!samples.isEmpty() && nowMs - samples.peekFirst()[0] > windowMs) {
            samples.pollFirst();
        }
    }
}
