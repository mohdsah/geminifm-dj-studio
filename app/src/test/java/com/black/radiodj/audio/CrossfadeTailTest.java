package com.black.radiodj.audio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

public class CrossfadeTailTest {

    private static short[] ramp(int shorts, int start) {
        short[] s = new short[shorts];
        for (int i = 0; i < shorts; i++) {
            s[i] = (short) (start + i);
        }
        return s;
    }

    @Test
    public void streamThroughDelayLineKeepsOrderAndHoldsExactlyCapacity() {
        CrossfadeTail t = new CrossfadeTail(1000);
        Random rnd = new Random(7);
        short[] all = ramp(10_000, 0);
        short[] written = new short[all.length];
        int w = 0;
        int p = 0;
        while (p < all.length) {
            int n = Math.min(all.length - p, 2 * (1 + rnd.nextInt(300))); // potongan genap, saiz berbeza
            short[] chunk = new short[n];
            System.arraycopy(all, p, chunk, 0, n);
            p += n;
            short[] out = t.push(chunk);
            System.arraycopy(out, 0, written, w, out.length);
            w += out.length;
        }
        assertEquals(all.length - 1000, w);
        assertEquals(1000, t.size());
        assertTrue(t.isFull());
        short[] rest = t.drain();
        System.arraycopy(rest, 0, written, w, rest.length);
        for (int i = 0; i < all.length; i++) {
            assertEquals("sampel " + i, all[i], written[i]);
        }
        assertEquals(0, t.size());
    }

    @Test
    public void chunkLargerThanCapacityStillOrdered() {
        CrossfadeTail t = new CrossfadeTail(100);
        short[] out = t.push(ramp(1000, 0));
        assertEquals(900, out.length);
        assertEquals(0, out[0]);
        assertEquals(899, out[899]);
        short[] rest = t.drain();
        assertEquals(100, rest.length);
        assertEquals(900, rest[0]);
        assertEquals(999, rest[99]);
    }

    @Test
    public void zeroCapacityPassesThrough() {
        CrossfadeTail t = new CrossfadeTail(0);
        short[] c = ramp(20, 5);
        assertEquals(c.length, t.push(c).length);
        assertEquals(0, t.size());
        assertFalse(t.isFull());
    }

    @Test
    public void shortTrackLeavesTailPartiallyFilled() {
        CrossfadeTail t = new CrossfadeTail(1000);
        assertEquals(0, t.push(ramp(400, 0)).length);
        assertEquals(400, t.size());
        assertFalse(t.isFull());
    }

    @Test
    public void mixStartsAsOldEndsAsNewAndKeepsPower() {
        int frames = 2000;
        CrossfadeTail t = new CrossfadeTail(frames * 2);
        short[] old = new short[frames * 2];
        short[] neu = new short[frames * 2];
        for (int i = 0; i < old.length; i++) {
            old[i] = 10000;
            neu[i] = 10000;
        }
        t.push(old);
        short[] mixed = t.mixIn(neu, frames, 0, frames);
        // awal: hampir sepenuhnya lagu lama, akhir: hampir sepenuhnya lagu baharu (nilai sama => jumlah ~ 10000..14142)
        assertTrue(Math.abs(mixed[0] - 10000) < 200);
        assertTrue(Math.abs(mixed[mixed.length - 2] - 10000) < 200);
        // tengah: kuasa sama untuk isyarat sefasa = sqrt(2) kali ganda
        int mid = frames; // sampel stereo kiri di tengah
        assertTrue(Math.abs(mixed[mid] - 14142) < 150);
    }

    @Test
    public void mixIsMonotonicBetweenOldAndNewLevels() {
        int frames = 1000;
        CrossfadeTail t = new CrossfadeTail(frames * 2);
        short[] old = new short[frames * 2];
        short[] neu = new short[frames * 2];
        java.util.Arrays.fill(old, (short) 20000);
        java.util.Arrays.fill(neu, (short) 0);
        t.push(old);
        short[] mixed = t.mixIn(neu, frames, 0, frames);
        for (int i = 2; i < mixed.length; i += 2) {
            assertTrue("lagu lama mesti makin perlahan", mixed[i] <= mixed[i - 2]);
        }
        assertTrue(mixed[mixed.length - 2] < 100);
    }

    @Test
    public void partialMixThenFadeOutCoversWholeTail() {
        int frames = 1000;
        CrossfadeTail t = new CrossfadeTail(frames * 2);
        t.push(ramp(frames * 2, 1000));
        short[] part = t.mixIn(new short[600], 300, 0, frames);
        assertEquals(600, part.length);
        short[] rest = t.fadeOutFrom(300, frames);
        assertEquals((frames - 300) * 2, rest.length);
        assertTrue(Math.abs(rest[rest.length - 2]) < Math.abs(rest[0]) + 1);
    }

    @Test
    public void noClippingOnLoudSignals() {
        int frames = 500;
        CrossfadeTail t = new CrossfadeTail(frames * 2);
        short[] loud = new short[frames * 2];
        java.util.Arrays.fill(loud, Short.MAX_VALUE);
        t.push(loud);
        short[] mixed = t.mixIn(loud, frames, 0, frames);
        for (short s : mixed) {
            assertTrue(s > 0);
        }
    }
}
