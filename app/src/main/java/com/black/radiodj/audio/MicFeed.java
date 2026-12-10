package com.black.radiodj.audio;

import java.util.Arrays;

/**
 * Penyuap mikrofon ke mixer. AudioBuffer.read tidak menunggu, jadi bacaan separa sebelum ini diisi sifar di tengah
 * ketulan dan kelewatan mikrofon boleh bertambah tanpa had. Kelas ini:
 * - menunggu data cukup satu ketulan sebelum mula (priming) supaya tiada bunyi putus-putus,
 * - apabila data kurang (underrun) memudar keluar sampel terakhir, kemudian menunggu penimbal terisi semula,
 * - membuang sampel lama apabila kelewatan melebihi had, supaya suara tidak ketinggalan.
 */
public final class MicFeed {

    private static final int FADE_SAMPLES = 64;

    private final int chunk;
    private final int maxLatency;
    private final int keepLatency;
    private boolean primed;

    /** @param chunkSamples bilangan sampel mono yang diminta mixer setiap pusingan. */
    public MicFeed(int chunkSamples) {
        this.chunk = chunkSamples;
        this.maxLatency = chunkSamples * 4;
        this.keepLatency = chunkSamples * 2;
    }

    public void reset() {
        primed = false;
    }

    /**
     * Isi dst[0, chunk). Sampel yang tiada diisi sifar.
     * @return true jika dst mengandungi data mikrofon sebenar.
     */
    public boolean fill(AudioBuffer src, short[] dst) {
        if (src == null) {
            Arrays.fill(dst, 0, chunk, (short) 0);
            return false;
        }
        int avail = src.available();
        if (avail > maxLatency) {
            src.discard(avail - keepLatency);
            avail = src.available();
        }
        if (!primed) {
            if (avail < chunk) {
                Arrays.fill(dst, 0, chunk, (short) 0);
                return false;
            }
            primed = true;
        }
        if (avail >= chunk) {
            src.read(dst, 0, chunk);
            return true;
        }
        // Underrun: baca apa yang ada, pudar keluar, dan tunggu penimbal terisi semula.
        int n = src.read(dst, 0, avail);
        int fade = Math.min(n, FADE_SAMPLES);
        for (int i = 0; i < fade; i++) {
            int idx = n - fade + i;
            dst[idx] = (short) (dst[idx] * (1f - (i + 1f) / fade));
        }
        Arrays.fill(dst, n, chunk, (short) 0);
        primed = false;
        return n > 0;
    }
}
