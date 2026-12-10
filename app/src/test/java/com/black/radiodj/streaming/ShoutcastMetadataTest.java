package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

public class ShoutcastMetadataTest {

    private static StreamingConfig cfg(int port, int streamId, String admin) {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setHost("127.0.0.1");
        c.setPort(port);
        c.setStreamId(streamId);
        c.setPassword("source-pw");
        c.setAdminPassword(admin);
        c.setConnectTimeoutMs(2000);
        return c;
    }

    // ---------- Pembinaan permintaan ----------

    @Test
    public void buildsV2RequestWithBasicAuthAndNoPasswordInUrl() {
        String req = ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, "rahsia-admin"), "Lagu Satu", "Artis");
        assertNotNull(req);
        String line = req.substring(0, req.indexOf("\r\n"));
        assertEquals("GET /admin.cgi?sid=1&mode=updinfo&song=Artis+-+Lagu+Satu HTTP/1.0", line);
        String expected = "Authorization: Basic "
                + Base64.getEncoder().encodeToString("admin:rahsia-admin".getBytes(StandardCharsets.UTF_8));
        assertTrue(req.contains(expected + "\r\n"));
        assertFalse("password admin tidak boleh dalam URL", line.contains("rahsia-admin"));
        assertFalse("password source tidak digunakan", req.contains("source-pw"));
        assertTrue(req.endsWith("\r\n\r\n"));
    }

    @Test
    public void unsupportedCasesReturnNull() {
        assertNull("v1 (stream ID 0) hanya menerima password dalam URL: tidak disokong",
                ShoutcastTransport.buildMetadataRequest(cfg(8000, 0, "x"), "Lagu", "A"));
        assertNull("tanpa password admin", ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, ""), "Lagu", "A"));
        assertNull(ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, "x"), "  ", "A"));
        assertNull(ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, "x"), null, "A"));
        assertNull(ShoutcastTransport.buildMetadataRequest(null, "Lagu", "A"));
    }

    @Test
    public void titleIsUrlEncodedAndCannotInjectHeaders() {
        String req = ShoutcastTransport.buildMetadataRequest(cfg(8000, 2, "x"), "A&B=C\r\nX-Injected: 1", "");
        String line = req.substring(0, req.indexOf("\r\n"));
        assertTrue(line.contains("A%26B%3DC%0D%0AX-Injected%3A+1"));
        assertFalse("tiada pengepala tambahan disuntik", req.contains("\r\nX-Injected"));
        String unicode = ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, "x"), "Lagu Dusun \u00e9", "");
        assertTrue(unicode.contains("song=Lagu+Dusun+%C3%A9"));
    }

    @Test
    public void titleWithoutArtistIsUsedAlone() {
        String req = ShoutcastTransport.buildMetadataRequest(cfg(8000, 1, "x"), "Hanya Tajuk", null);
        assertTrue(req.startsWith("GET /admin.cgi?sid=1&mode=updinfo&song=Hanya+Tajuk HTTP/1.0"));
    }

    @Test
    public void adminPasswordWithControlCharactersFailsValidation() {
        StreamingConfig c = cfg(8000, 1, "ab\r\ncd");
        c.setHost("radio.example.invalid");
        assertNotNull(c.validate());
    }

    // ---------- Hujung ke hujung (pelayan palsu) ----------

    private final List<ServerSocket> sockets = new ArrayList<>();
    private final List<String> metadataRequests = Collections.synchronizedList(new ArrayList<>());

    @After
    public void tearDown() {
        for (ServerSocket s : sockets) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Sambungan source dijawab OK2; permintaan GET direkod dan dijawab 200. */
    private int serve() throws IOException {
        ServerSocket ss = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        sockets.add(ss);
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Socket s = ss.accept();
                    Thread h = new Thread(() -> handle(s));
                    h.setDaemon(true);
                    h.start();
                }
            } catch (IOException ignored) {
            }
        });
        t.setDaemon(true);
        t.start();
        return ss.getLocalPort();
    }

    private void handle(Socket sock) {
        try (Socket s = sock) {
            InputStream in = s.getInputStream();
            StringBuilder sb = new StringBuilder();
            int b;
            while ((b = in.read()) >= 0) {
                sb.append((char) b);
                if (sb.length() >= 4 && sb.substring(sb.length() - 4).equals("\r\n\r\n")) {
                    break;
                }
            }
            OutputStream out = s.getOutputStream();
            if (sb.toString().startsWith("GET ")) {
                metadataRequests.add(sb.toString());
                out.write("HTTP/1.0 200 OK\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
                return;
            }
            out.write("OK2\r\nicy-caps:11\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            byte[] buf = new byte[1024];
            while (in.read(buf) >= 0) {
                // tunggu klien menutup
            }
        } catch (IOException ignored) {
        }
    }

    private static boolean waitFor(java.util.function.BooleanSupplier c, long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            if (c.getAsBoolean()) {
                return true;
            }
            Thread.sleep(25);
        }
        return c.getAsBoolean();
    }

    @Test
    public void sendsMetadataToServerOnV2() throws Exception {
        int port = serve();
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(cfg(port, 1, "rahsia-admin"));
        t.updateMetadata("Lagu & Satu", "Artis");
        assertTrue("pelayan mesti menerima permintaan metadata", waitFor(() -> !metadataRequests.isEmpty(), 3000));
        String req = metadataRequests.get(0);
        assertTrue(req.startsWith("GET /admin.cgi?sid=1&mode=updinfo&song=Artis+-+Lagu+%26+Satu HTTP/1.0"));
        assertTrue(req.contains("Authorization: Basic "
                + Base64.getEncoder().encodeToString("admin:rahsia-admin".getBytes(StandardCharsets.UTF_8))));
        assertFalse(req.substring(0, req.indexOf("\r\n")).contains("rahsia-admin"));
        t.close();
    }

    @Test
    public void sendsNothingOnV1OrWithoutAdminPassword() throws Exception {
        int port = serve();
        ShoutcastTransport v1 = new ShoutcastTransport();
        v1.open(cfg(port, 0, "ada-password"));
        v1.updateMetadata("Lagu", "Artis");
        v1.close();
        ShoutcastTransport v2 = new ShoutcastTransport();
        v2.open(cfg(port, 1, ""));
        v2.updateMetadata("Lagu", "Artis");
        v2.close();
        Thread.sleep(600);
        assertTrue("tiada permintaan metadata dihantar", metadataRequests.isEmpty());
    }

    @Test
    public void metadataFailureNeverThrows() throws Exception {
        int port = serve();
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(cfg(port, 1, "x"));
        for (ServerSocket s : sockets) {
            s.close(); // pelayan hilang
        }
        t.updateMetadata("Lagu", "Artis"); // mesti ditelan tanpa pengecualian
        t.close();
    }
}
