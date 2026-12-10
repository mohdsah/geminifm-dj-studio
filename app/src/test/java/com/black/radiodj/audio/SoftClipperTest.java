package com.black.radiodj.audio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SoftClipperTest {

    @Test
    public void belowKneeIsUntouched() {
        assertEquals(1000f, SoftClipper.clip(1000f), 0.0001);
        assertEquals(-20000f, SoftClipper.clip(-20000f), 0.0001);
        assertEquals(SoftClipper.KNEE, SoftClipper.clip(SoftClipper.KNEE), 0.001);
    }

    @Test
    public void neverExceedsFullScale() {
        float[] inputs = {30000f, 40000f, 100000f, 1e6f, -40000f, -1e7f};
        for (float in : inputs) {
            assertTrue("melebihi skala penuh untuk " + in, Math.abs(SoftClipper.clip(in)) <= SoftClipper.FULL_SCALE);
        }
    }

    @Test
    public void isMonotonicAndContinuous() {
        float prev = SoftClipper.clip(0f);
        for (float x = 1f; x < 200000f; x += 37f) {
            float y = SoftClipper.clip(x);
            assertTrue("mesti menaik pada " + x, y >= prev);
            assertTrue("lompatan terlalu besar pada " + x, y - prev < 40f);
            prev = y;
        }
    }

    @Test
    public void isOddSymmetric() {
        assertEquals(-SoftClipper.clip(45000f), SoftClipper.clip(-45000f), 0.0001);
    }

    @Test
    public void doesNotReduceGainOfSignalsBelowKnee() {
        // Lagu pada paras normal tidak boleh direndahkan apabila isyarat lain menambah puncak seketika.
        float music = 15000f;
        assertEquals(music, SoftClipper.clip(music), 0.0001);
    }
}
