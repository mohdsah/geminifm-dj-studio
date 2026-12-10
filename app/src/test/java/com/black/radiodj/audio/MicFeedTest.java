package com.black.radiodj.audio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MicFeedTest {

    private static final int CHUNK = 1024;

    private static short[] ramp(int n, int start) {
        short[] d = new short[n];
        for (int i = 0; i < n; i++) {
            d[i] = (short) (start + i);
        }
        return d;
    }

    @Test
    public void silentUntilPrimed() {
        MicFeed feed = new MicFeed(CHUNK);
        AudioBuffer buf = new AudioBuffer(CHUNK * 16);
        buf.writeDropOldest(ramp(300, 100), 0, 300);
        short[] out = new short[CHUNK];
        assertFalse(feed.fill(buf, out));
        for (short s : out) {
            assertEquals(0, s);
        }
        assertEquals("data tidak boleh dimakan sebelum priming", 300, buf.available());
    }

    @Test
    public void passesFullChunksUnchangedOncePrimed() {
        MicFeed feed = new MicFeed(CHUNK);
        AudioBuffer buf = new AudioBuffer(CHUNK * 16);
        short[] data = ramp(CHUNK * 2, 500);
        buf.writeDropOldest(data, 0, data.length);
        short[] out = new short[CHUNK];
        assertTrue(feed.fill(buf, out));
        short[] first = new short[CHUNK];
        System.arraycopy(data, 0, first, 0, CHUNK);
        assertArrayEquals(first, out);
        assertTrue(feed.fill(buf, out));
        short[] second = new short[CHUNK];
        System.arraycopy(data, CHUNK, second, 0, CHUNK);
        assertArrayEquals("tiada sifar disisip di tengah aliran", second, out);
    }

    @Test
    public void underrunFadesOutAndWaitsToRefill() {
        MicFeed feed = new MicFeed(CHUNK);
        AudioBuffer buf = new AudioBuffer(CHUNK * 16);
        short[] big = new short[CHUNK];
        java.util.Arrays.fill(big, (short) 10000);
        buf.writeDropOldest(big, 0, CHUNK);
        short[] out = new short[CHUNK];
        assertTrue(feed.fill(buf, out)); // priming selesai, bacaan penuh

        short[] partial = new short[200];
        java.util.Arrays.fill(partial, (short) 10000);
        buf.writeDropOldest(partial, 0, 200);
        assertTrue(feed.fill(buf, out)); // underrun: 200 sampel
        assertTrue("sampel terakhir mesti dipudarkan ke sifar: " + out[199], Math.abs(out[199]) < 400);
        assertEquals(0, out[200]);
        assertEquals(10000, out[0]);

        buf.writeDropOldest(ramp(300, 1), 0, 300);
        assertFalse("selepas underrun mesti menunggu penimbal terisi semula", feed.fill(buf, out));
        assertEquals("data dikekalkan semasa menunggu", 300, buf.available());
    }

    @Test
    public void discardsOldSamplesWhenLatencyGrows() {
        MicFeed feed = new MicFeed(CHUNK);
        AudioBuffer buf = new AudioBuffer(CHUNK * 64);
        buf.writeDropOldest(ramp(CHUNK * 10, 0), 0, CHUNK * 10);
        short[] out = new short[CHUNK];
        assertTrue(feed.fill(buf, out));
        assertTrue("kelewatan mesti dihadkan, baki: " + buf.available(), buf.available() <= CHUNK * 2);
    }

    @Test
    public void nullSourceGivesSilence() {
        MicFeed feed = new MicFeed(CHUNK);
        short[] out = new short[CHUNK];
        java.util.Arrays.fill(out, (short) 7);
        assertFalse(feed.fill(null, out));
        assertEquals(0, out[0]);
        assertEquals(0, out[CHUNK - 1]);
    }

    @Test
    public void resetRequiresPrimingAgain() {
        MicFeed feed = new MicFeed(CHUNK);
        AudioBuffer buf = new AudioBuffer(CHUNK * 16);
        buf.writeDropOldest(ramp(CHUNK, 1), 0, CHUNK);
        short[] out = new short[CHUNK];
        assertTrue(feed.fill(buf, out));
        feed.reset();
        buf.writeDropOldest(ramp(100, 1), 0, 100);
        assertFalse(feed.fill(buf, out));
    }
}
