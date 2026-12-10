package com.black.radiodj.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

public class VersionCheckerTest {

    private static final String SAMPLE = "{\n  \"versionCode\": 3,\n  \"versionName\": \"1.2.0\",\n"
            + "  \"url\": \"https://example.com/geminifm.apk\",\n"
            + "  \"message\": \"Baris 1\\nBaris \\\"dua\\\"\",\n  \"force\": false\n}";

    @Test
    public void parsesAllFields() {
        VersionChecker.Info i = VersionChecker.parse(SAMPLE);
        assertNotNull(i);
        assertEquals(3L, i.versionCode);
        assertEquals("1.2.0", i.versionName);
        assertEquals("https://example.com/geminifm.apk", i.url);
        assertEquals("Baris 1\nBaris \"dua\"", i.message);
        assertFalse(i.force);
    }

    @Test
    public void forceFlagAndMinimalJson() {
        VersionChecker.Info i = VersionChecker.parse("{\"versionCode\":9,\"force\":true}");
        assertNotNull(i);
        assertTrue(i.force);
        assertEquals("", i.versionName);
        assertNull(i.url);
    }

    @Test
    public void rejectsInvalidInput() {
        assertNull(VersionChecker.parse(null));
        assertNull(VersionChecker.parse(""));
        assertNull(VersionChecker.parse("<html>404</html>"));
        assertNull(VersionChecker.parse("{\"versionName\":\"1.0\"}"));
        assertNull(VersionChecker.parse("{\"versionCode\":\"abc\"}"));
    }

    @Test
    public void nonHttpsUpdateLinkIsDropped() {
        VersionChecker.Info i = VersionChecker.parse("{\"versionCode\":4,\"url\":\"http://evil.example/a.apk\"}");
        assertNotNull(i);
        assertNull(i.url);
        assertFalse(VersionChecker.isHttps("http://x"));
        assertFalse(VersionChecker.isHttps(""));
        assertFalse(VersionChecker.isHttps(null));
        assertTrue(VersionChecker.isHttps("HTTPS://x.example/v.json"));
    }

    @Test
    public void isNewerComparesVersionCode() {
        VersionChecker.Info i = VersionChecker.parse(SAMPLE);
        assertTrue(VersionChecker.isNewer(2, i));
        assertFalse(VersionChecker.isNewer(3, i));
        assertFalse(VersionChecker.isNewer(4, i));
        assertFalse(VersionChecker.isNewer(1, null));
    }

    @Test
    public void fetchRefusesCleartextAndEmptyUrlByDefault() {
        assertNull(VersionChecker.fetch("http://127.0.0.1:1/v.json", 500));
        assertNull(VersionChecker.fetch("", 500));
        assertNull(VersionChecker.fetch(null, 500));
    }

    private interface Responder {
        String respond();
    }

    private static ServerSocket serve(final Responder r) throws IOException {
        final ServerSocket ss = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread(() -> {
            try (Socket s = ss.accept()) {
                InputStream in = s.getInputStream();
                StringBuilder head = new StringBuilder();
                int b;
                while ((b = in.read()) >= 0) {
                    head.append((char) b);
                    if (head.toString().endsWith("\r\n\r\n")) {
                        break;
                    }
                }
                OutputStream out = s.getOutputStream();
                out.write(r.respond().getBytes(StandardCharsets.UTF_8));
                out.flush();
            } catch (IOException ignored) {
                // ditutup
            }
        });
        t.setDaemon(true);
        t.start();
        return ss;
    }

    @Test
    public void fetchReadsJsonFromServer() throws IOException {
        ServerSocket ss = serve(() -> "HTTP/1.0 200 OK\r\nContent-Type: application/json\r\n\r\n" + SAMPLE);
        try {
            VersionChecker.Info i = VersionChecker.fetch("http://127.0.0.1:" + ss.getLocalPort() + "/v.json", 2000, true);
            assertNotNull(i);
            assertEquals(3L, i.versionCode);
        } finally {
            ss.close();
        }
    }

    @Test
    public void fetchHandlesErrorsAndOversizeAndUnreachable() throws IOException {
        ServerSocket notFound = serve(() -> "HTTP/1.0 404 Not Found\r\n\r\nno");
        try {
            assertNull(VersionChecker.fetch("http://127.0.0.1:" + notFound.getLocalPort() + "/v.json", 2000, true));
        } finally {
            notFound.close();
        }
        final StringBuilder big = new StringBuilder("HTTP/1.0 200 OK\r\n\r\n{\"versionCode\":5,\"message\":\"");
        for (int i = 0; i < VersionChecker.MAX_BYTES + 100; i++) {
            big.append('x');
        }
        big.append("\"}");
        ServerSocket huge = serve(big::toString);
        try {
            assertNull(VersionChecker.fetch("http://127.0.0.1:" + huge.getLocalPort() + "/v.json", 2000, true));
        } finally {
            huge.close();
        }
        int freePort;
        try (ServerSocket tmp = new ServerSocket(0)) {
            freePort = tmp.getLocalPort();
        }
        assertNull(VersionChecker.fetch("http://127.0.0.1:" + freePort + "/v.json", 500, true));
    }
}
