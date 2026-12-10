package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProtocolHeaderTest {

    private static StreamingConfig base() {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.ICECAST);
        c.setHost("radio.example.invalid");
        c.setMount("/live");
        c.setUsername("source");
        c.setPassword("pw");
        return c;
    }

    @Test
    public void icecastRequestHasSourceLineAndAudioAac() {
        String req = IcecastTransport.buildSourceRequest(base());
        assertTrue(req.startsWith("SOURCE /live HTTP/1.0\r\n"));
        assertTrue(req.contains("Authorization: Basic c291cmNlOnB3\r\n"));
        assertTrue(req.contains("Content-Type: audio/aac\r\n"));
        assertTrue(req.endsWith("\r\n\r\n"));
    }

    @Test
    public void icecastHeaderInjectionIsBlocked() {
        StreamingConfig c = base();
        c.setStationName("Radio\r\nX-Injected: 1");
        String req = IcecastTransport.buildSourceRequest(c);
        assertFalse(req.contains("\r\nX-Injected"));
    }

    @Test
    public void shoutcastLoginLineIncludesStreamId() {
        StreamingConfig c = base();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setStreamId(3);
        String login = ShoutcastTransport.buildSourceLogin(c);
        assertTrue(login.startsWith("pw:#3\r\n"));
        assertTrue(login.contains("content-type:audio/aacp\r\n"));
        assertTrue(login.endsWith("\r\n\r\n"));
    }

    @Test
    public void shoutcastLoginWithoutStreamIdHasPlainPassword() {
        String login = ShoutcastTransport.buildSourceLogin(base());
        assertTrue(login.startsWith("pw\r\n"));
        assertEquals(-1, login.indexOf(":#"));
    }
}
