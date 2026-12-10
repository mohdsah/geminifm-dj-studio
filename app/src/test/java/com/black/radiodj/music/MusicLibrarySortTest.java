package com.black.radiodj.music;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MusicLibrarySortTest {

    private static AudioTrack track(long id, String title) {
        return new AudioTrack(id, "content://media/external/audio/media/" + id, title, "", "", 0L, 0L);
    }

    @Test
    public void sortAscendingIgnoresCase() {
        List<AudioTrack> list = new ArrayList<>();
        list.add(track(1, "beta"));
        list.add(track(2, "Alpha"));
        list.add(track(3, "gamma"));
        MusicLibraryManager.sortByTitle(list, true);
        assertEquals("Alpha", list.get(0).title);
        assertEquals("beta", list.get(1).title);
        assertEquals("gamma", list.get(2).title);
    }

    @Test
    public void sortDescending() {
        List<AudioTrack> list = new ArrayList<>();
        list.add(track(1, "beta"));
        list.add(track(2, "Alpha"));
        MusicLibraryManager.sortByTitle(list, false);
        assertEquals("beta", list.get(0).title);
        assertEquals("Alpha", list.get(1).title);
    }

    @Test
    public void nullFieldsBecomeEmptyStrings() {
        AudioTrack t = new AudioTrack(1, null, null, null, null, -5L, -1L);
        assertEquals("", t.uri);
        assertEquals("", t.title);
        assertEquals("", t.artist);
        assertEquals(0L, t.durationMs);
        assertEquals(0L, t.sizeBytes);
    }
}
