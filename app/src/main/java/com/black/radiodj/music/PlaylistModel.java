package com.black.radiodj.music;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Model beberapa playlist (logik tulen, tiada Android, boleh diuji di JVM).
 *
 * Dua playlist sistem sentiasa ada dan sentiasa di hadapan: "My Playlist" ({@link #DEFAULT_ID}) dan "AutoDJ"
 * ({@link #AUTODJ_ID}, sumber siaran 24 jam). Keduanya tidak boleh dipadam atau dinamakan semula. Playlist lain
 * dibuat pengguna (contoh Dusun, Iban, Melayu) dan setiap satu mempunyai senarai lagunya sendiri, jadi lagu tidak
 * bercampur antara playlist. Dalam satu playlist, lagu dikenali melalui URI dan tidak boleh berganda.
 */
public final class PlaylistModel {

    public static final String DEFAULT_ID = "default";
    public static final String AUTODJ_ID = "autodj";
    public static final String DEFAULT_NAME = "My Playlist";
    public static final String AUTODJ_NAME = "AutoDJ";
    public static final int MAX_NAME = 40;

    public static final class Playlist {
        public final String id;
        public String name;
        public final List<AudioTrack> tracks = new ArrayList<>();

        Playlist(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public boolean isSystem() {
            return DEFAULT_ID.equals(id) || AUTODJ_ID.equals(id);
        }

        int indexOf(String uri) {
            for (int i = 0; i < tracks.size(); i++) {
                if (tracks.get(i).uri.equals(uri)) {
                    return i;
                }
            }
            return -1;
        }
    }

    private final List<Playlist> lists = new ArrayList<>();
    private int seq = 1;

    public PlaylistModel() {
        ensureSystem();
    }

    // ---------- Capaian ----------

    public synchronized List<Playlist> playlists() {
        return new ArrayList<>(lists);
    }

    public synchronized Playlist get(String id) {
        for (Playlist p : lists) {
            if (p.id.equals(id)) {
                return p;
            }
        }
        return null;
    }

    public synchronized List<AudioTrack> tracks(String id) {
        Playlist p = get(id);
        return p == null ? new ArrayList<>() : new ArrayList<>(p.tracks);
    }

    public synchronized int count(String id) {
        Playlist p = get(id);
        return p == null ? 0 : p.tracks.size();
    }

    public synchronized boolean contains(String id, String uri) {
        Playlist p = get(id);
        return p != null && p.indexOf(uri) >= 0;
    }

    // ---------- Playlist ----------

    /** @return null jika nama sah, atau mesej ralat. */
    public synchronized String validateName(String raw, String ignoreId) {
        String name = raw == null ? "" : raw.trim();
        if (name.isEmpty()) {
            return "Nama playlist kosong";
        }
        if (name.length() > MAX_NAME) {
            return "Nama terlalu panjang (maksimum " + MAX_NAME + " aksara)";
        }
        for (Playlist p : lists) {
            if (!p.id.equals(ignoreId) && p.name.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                return "Nama sudah digunakan";
            }
        }
        return null;
    }

    /** @return playlist baharu, atau null jika nama tidak sah. */
    public synchronized Playlist create(String raw) {
        if (validateName(raw, null) != null) {
            return null;
        }
        String id;
        do {
            id = "pl" + (seq++);
        } while (get(id) != null);
        Playlist p = new Playlist(id, raw.trim());
        lists.add(p);
        return p;
    }

    /** Playlist sistem tidak boleh dinamakan semula. */
    public synchronized boolean rename(String id, String raw) {
        Playlist p = get(id);
        if (p == null || p.isSystem() || validateName(raw, id) != null) {
            return false;
        }
        p.name = raw.trim();
        return true;
    }

    /** Playlist sistem tidak boleh dipadam. */
    public synchronized boolean delete(String id) {
        Playlist p = get(id);
        if (p == null || p.isSystem()) {
            return false;
        }
        lists.remove(p);
        return true;
    }

    // ---------- Lagu ----------

    /** @return false jika lagu sudah ada atau playlist tidak wujud. */
    public synchronized boolean add(String id, AudioTrack track) {
        Playlist p = get(id);
        if (p == null || track == null || track.uri.isEmpty() || p.indexOf(track.uri) >= 0) {
            return false;
        }
        p.tracks.add(track);
        return true;
    }

    /** @return bilangan lagu baharu yang ditambah (lagu yang sudah ada dilangkau). */
    public synchronized int addAll(String id, List<AudioTrack> tracks) {
        int added = 0;
        for (AudioTrack t : tracks) {
            if (add(id, t)) {
                added++;
            }
        }
        return added;
    }

    public synchronized boolean remove(String id, String uri) {
        Playlist p = get(id);
        if (p == null) {
            return false;
        }
        int i = p.indexOf(uri);
        if (i < 0) {
            return false;
        }
        p.tracks.remove(i);
        return true;
    }

    /** Alih lagu daripada kedudukan from ke kedudukan to dalam playlist yang sama. */
    public synchronized boolean move(String id, int from, int to) {
        Playlist p = get(id);
        if (p == null || from < 0 || to < 0 || from >= p.tracks.size() || to >= p.tracks.size()) {
            return false;
        }
        if (from == to) {
            return true;
        }
        p.tracks.add(to, p.tracks.remove(from));
        return true;
    }

    public synchronized void clear(String id) {
        Playlist p = get(id);
        if (p != null) {
            p.tracks.clear();
        }
    }

    /**
     * Salin lagu ke playlist lain; jika removeFromSource, lagu dibuang daripada sumber (alih).
     * Jika lagu sudah ada pada sasaran, ia tidak berganda (dan tetap dibuang daripada sumber ketika alih).
     */
    public synchronized boolean transfer(String fromId, String toId, String uri, boolean removeFromSource) {
        Playlist from = get(fromId);
        Playlist to = get(toId);
        if (from == null || to == null || fromId.equals(toId)) {
            return false;
        }
        int i = from.indexOf(uri);
        if (i < 0) {
            return false;
        }
        add(toId, from.tracks.get(i));
        if (removeFromSource) {
            from.tracks.remove(i);
        }
        return true;
    }

    // ---------- Pemuatan ----------

    /** Digunakan oleh penyimpanan: pulihkan satu playlist. Lagu berganda dan URI kosong dibuang. */
    public synchronized void restore(String id, String name, List<AudioTrack> tracks) {
        if (id == null || id.isEmpty()) {
            return;
        }
        Playlist p = get(id);
        if (p == null) {
            String safe = name == null || name.trim().isEmpty() ? id : name.trim();
            p = new Playlist(id, safe);
            lists.add(p);
        } else if (!p.isSystem() && name != null && !name.trim().isEmpty()) {
            p.name = name.trim();
        }
        p.tracks.clear();
        Set<String> seen = new HashSet<>();
        for (AudioTrack t : tracks) {
            if (!t.uri.isEmpty() && seen.add(t.uri)) {
                p.tracks.add(t);
            }
        }
        if (id.startsWith("pl")) {
            try {
                seq = Math.max(seq, Integer.parseInt(id.substring(2)) + 1);
            } catch (NumberFormatException ignored) {
                // ID bukan daripada penjana ini; abaikan.
            }
        }
    }

    /** Pastikan playlist sistem wujud dan berada di hadapan (My Playlist, AutoDJ). */
    public synchronized void ensureSystem() {
        Playlist def = get(DEFAULT_ID);
        if (def == null) {
            def = new Playlist(DEFAULT_ID, DEFAULT_NAME);
        }
        Playlist auto = get(AUTODJ_ID);
        if (auto == null) {
            auto = new Playlist(AUTODJ_ID, AUTODJ_NAME);
        }
        def.name = DEFAULT_NAME;
        auto.name = AUTODJ_NAME;
        lists.remove(def);
        lists.remove(auto);
        lists.add(0, auto);
        lists.add(0, def);
    }
}
