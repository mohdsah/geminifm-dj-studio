package com.black.radiodj.request;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjRequestQueue.Result;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class RequestDispatcherTest {

    private static final long GAP = 120_000L;

    private static AudioTrack t(int n) {
        return new AudioTrack(n, "content://t/" + n, "Lagu " + n, "A", "", 1000L, 1L);
    }

    private static Map<String, AudioTrack> songs() {
        Map<String, AudioTrack> m = new HashMap<>();
        for (int i = 1; i <= 3; i++) {
            m.put(CatalogBuilder.idOf("content://t/" + i), t(i));
        }
        return m;
    }

    private static RemoteRequest req(int song, String mode) {
        return new RemoteRequest(1, CatalogBuilder.idOf("content://t/" + song), mode, "x", "");
    }

    /** Sasaran palsu yang merekod panggilan. */
    private static final class FakeTarget implements RequestDispatcher.Target {
        boolean active = true;
        Result queueResult = Result.QUEUED;
        Result nowResult = Result.PLAYING_NOW;
        final List<String> calls = new ArrayList<>();

        @Override public boolean isAutoDjActive() { return active; }
        @Override public Result queueNext(AudioTrack track) { calls.add("queue:" + track.id); return queueResult; }
        @Override public Result playNow(AudioTrack track) { calls.add("now:" + track.id); return nowResult; }
    }

    @Test
    public void rejectsWhenAutoDjOff() {
        FakeTarget f = new FakeTarget();
        f.active = false;
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(1, "next"), songs(), f, true, GAP, 0);
        assertFalse(o.accepted);
        assertEquals("autodj_off", o.reason);
        assertTrue(f.calls.isEmpty());
    }

    @Test
    public void rejectsSongNotInCurrentAutoDjList() {
        FakeTarget f = new FakeTarget();
        RemoteRequest r = new RemoteRequest(1, CatalogBuilder.idOf("content://t/99"), "next", "x", "");
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(r, songs(), f, true, GAP, 0);
        assertFalse(o.accepted);
        assertEquals("not_in_list", o.reason);
        assertTrue(f.calls.isEmpty());
    }

    @Test
    public void nextModeQueuesSong() {
        FakeTarget f = new FakeTarget();
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(2, "next"), songs(), f, true, GAP, 0);
        assertTrue(o.accepted);
        assertEquals("queued", o.reason);
        assertEquals(List.of("queue:2"), f.calls);
    }

    @Test
    public void nowModePlaysImmediatelyWhenAllowed() {
        FakeTarget f = new FakeTarget();
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(2, "now"), songs(), f, true, GAP, 1_000_000L);
        assertTrue(o.accepted);
        assertEquals("now", o.reason);
        assertEquals(List.of("now:2"), f.calls);
    }

    @Test
    public void nowModeDowngradedWhenDjDisallows() {
        FakeTarget f = new FakeTarget();
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(2, "now"), songs(), f, false, GAP, 1_000_000L);
        assertTrue(o.accepted);
        assertEquals("downgraded", o.reason);
        assertEquals(List.of("queue:2"), f.calls);
    }

    @Test
    public void secondImmediateWithinGapIsDowngraded() {
        FakeTarget f = new FakeTarget();
        RequestDispatcher d = new RequestDispatcher();
        d.handle(req(1, "now"), songs(), f, true, GAP, 1_000_000L);
        RequestDispatcher.Outcome o = d.handle(req(2, "now"), songs(), f, true, GAP, 1_000_000L + 60_000L);
        assertEquals("downgraded", o.reason);
        assertEquals(List.of("now:1", "queue:2"), f.calls);
        // selepas jarak minimum, dibenarkan semula
        RequestDispatcher.Outcome o3 = d.handle(req(3, "now"), songs(), f, true, GAP, 1_000_000L + GAP + 1);
        assertEquals("now", o3.reason);
    }

    @Test
    public void failedImmediateDoesNotStartTheGapTimer() {
        FakeTarget f = new FakeTarget();
        f.nowResult = Result.ALREADY_PLAYING;
        RequestDispatcher d = new RequestDispatcher();
        d.handle(req(1, "now"), songs(), f, true, GAP, 1_000_000L);
        f.nowResult = Result.PLAYING_NOW;
        RequestDispatcher.Outcome o = d.handle(req(2, "now"), songs(), f, true, GAP, 1_000_000L + 1000L);
        assertEquals("now", o.reason);
    }

    @Test
    public void mixerRejectionsAreMappedToReasons() {
        Map<Result, String> expected = new HashMap<>();
        expected.put(Result.ALREADY_PLAYING, "already_playing");
        expected.put(Result.DUPLICATE, "duplicate");
        expected.put(Result.FULL, "full");
        expected.put(Result.UNPLAYABLE, "unplayable");
        expected.put(Result.NOT_AUTODJ, "autodj_off");
        for (Map.Entry<Result, String> e : expected.entrySet()) {
            FakeTarget f = new FakeTarget();
            f.queueResult = e.getKey();
            RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(1, "next"), songs(), f, true, GAP, 0);
            assertFalse(e.getKey().name(), o.accepted);
            assertEquals(e.getValue(), o.reason);
        }
    }

    @Test
    public void immediateRequestSavedAsQueuedByMixerIsReportedAsDowngraded() {
        FakeTarget f = new FakeTarget();
        f.nowResult = Result.QUEUED; // contoh: muzik dijeda, mixer hanya menyimpan
        RequestDispatcher.Outcome o = new RequestDispatcher().handle(req(1, "now"), songs(), f, true, GAP, 1_000_000L);
        assertTrue(o.accepted);
        assertEquals("downgraded", o.reason);
    }
}
