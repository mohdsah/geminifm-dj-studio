package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BitrateMeterTest {

    @Test
    public void noDataIsZero() {
        BitrateMeter m = new BitrateMeter(5000);
        assertEquals(0.0, m.kbps(1000), 0.0001);
    }

    @Test
    public void computesRateFromRealBytes() {
        BitrateMeter m = new BitrateMeter(5000);
        // 16000 byte/saat = 128 kbps
        for (int i = 0; i <= 4; i++) {
            m.record(1000L + i * 1000L, i * 16000L);
        }
        assertEquals(128.0, m.kbps(5000L), 0.5);
    }

    @Test
    public void decaysToZeroWhenStalled() {
        BitrateMeter m = new BitrateMeter(5000);
        m.record(0L, 0L);
        m.record(1000L, 16000L);
        assertTrue(m.kbps(1000L) > 0.0);
        assertEquals(0.0, m.kbps(20000L), 0.0001);
    }

    @Test
    public void resetClearsSamples() {
        BitrateMeter m = new BitrateMeter(5000);
        m.record(0L, 0L);
        m.record(1000L, 16000L);
        m.reset();
        assertEquals(0.0, m.kbps(1000L), 0.0001);
    }
}
