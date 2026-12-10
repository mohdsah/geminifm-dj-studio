package com.black.radiodj.music;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Perancang AutoDJ: menjana giliran lagu automatik daripada satu kumpulan lagu, dengan jingle disisip pada selang tetap.
 * Logik tulen (tiada Android), boleh diuji di JVM.
 *
 * Peraturan:
 * - setiap pusingan memainkan semua lagu tepat sekali (dikocok jika dipilih);
 * - lagu yang sama tidak dimainkan dua kali berturutan, termasuk pada sempadan antara pusingan (jika ada lebih satu lagu);
 * - jingle disisip selepas setiap N lagu (dikira berterusan merentasi pusingan), diputar melalui semua jingle sebelum
 *   mengulang, tanpa jingle yang sama berturutan (jika ada lebih satu);
 * - jumlah panjang dihadkan.
 */
public final class AutoDjPlanner {

    /** Sasaran minimum jumlah lagu supaya giliran tidak cepat habis. */
    static final int TARGET_SONGS = 300;
    static final int MAX_SONGS = 2000;

    public static final class Options {
        public boolean shuffle = true;
        /** Sisip jingle selepas setiap N lagu; 0 = tiada jingle. */
        public int jingleEvery = 0;
        /** Bilangan pusingan; 0 = automatik (cukup untuk mencapai sasaran). */
        public int cycles = 0;
    }

    private AutoDjPlanner() {
    }

    public static List<AudioTrack> plan(List<AudioTrack> songs, List<AudioTrack> jingles, Options options, Random rnd) {
        return plan(songs, jingles, options, rnd, null);
    }

    /**
     * @param previous trek terakhir yang baru dimainkan (pusingan terdahulu); lagu pertama plan baharu tidak akan
     *                 sama dengannya (jika ada lebih satu lagu). null jika ini plan pertama.
     */
    public static List<AudioTrack> plan(List<AudioTrack> songs, List<AudioTrack> jingles, Options options, Random rnd,
                                        AudioTrack previous) {
        List<AudioTrack> out = new ArrayList<>();
        if (songs == null || songs.isEmpty()) {
            return out;
        }
        Options o = options == null ? new Options() : options;
        int n = songs.size();
        int cycles = o.cycles > 0 ? o.cycles : Math.max(3, (TARGET_SONGS + n - 1) / n);
        while (cycles > 1 && (long) cycles * n > MAX_SONGS) {
            cycles--;
        }
        boolean useJingles = o.jingleEvery > 0 && jingles != null && !jingles.isEmpty();
        Deque<AudioTrack> bag = new ArrayDeque<>();
        AudioTrack lastJingle = null;
        AudioTrack lastSong = previous;
        int sinceJingle = 0;

        for (int c = 0; c < cycles; c++) {
            List<AudioTrack> order = new ArrayList<>(songs);
            if (o.shuffle) {
                Collections.shuffle(order, rnd);
            }
            if (n > 1 && lastSong != null && order.get(0).uri.equals(lastSong.uri)) {
                Collections.swap(order, 0, 1); // elak lagu sama pada sempadan pusingan
            }
            for (AudioTrack song : order) {
                out.add(song);
                lastSong = song;
                sinceJingle++;
                if (useJingles && sinceJingle >= o.jingleEvery) {
                    if (bag.isEmpty()) {
                        List<AudioTrack> refill = new ArrayList<>(jingles);
                        Collections.shuffle(refill, rnd);
                        if (refill.size() > 1 && lastJingle != null && refill.get(0).uri.equals(lastJingle.uri)) {
                            Collections.swap(refill, 0, 1);
                        }
                        bag.addAll(refill);
                    }
                    lastJingle = bag.poll();
                    out.add(lastJingle);
                    sinceJingle = 0;
                }
            }
        }
        return out;
    }
}
