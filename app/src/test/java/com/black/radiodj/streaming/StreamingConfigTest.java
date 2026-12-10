package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class StreamingConfigTest {

    @Test
    public void defaultTestConfigIsValid() {
        assertNull(new StreamingConfig().validate());
    }

    @Test
    public void rejectsNon44100SampleRate() {
        StreamingConfig c = new StreamingConfig();
        c.setSampleRate(48000);
        assertNotNull(c.validate());
    }

    @Test
    public void rejectsUnsupportedBitrate() {
        StreamingConfig c = new StreamingConfig();
        c.setBitrateKbps(100);
        assertNotNull(c.validate());
    }

    @Test
    public void networkDestinationNeedsHost() {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.ICECAST);
        c.setHost("");
        assertNotNull(c.validate());
        c.setHost("example.invalid");
        c.setMount("live");
        assertNotNull(c.validate());
        c.setMount("/live");
        assertNull(c.validate());
    }

    @Test
    public void passwordIsNeverInToString() {
        StreamingConfig c = new StreamingConfig();
        c.setPassword("rahsia123");
        assertFalse(c.toString().contains("rahsia123"));
        assertEquals(true, c.toString().contains("password=***"));
    }
}
