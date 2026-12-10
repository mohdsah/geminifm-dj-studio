package com.black.radiodj.music;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Giliran request pendengar untuk AutoDJ. Logik tulen (tiada Android), boleh diuji di JVM.
 *
 * Peraturan:
 * - FIFO: request pertama dimainkan dahulu;
 * - lagu yang sedang dimainkan atau yang sudah menunggu dalam giliran tidak diterima lagi;
 * - bilangan request menunggu dihadkan.
 *
 * Giliran ini berasingan daripada pelan AutoDJ: apabila lagu tamat, request dimainkan dahulu
 * dan pelan AutoDJ diteruskan seperti biasa selepas itu.
 */
public final class AutoDjRequestQueue {

    public enum Result {
        /** Diterima dan menunggu giliran (selepas lagu semasa). */
        QUEUED,
        /** Dimainkan serta-merta (menggantikan lagu semasa). */
        PLAYING_NOW,
        ALREADY_PLAYING,
        DUPLICATE,
        FULL,
        /** Fail lagu pernah gagal dimainkan pada sesi ini. */
        UNPLAYABLE,
        /** AutoDJ tidak berjalan. */
        NOT_AUTODJ
    }

    private final Deque<AudioTrack> queue = new ArrayDeque<>();
    private final int max;

    public AutoDjRequestQueue(int max) {
        this.max = Math.max(1, max);
    }

    /**
     * Semak sama ada lagu boleh diterima tanpa mengubah giliran (tidak menyemak kapasiti).
     *
     * @return QUEUED jika boleh diterima, atau sebab ditolak.
     */
    public Result check(AudioTrack track, AudioTrack current) {
        if (current != null && current.uri.equals(track.uri)) {
            return Result.ALREADY_PLAYING;
        }
        for (AudioTrack t : queue) {
            if (t.uri.equals(track.uri)) {
                return Result.DUPLICATE;
            }
        }
        return Result.QUEUED;
    }

    /** Tambah ke hujung giliran jika diterima dan masih ada ruang. */
    public Result offer(AudioTrack track, AudioTrack current) {
        Result r = check(track, current);
        if (r != Result.QUEUED) {
            return r;
        }
        if (queue.size() >= max) {
            return Result.FULL;
        }
        queue.addLast(track);
        return Result.QUEUED;
    }

    /**
     * Ambil request seterusnya. Request yang URI-nya dalam {@code excluded} (lagu rosak) dibuang
     * dan dilangkau.
     *
     * @return null jika tiada request yang boleh dimainkan.
     */
    public AudioTrack poll(Set<String> excluded) {
        while (!queue.isEmpty()) {
            AudioTrack t = queue.pollFirst();
            if (excluded == null || !excluded.contains(t.uri)) {
                return t;
            }
        }
        return null;
    }

    /**
     * Lihat request seterusnya tanpa mengambilnya. Request yang URI-nya dalam {@code excluded}
     * (lagu rosak) dibuang. @return null jika tiada.
     */
    public AudioTrack peek(Set<String> excluded) {
        while (!queue.isEmpty()) {
            AudioTrack t = queue.peekFirst();
            if (excluded == null || !excluded.contains(t.uri)) {
                return t;
            }
            queue.pollFirst();
        }
        return null;
    }

    public int size() {
        return queue.size();
    }

    public List<AudioTrack> snapshot() {
        return new ArrayList<>(queue);
    }

    public void clear() {
        queue.clear();
    }
}
