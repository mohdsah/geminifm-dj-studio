package com.black.radiodj.request;

import com.black.radiodj.music.AudioTrack;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bina katalog lagu AutoDJ untuk dihantar ke Worker. Logik tulen (tiada Android).
 *
 * ID lagu = 12 aksara pertama SHA-1 bagi URI. Ia stabil selagi lagu yang sama kekal dalam senarai,
 * dan tidak mendedahkan laluan fail. Apabila request tiba, app DJ mencari ID itu dalam senarai
 * AutoDJ SEMASA: lagu yang sudah dibuang daripada senarai tidak akan dimainkan.
 */
public final class CatalogBuilder {

    public static final int MAX_SONGS = 2000;

    public static final class Entry {
        public final String id;
        public final String title;
        public final String artist;
        public final String category;
        public final AudioTrack track;

        Entry(String id, String title, String artist, String category, AudioTrack track) {
            this.id = id;
            this.title = title;
            this.artist = artist;
            this.category = category;
            this.track = track;
        }
    }

    private CatalogBuilder() {
    }

    public static String idOf(String uri) {
        return sha1Hex(uri == null ? "" : uri).substring(0, 12);
    }

    /**
     * @param categoryByUri nama folder Library bagi setiap URI lagu (boleh null)
     * @return entri tanpa duplikasi, mengikut urutan senarai; lagu tanpa tajuk dilangkau
     */
    public static List<Entry> build(List<AudioTrack> songs, Map<String, String> categoryByUri) {
        Map<String, Entry> out = new LinkedHashMap<>();
        if (songs == null) {
            return new ArrayList<>();
        }
        for (AudioTrack t : songs) {
            if (out.size() >= MAX_SONGS) {
                break;
            }
            String title = t.title.trim();
            if (title.isEmpty()) {
                continue;
            }
            String artist = cleanArtist(t.artist);
            String category = categoryByUri == null ? "" : nullToEmpty(categoryByUri.get(t.uri)).trim();
            String id = idOf(t.uri);
            if (!out.containsKey(id)) {
                out.put(id, new Entry(id, title, artist, category, t));
            }
        }
        return new ArrayList<>(out.values());
    }

    public static Map<String, AudioTrack> byId(List<Entry> entries) {
        Map<String, AudioTrack> m = new HashMap<>();
        for (Entry e : entries) {
            m.put(e.id, e.track);
        }
        return m;
    }

    /** Cap jari katalog: berubah apabila lagu ditambah/dibuang atau tajuk/artis/kategori berubah. */
    public static String hash(List<Entry> entries) {
        List<String> lines = new ArrayList<>();
        for (Entry e : entries) {
            lines.add(e.id + "|" + e.title + "|" + e.artist + "|" + e.category);
        }
        java.util.Collections.sort(lines);
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            sb.append(l).append('\n');
        }
        return sha1Hex(sb.toString()).substring(0, 16);
    }

    /** Artis tanpa "<unknown>" daripada MediaStore. */
    public static String cleanArtistForApi(String artist) {
        return cleanArtist(artist);
    }

    static String cleanArtist(String artist) {
        String a = nullToEmpty(artist).trim();
        return "<unknown>".equalsIgnoreCase(a) ? "" : a;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String sha1Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
