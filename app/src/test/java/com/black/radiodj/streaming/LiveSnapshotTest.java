package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LiveSnapshotTest {

    private static LiveSnapshot snap(StreamingStatus st, boolean busy, boolean canReconnect, long ms) {
        return new LiveSnapshot(st, "mesej", "Stesen", "Server", busy, canReconnect, 12.5, 128, ms, 100L, 2L, 1);
    }

    @Test
    public void offlineSnapshotHasNoFakeValues() {
        LiveSnapshot s = LiveSnapshot.offline();
        assertEquals(StreamingStatus.OFFLINE, s.status);
        assertFalse(s.busy);
        assertEquals(0.0, s.uploadKbps, 0.0001);
        assertEquals(0L, s.broadcastMs);
        assertEquals(0L, s.bytesSent);
    }

    @Test
    public void liveOnlyWhenStatusIsLive() {
        assertTrue(snap(StreamingStatus.LIVE, true, true, 5000).isLive());
        assertFalse(snap(StreamingStatus.SOURCE_CONNECTED, true, true, 0).isLive());
        assertFalse(snap(StreamingStatus.AUTHENTICATING, true, true, 0).isLive());
    }

    @Test
    public void reconnectButtonOnlyForErrorOrReconnecting() {
        assertTrue(snap(StreamingStatus.ERROR, false, true, 0).showReconnect());
        assertTrue(snap(StreamingStatus.RECONNECTING, true, true, 0).showReconnect());
        assertFalse(snap(StreamingStatus.LIVE, true, true, 0).showReconnect());
        assertFalse(snap(StreamingStatus.OFFLINE, false, true, 0).showReconnect());
        assertFalse(snap(StreamingStatus.ERROR, false, false, 0).showReconnect());
    }

    @Test
    public void negativeDurationIsClamped() {
        assertEquals(0L, snap(StreamingStatus.LIVE, true, true, -50).broadcastMs);
    }
}
