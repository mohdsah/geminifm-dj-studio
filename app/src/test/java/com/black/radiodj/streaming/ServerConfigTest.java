package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ServerConfigTest {

    private static ServerConfig icecast() {
        ServerConfig c = ServerConfig.create("Stesen Utama", ServerConfig.Type.ICECAST);
        c.setHost("radio.example.invalid");
        c.setPort(8000);
        c.setMount("/live");
        c.setPassword("rahsia-ujian");
        return c;
    }

    @Test
    public void mapsToStreamingConfig() {
        StreamingConfig s = icecast().toStreamingConfig();
        assertEquals(StreamingConfig.Destination.ICECAST, s.getDestination());
        assertEquals("radio.example.invalid", s.getHost());
        assertEquals(8000, s.getPort());
        assertEquals("/live", s.getMount());
        assertEquals("rahsia-ujian", s.getPassword());
    }

    @Test
    public void shoutcastTypeMapsToShoutcastDestination() {
        ServerConfig c = ServerConfig.create("SC", ServerConfig.Type.SHOUTCAST);
        c.setHost("sc.example.invalid");
        assertEquals(StreamingConfig.Destination.SHOUTCAST, c.toStreamingConfig().getDestination());
    }

    @Test
    public void validRequiresName() {
        ServerConfig c = icecast();
        c.setName("");
        assertNotNull(c.validate());
        c.setName("Nama");
        assertNull(c.validate());
    }

    @Test
    public void passwordNeverInToString() {
        assertFalse(icecast().toString().contains("rahsia-ujian"));
        assertTrue(icecast().toString().contains("password=***"));
    }

    @Test
    public void createAssignsId() {
        assertFalse(ServerConfig.create("a", ServerConfig.Type.ICECAST).getId().isEmpty());
    }
}
