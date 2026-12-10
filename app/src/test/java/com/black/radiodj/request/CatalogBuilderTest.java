package com.black.radiodj.request;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.black.radiodj.music.AudioTrack;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CatalogBuilderTest {

    private static AudioTrack t(int n, String title, String artist) {
        return new AudioTrack(n, "content://media/" + n, title, artist, "", 1000L, 1L);
    }

    @Test
    public void idIsStableTwelveHexChars() {
        String a = CatalogBuilder.idOf("content://media/1");
        assertEquals(12, a.length());
        assertTrue(a.matches("[0-9a-f]{12}"));
        assertEquals(a, CatalogBuilder.idOf("content://media/1"));
        assertNotEquals(a, CatalogBuilder.idOf("content://media/2"));
    }

    @Test
    public void skipsUntitledAndCleansUnknownArtist() {
        List<AudioTrack> songs = new ArrayList<>();
        songs.add(t(1, "Lagu A", "<unknown>"));
        songs.add(t(2, "  ", "X"));
        songs.add(t(3, "Lagu C", "Siti"));
        List<CatalogBuilder.Entry> e = CatalogBuilder.build(songs, null);
        assertEquals(2, e.size());
        assertEquals("", e.get(0).artist);
        assertEquals("Siti", e.get(1).artist);
    }

    @Test
    public void removesDuplicateUris() {
        List<AudioTrack> songs = new ArrayList<>();
        songs.add(t(1, "A", ""));
        songs.add(t(1, "A", ""));
        assertEquals(1, CatalogBuilder.build(songs, null).size());
    }

    @Test
    public void usesCategoryFromFolderMap() {
        List<AudioTrack> songs = new ArrayList<>();
        songs.add(t(1, "A", ""));
        Map<String, String> cat = new HashMap<>();
        cat.put("content://media/1", "Iban");
        assertEquals("Iban", CatalogBuilder.build(songs, cat).get(0).category);
    }

    @Test
    public void byIdResolvesOnlyListedSongs() {
        List<AudioTrack> songs = new ArrayList<>();
        songs.add(t(1, "A", ""));
        List<CatalogBuilder.Entry> e = CatalogBuilder.build(songs, null);
        Map<String, AudioTrack> m = CatalogBuilder.byId(e);
        assertEquals(1, m.size());
        assertEquals("A", m.get(CatalogBuilder.idOf("content://media/1")).title);
        assertEquals(null, m.get(CatalogBuilder.idOf("content://media/99")));
    }

    @Test
    public void limitsCatalogSize() {
        List<AudioTrack> songs = new ArrayList<>();
        for (int i = 0; i < CatalogBuilder.MAX_SONGS + 50; i++) {
            songs.add(t(i, "L" + i, ""));
        }
        assertEquals(CatalogBuilder.MAX_SONGS, CatalogBuilder.build(songs, null).size());
    }

    @Test
    public void hashIgnoresOrderButChangesWithContent() {
        List<AudioTrack> a = new ArrayList<>();
        a.add(t(1, "A", "x"));
        a.add(t(2, "B", "y"));
        List<AudioTrack> b = new ArrayList<>(a);
        Collections.reverse(b);
        String h1 = CatalogBuilder.hash(CatalogBuilder.build(a, null));
        assertEquals(h1, CatalogBuilder.hash(CatalogBuilder.build(b, null)));

        List<AudioTrack> c = new ArrayList<>(a);
        c.add(t(3, "C", ""));
        assertNotEquals(h1, CatalogBuilder.hash(CatalogBuilder.build(c, null)));

        List<AudioTrack> d = new ArrayList<>();
        d.add(t(1, "A", "x"));
        d.add(t(2, "B-baharu", "y"));
        assertNotEquals(h1, CatalogBuilder.hash(CatalogBuilder.build(d, null)));
    }
}
