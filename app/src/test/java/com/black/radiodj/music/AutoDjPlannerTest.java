package com.black.radiodj.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class AutoDjPlannerTest {

    private static List<AudioTrack> tracks(String prefix, int n) {
        List<AudioTrack> l = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            l.add(new AudioTrack(i, "content://" + prefix + "/" + i, prefix + i, "", "", 1000L, 1L));
        }
        return l;
    }

    private static AutoDjPlanner.Options opts(boolean shuffle, int jingleEvery, int cycles) {
        AutoDjPlanner.Options o = new AutoDjPlanner.Options();
        o.shuffle = shuffle;
        o.jingleEvery = jingleEvery;
        o.cycles = cycles;
        return o;
    }

    @Test
    public void emptySongsGivesEmptyPlan() {
        assertTrue(AutoDjPlanner.plan(new ArrayList<>(), tracks("j", 2), opts(true, 3, 1), new Random(1)).isEmpty());
        assertTrue(AutoDjPlanner.plan(null, null, null, new Random(1)).isEmpty());
    }

    @Test
    public void eachCyclePlaysEverySongExactlyOnce() {
        List<AudioTrack> songs = tracks("s", 7);
        List<AudioTrack> plan = AutoDjPlanner.plan(songs, new ArrayList<>(), opts(true, 0, 3), new Random(42));
        assertEquals(21, plan.size());
        for (int c = 0; c < 3; c++) {
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < 7; i++) {
                seen.add(plan.get(c * 7 + i).uri);
            }
            assertEquals("pusingan " + c + " mesti mengandungi semua lagu sekali", 7, seen.size());
        }
    }

    @Test
    public void noImmediateRepeatsIncludingCycleBoundaries() {
        for (long seed = 0; seed < 300; seed++) {
            List<AudioTrack> plan = AutoDjPlanner.plan(tracks("s", 4), new ArrayList<>(), opts(true, 0, 6), new Random(seed));
            for (int i = 1; i < plan.size(); i++) {
                assertNotEquals("ulangan serta-merta pada benih " + seed + " indeks " + i,
                        plan.get(i - 1).uri, plan.get(i).uri);
            }
        }
    }

    @Test
    public void unshuffledKeepsInputOrderEachCycle() {
        List<AudioTrack> songs = tracks("s", 4);
        List<AudioTrack> plan = AutoDjPlanner.plan(songs, new ArrayList<>(), opts(false, 0, 2), new Random(1));
        assertEquals(8, plan.size());
        for (int i = 0; i < 4; i++) {
            assertEquals(songs.get(i).uri, plan.get(i).uri);
        }
        // sempadan pusingan: lagu terakhir ialah s3, lagu pertama pusingan seterusnya bukan s3
        assertNotEquals(plan.get(3).uri, plan.get(4).uri);
    }

    @Test
    public void jinglesAreInsertedEveryNSongs() {
        List<AudioTrack> songs = tracks("s", 10);
        List<AudioTrack> jingles = tracks("j", 3);
        List<AudioTrack> plan = AutoDjPlanner.plan(songs, jingles, opts(true, 4, 2), new Random(7));
        int songsSince = 0;
        int jingleCount = 0;
        for (AudioTrack t : plan) {
            if (t.uri.startsWith("content://j/")) {
                assertEquals("tepat 4 lagu antara jingle", 4, songsSince);
                songsSince = 0;
                jingleCount++;
            } else {
                songsSince++;
            }
        }
        assertEquals("20 lagu / 4 = 5 jingle", 5, jingleCount);
        assertFalse("tiada jingle sebagai item pertama", plan.get(0).uri.startsWith("content://j/"));
    }

    @Test
    public void jingleSpacingContinuesAcrossCycles() {
        List<AudioTrack> plan = AutoDjPlanner.plan(tracks("s", 3), tracks("j", 2), opts(false, 2, 4), new Random(1));
        int songsSince = 0;
        for (AudioTrack t : plan) {
            if (t.uri.startsWith("content://j/")) {
                assertEquals(2, songsSince);
                songsSince = 0;
            } else {
                songsSince++;
            }
        }
    }

    @Test
    public void jinglesRotateThroughAllBeforeRepeating() {
        List<AudioTrack> jingles = tracks("j", 4);
        List<AudioTrack> plan = AutoDjPlanner.plan(tracks("s", 12), jingles, opts(true, 1, 1), new Random(3));
        List<String> used = new ArrayList<>();
        for (AudioTrack t : plan) {
            if (t.uri.startsWith("content://j/")) {
                used.add(t.uri);
            }
        }
        assertEquals(12, used.size());
        for (int block = 0; block < 3; block++) {
            Set<String> s = new HashSet<>(used.subList(block * 4, block * 4 + 4));
            assertEquals("setiap 4 jingle mesti semua berbeza", 4, s.size());
        }
        for (int i = 1; i < used.size(); i++) {
            assertNotEquals("tiada jingle sama berturutan", used.get(i - 1), used.get(i));
        }
    }

    @Test
    public void noJinglesWhenDisabledOrMissing() {
        List<AudioTrack> a = AutoDjPlanner.plan(tracks("s", 5), tracks("j", 2), opts(true, 0, 2), new Random(1));
        for (AudioTrack t : a) {
            assertFalse(t.uri.startsWith("content://j/"));
        }
        List<AudioTrack> b = AutoDjPlanner.plan(tracks("s", 5), new ArrayList<>(), opts(true, 3, 2), new Random(1));
        assertEquals(10, b.size());
        List<AudioTrack> c = AutoDjPlanner.plan(tracks("s", 5), null, opts(true, 3, 2), new Random(1));
        assertEquals(10, c.size());
    }

    @Test
    public void automaticCyclesReachTargetAndRespectCap() {
        List<AudioTrack> small = AutoDjPlanner.plan(tracks("s", 5), null, opts(true, 0, 0), new Random(1));
        assertTrue("sasaran minimum dicapai: " + small.size(), small.size() >= AutoDjPlanner.TARGET_SONGS);
        List<AudioTrack> big = AutoDjPlanner.plan(tracks("s", 900), null, opts(true, 0, 0), new Random(1));
        assertTrue("had maksimum: " + big.size(), big.size() <= AutoDjPlanner.MAX_SONGS);
        assertTrue(big.size() >= 900);
    }

    @Test
    public void singleSongRepeatsAndSeededPlanIsDeterministic() {
        List<AudioTrack> one = AutoDjPlanner.plan(tracks("s", 1), null, opts(true, 0, 3), new Random(1));
        assertEquals(3, one.size());
        List<AudioTrack> x = AutoDjPlanner.plan(tracks("s", 9), tracks("j", 2), opts(true, 3, 2), new Random(99));
        List<AudioTrack> y = AutoDjPlanner.plan(tracks("s", 9), tracks("j", 2), opts(true, 3, 2), new Random(99));
        assertEquals(x.size(), y.size());
        for (int i = 0; i < x.size(); i++) {
            assertEquals(x.get(i).uri, y.get(i).uri);
        }
    }

    @Test
    public void songsAreNotChangedByPlanning() {
        List<AudioTrack> songs = tracks("s", 6);
        List<String> before = new ArrayList<>();
        for (AudioTrack t : songs) {
            before.add(t.uri);
        }
        AutoDjPlanner.plan(songs, null, opts(true, 0, 2), new Random(5));
        for (int i = 0; i < songs.size(); i++) {
            assertEquals("senarai input tidak diubah", before.get(i), songs.get(i).uri);
        }
    }

    @Test
    public void newPlanNeverStartsWithPreviousTrack() {
        List<AudioTrack> songs = tracks("s", 5);
        for (long seed = 0; seed < 300; seed++) {
            AudioTrack previous = songs.get((int) (seed % 5));
            List<AudioTrack> plan = AutoDjPlanner.plan(songs, new ArrayList<>(), opts(true, 0, 1), new Random(seed), previous);
            assertNotEquals(previous.uri, plan.get(0).uri);
        }
    }
}
