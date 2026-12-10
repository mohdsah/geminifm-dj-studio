package com.black.radiodj.audio;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AudioEncoderAdtsTest {

    @Test
    public void stereo44100HeaderBytes() {
        // payload 300 -> frame length 307 (0x133)
        byte[] h = AudioEncoder.buildAdtsHeader(300, 44100, 2);
        assertEquals(7, h.length);
        assertEquals((byte) 0xFF, h[0]);
        assertEquals((byte) 0xF1, h[1]);
        assertEquals((byte) 0x50, h[2]); // AAC-LC, index 4 (44100), channel bit 0
        assertEquals((byte) 0x80, h[3]); // channel config 2, frame length bits 12-11 = 0
        assertEquals((byte) 0x26, h[4]); // (307 >> 3) & 0xFF
        assertEquals((byte) 0x7F, h[5]); // ((307 & 7) << 5) | 0x1F
        assertEquals((byte) 0xFC, h[6]);
    }

    @Test
    public void monoHeaderSetsChannelBits() {
        byte[] h = AudioEncoder.buildAdtsHeader(300, 44100, 1);
        assertEquals((byte) 0x50, h[2]);
        assertEquals((byte) 0x40, h[3]); // channel config 1
    }

    @Test
    public void frameLengthSpansTwoBytes() {
        // payload 2000 -> frame length 2007 = 0x7D7
        byte[] h = AudioEncoder.buildAdtsHeader(2000, 44100, 2);
        int length = ((h[3] & 0x03) << 11) | ((h[4] & 0xFF) << 3) | ((h[5] & 0xE0) >> 5);
        assertEquals(2007, length);
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedSampleRateRejected() {
        AudioEncoder.buildAdtsHeader(300, 50000, 2);
    }

    @Test(expected = IllegalArgumentException.class)
    public void unsupportedChannelsRejected() {
        AudioEncoder.buildAdtsHeader(300, 44100, 6);
    }
}
