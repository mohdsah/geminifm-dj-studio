package com.black.radiodj.audio;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MicProcessorTest {

    private static final int SR = 44100;

    private static float sine(int n, float amp, float hz) {
        return (float) (amp * Math.sin(2 * Math.PI * hz * n / SR));
    }

    @Test
    public void highPassRemovesDcOffset() {
        MicProcessor p = new MicProcessor(SR);
        p.setGateEnabled(false);
        float last = 0;
        for (int i = 0; i < SR; i++) {
            last = p.process(1000f);
        }
        assertTrue("DC mesti dibuang, nilai akhir: " + last, Math.abs(last) < 5f);
    }

    @Test
    public void gateSilencesLowLevelNoise() {
        MicProcessor p = new MicProcessor(SR);
        float peak = 0;
        for (int i = 0; i < SR; i++) {
            float noise = sine(i, 100f, 1234f); // di bawah ambang tutup (180)
            float out = p.process(noise);
            if (i > SR / 2) {
                peak = Math.max(peak, Math.abs(out));
            }
        }
        assertTrue("bunyi perlahan mesti disenyapkan, puncak: " + peak, peak < 5f);
        assertFalse(p.isGateOpen());
    }

    @Test
    public void gatePassesSpeechLevelSignal() {
        MicProcessor p = new MicProcessor(SR);
        float peak = 0;
        for (int i = 0; i < SR / 2; i++) {
            float out = p.process(sine(i, 8000f, 500f));
            if (i > SR / 10) {
                peak = Math.max(peak, Math.abs(out));
            }
        }
        assertTrue("isyarat suara mesti lalu hampir penuh, puncak: " + peak, peak > 7000f);
        assertTrue(p.isGateOpen());
    }

    @Test
    public void gateOpensSmoothlyWithoutHardJump() {
        MicProcessor p = new MicProcessor(SR);
        for (int i = 0; i < SR / 4; i++) {
            p.process(0f);
        }
        float first = Math.abs(p.process(8000f));
        assertTrue("sampel pertama selepas senyap tidak boleh melompat penuh: " + first, first < 8000f * 0.2f);
    }

    @Test
    public void gateClosesAfterSpeechStops() {
        MicProcessor p = new MicProcessor(SR);
        for (int i = 0; i < SR / 2; i++) {
            p.process(sine(i, 8000f, 500f));
        }
        assertTrue(p.isGateOpen());
        for (int i = 0; i < SR; i++) {
            p.process(0f);
        }
        assertFalse("gate mesti menutup selepas senyap", p.isGateOpen());
    }

    @Test
    public void disabledGatePassesQuietSignal() {
        MicProcessor p = new MicProcessor(SR);
        p.setGateEnabled(false);
        float peak = 0;
        for (int i = 0; i < SR / 2; i++) {
            float out = p.process(sine(i, 100f, 1234f));
            if (i > SR / 10) {
                peak = Math.max(peak, Math.abs(out));
            }
        }
        assertTrue("tanpa gate, isyarat perlahan mesti kekal: " + peak, peak > 80f);
    }
}
