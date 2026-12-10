package com.black.radiodj.streaming;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfigSecurityValidationTest {

    private static StreamingConfig icecast() {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.ICECAST);
        c.setHost("radio.example.invalid");
        c.setMount("/live");
        return c;
    }

    @Test
    public void rejectsHostWithSlashSpaceOrCredentials() {
        String[] bad = {"a b.com", "host/path", "user@host", "host?x=1", "..", "-host", "host.", "ho..st"};
        for (String h : bad) {
            StreamingConfig c = icecast();
            c.setHost(h);
            assertNotNull("host sepatutnya ditolak: " + h, c.validate());
        }
    }

    @Test
    public void acceptsHostnameIpv4AndIpv6() {
        String[] good = {"radio.example.com", "192.168.1.10", "localhost", "::1", "2001:db8::1"};
        for (String h : good) {
            StreamingConfig c = icecast();
            c.setHost(h);
            assertNull("host sepatutnya sah: " + h, c.validate());
        }
    }

    @Test
    public void rejectsBadMountAndUsername() {
        StreamingConfig c = icecast();
        c.setMount("/live?x=1");
        assertNotNull(c.validate());
        c.setMount("/a/../b");
        assertNotNull(c.validate());
        c.setMount("/live");
        c.setUsername("so:urce");
        assertNotNull(c.validate());
        c.setUsername("source");
        assertNull(c.validate());
    }

    @Test
    public void rejectsPasswordWithControlCharacters() {
        StreamingConfig c = icecast();
        c.setPassword("abc\r\nX-Injected: 1");
        assertNotNull(c.validate());
    }

    @Test
    public void shoutcastLoginNeverCarriesInjectedHeader() {
        StreamingConfig c = icecast();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setPassword("pw\r\nicy-name:Palsu");
        String login = ShoutcastTransport.buildSourceLogin(c);
        assertFalse(login.contains("\r\nicy-name:Palsu"));
        assertTrue(login.startsWith("pw"));
    }

    @Test
    public void passwordNeverAppearsInIcecastRequestLine() {
        StreamingConfig c = icecast();
        c.setPassword("rahsia-ujian-123");
        String req = IcecastTransport.buildSourceRequest(c);
        String firstLine = req.substring(0, req.indexOf("\r\n"));
        assertFalse(firstLine.contains("rahsia-ujian-123"));
        assertFalse(req.contains("rahsia-ujian-123"));
    }
}
