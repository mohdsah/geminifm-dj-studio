package com.black.radiodj.music;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class AutoDjRequestQueueTest {

    private static AudioTrack t(int n) {
        return new AudioTrack(n, "content://t/" + n, "Lagu " + n, "Artis", "", 1000L, 1L);
    }

    @Test
    public void fifoOrder() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        assertEquals(AutoDjRequestQueue.Result.QUEUED, q.offer(t(1), null));
        assertEquals(AutoDjRequestQueue.Result.QUEUED, q.offer(t(2), null));
        assertEquals(AutoDjRequestQueue.Result.QUEUED, q.offer(t(3), null));
        assertEquals(1, q.poll(null).id);
        assertEquals(2, q.poll(null).id);
        assertEquals(3, q.poll(null).id);
        assertNull(q.poll(null));
    }

    @Test
    public void rejectsCurrentlyPlayingSong() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        assertEquals(AutoDjRequestQueue.Result.ALREADY_PLAYING, q.offer(t(1), t(1)));
        assertEquals(0, q.size());
    }

    @Test
    public void rejectsDuplicateWaitingSong() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        q.offer(t(1), null);
        assertEquals(AutoDjRequestQueue.Result.DUPLICATE, q.offer(t(1), t(9)));
        assertEquals(1, q.size());
    }

    @Test
    public void limitsQueueSize() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(2);
        q.offer(t(1), null);
        q.offer(t(2), null);
        assertEquals(AutoDjRequestQueue.Result.FULL, q.offer(t(3), null));
        assertEquals(2, q.size());
        q.poll(null);
        assertEquals(AutoDjRequestQueue.Result.QUEUED, q.offer(t(3), null));
    }

    @Test
    public void checkDoesNotMutateAndIgnoresCapacity() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(1);
        q.offer(t(1), null);
        assertEquals(AutoDjRequestQueue.Result.QUEUED, q.check(t(2), null)); // penuh tidak diperiksa oleh check
        assertEquals(1, q.size());
    }

    @Test
    public void pollSkipsAndDiscardsExcludedTracks() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        q.offer(t(1), null);
        q.offer(t(2), null);
        q.offer(t(3), null);
        Set<String> bad = new HashSet<>();
        bad.add(t(1).uri);
        bad.add(t(2).uri);
        assertEquals(3, q.poll(bad).id);
        assertNull(q.poll(bad));
        assertEquals(0, q.size());
    }

    @Test
    public void clearEmptiesQueue() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        q.offer(t(1), null);
        q.clear();
        assertEquals(0, q.size());
        assertTrue(q.snapshot().isEmpty());
    }

    @Test
    public void peekDoesNotRemoveAndSkipsExcluded() {
        AutoDjRequestQueue q = new AutoDjRequestQueue(5);
        q.offer(t(1), null);
        q.offer(t(2), null);
        assertEquals(1, q.peek(null).id);
        assertEquals(2, q.size());
        Set<String> bad = new HashSet<>();
        bad.add(t(1).uri);
        assertEquals(2, q.peek(bad).id);
        assertEquals(1, q.size()); // lagu rosak dibuang, yang sah kekal
        assertEquals(2, q.poll(bad).id);
        assertNull(q.peek(bad));
    }
}
