package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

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
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class SourceTakeoverTest {

    /** Pelayan SHOUTcast v1 palsing: /7.html melapor streamstatus; admin.cgi?mode=kicksrc mengosongkan sumber. */
    private static final class FakeServer {
        final ServerSocket server;
        final List<String> requests = Collections.synchronizedList(new ArrayList<>());
        final List<String> authHeaders = Collections.synchronizedList(new ArrayList<>());
        volatile int streamStatus;
        volatile int kickResponse = 200;
        /** Selepas dikick, status jadi 0 hanya selepas bilangan bacaan /7.html ini (0 = serta-merta). */
        volatile int staleReadsAfterKick;
        private int stale;
        final AtomicInteger kicks = new AtomicInteger();

        FakeServer(int initialStatus) throws IOException {
            server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
            streamStatus = initialStatus;
            Thread t = new Thread(this::loop);
            t.setDaemon(true);
            t.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private void loop() {
            while (!server.isClosed()) {
                try (Socket s = server.accept()) {
                    InputStream in = s.getInputStream();
                    StringBuilder head = new StringBuilder();
                    int prev = 0;
                    int b;
                    while ((b = in.read()) >= 0) {
                        head.append((char) b);
                        if (head.toString().endsWith("\r\n\r\n")) {
                            break;
                        }
                        prev = b;
                    }
                    String text = head.toString();
                    String first = text.split("\r\n")[0];
                    requests.add(first);
                    for (String line : text.split("\r\n")) {
                        if (line.toLowerCase().startsWith("authorization:")) {
                            authHeaders.add(line.substring(14).trim());
                        }
                    }
                    String body;
                    int code = 200;
                    if (first.contains("/admin.cgi") && first.contains("mode=kicksrc")) {
                        code = kickResponse;
                        body = "ok";
                        if (code == 200) {
                            kicks.incrementAndGet();
                            stale = staleReadsAfterKick;
                            if (stale == 0) {
                                streamStatus = 0;
                            }
                        }
                    } else if (first.contains("/7.html")) {
                        if (streamStatus == 1 && stale > 0 && kicks.get() > 0 && --stale == 0) {
                            streamStatus = 0;
                        }
                        body = "<HTML><body>0," + streamStatus + ",1,100,1,128,Lagu</body></HTML>";
                    } else {
                        code = 404;
                        body = "no";
                    }
                    OutputStream out = s.getOutputStream();
                    out.write(("HTTP/1.0 " + code + " X\r\nContent-Type: text/html\r\n\r\n" + body)
                            .getBytes(StandardCharsets.UTF_8));
                    out.flush();
                } catch (IOException e) {
                    // pelayan ditutup
                }
            }
        }

        void close() throws IOException {
            server.close();
        }
    }

    private FakeServer fake;

    @After
    public void tearDown() throws IOException {
        if (fake != null) {
            fake.close();
        }
    }

    private StreamingConfig cfg(boolean takeover) {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setHost("127.0.0.1");
        c.setPort(fake.port());
        c.setStreamId(0);
        c.setPassword("srcpass");
        c.setAdminPassword("adminpass");
        c.setTakeover(takeover);
        c.setConnectTimeoutMs(2000);
        return c;
    }

    private static final SourceTakeover.Sleeper NO_SLEEP = ms -> true;

    // ---------- Penghurai dan permintaan ----------

    @Test
    public void sevenHtmlExposesStreamStatus() {
        assertEquals(1, ListenerStats.parseSevenHtml("<body>3,1,5,100,3,128,x</body>").streamStatus);
        assertEquals(0, ListenerStats.parseSevenHtml("<body>0,0,5,100,3,128,</body>").streamStatus);
        assertEquals(-1, ListenerStats.parseShoutcast2Json("{\"currentlisteners\":1}").streamStatus);
    }

    @Test
    public void kickRequestUsesBasicAuthNotUrlPassword() {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setHost("h.example");
        c.setPort(16129);
        c.setAdminPassword("rahsia");
        String r = SourceKicker.buildRequest(c);
        assertTrue(r.startsWith("GET /admin.cgi?mode=kicksrc HTTP/1.0\r\n"));
        assertTrue(r.contains("Authorization: Basic "));
        assertFalse(r.contains("rahsia"));
        c.setStreamId(3);
        assertTrue(SourceKicker.buildRequest(c).startsWith("GET /admin.cgi?sid=3&mode=kicksrc "));
        c.setAdminPassword("");
        assertNull(SourceKicker.buildRequest(c));
    }

    @Test
    public void statusCodeParsing() {
        assertEquals(200, SourceKicker.statusCode("HTTP/1.0 200 OK"));
        assertEquals(401, SourceKicker.statusCode("HTTP/1.1 401 Unauthorized"));
        assertEquals(-1, SourceKicker.statusCode("ICY"));
        assertEquals(-1, SourceKicker.statusCode(null));
    }

    // ---------- DJ: ambil alih ----------

    @Test
    public void djKicksExistingSourceThenProceeds() throws Exception {
        fake = new FakeServer(1);
        int kicks = SourceTakeover.takeOver(cfg(true), NO_SLEEP, null);
        assertEquals(1, kicks);
        assertEquals(0, fake.streamStatus);
        assertNotNull(fake.authHeaders.get(0));
        assertTrue(fake.authHeaders.get(0).startsWith("Basic "));
    }

    @Test
    public void djDoesNothingWhenServerFreeOrOptionOff() throws Exception {
        fake = new FakeServer(0);
        assertEquals(0, SourceTakeover.takeOver(cfg(true), NO_SLEEP, null));
        fake.streamStatus = 1;
        assertEquals(0, SourceTakeover.takeOver(cfg(false), NO_SLEEP, null));
        assertEquals(0, fake.kicks.get());
    }

    @Test
    public void djRetriesWhenStatusStaysStaleButIsBounded() throws Exception {
        fake = new FakeServer(1);
        fake.staleReadsAfterKick = 2; // status kekal 1 untuk dua bacaan selepas kick
        int kicks = SourceTakeover.takeOver(cfg(true), NO_SLEEP, null);
        assertTrue(kicks >= 1 && kicks <= SourceTakeover.MAX_KICKS);
        fake.streamStatus = 1;
        fake.staleReadsAfterKick = 1000;
        fake.kicks.set(0);
        assertEquals(SourceTakeover.MAX_KICKS, SourceTakeover.takeOver(cfg(true), NO_SLEEP, null));
    }

    @Test
    public void djWrongAdminPasswordIsReportedAsAuthFailure() throws Exception {
        fake = new FakeServer(1);
        fake.kickResponse = 401;
        try {
            SourceTakeover.takeOver(cfg(true), NO_SLEEP, null);
            fail("patut gagal pengesahan");
        } catch (StreamErrors.AuthFailedException expected) {
            // betul
        }
    }

    // ---------- AutoDJ: mengalah ----------

    @Test
    public void autoDjWaitsWhileOtherSourceLiveThenResumesAfterStableFree() throws Exception {
        fake = new FakeServer(1);
        final List<Long> sleeps = new ArrayList<>();
        final AtomicInteger waiting = new AtomicInteger();
        SourceTakeover.Sleeper sleeper = ms -> {
            sleeps.add(ms);
            if (sleeps.size() == 3) {
                fake.streamStatus = 0; // DJ habis
            }
            return true;
        };
        boolean go = SourceTakeover.waitUntilFree(cfg(false), () -> true, sleeper, waiting::incrementAndGet);
        assertTrue(go);
        assertEquals(3, waiting.get()); // tiga kali menunggu ketika ada DJ
        // selepas kosong: satu semakan semula sebelum menyambung (dua bacaan kosong berturutan)
        assertEquals(Long.valueOf(SourceTakeover.FREE_RECHECK_MS), sleeps.get(sleeps.size() - 1));
    }

    @Test
    public void autoDjDoesNotGrabIfDjConnectsDuringRecheck() throws Exception {
        fake = new FakeServer(0);
        final AtomicInteger calls = new AtomicInteger();
        SourceTakeover.Sleeper sleeper = ms -> {
            if (calls.incrementAndGet() == 1) {
                fake.streamStatus = 1; // DJ sempat sambung selepas kick, sebelum semakan kedua
            }
            if (calls.get() == 3) {
                fake.streamStatus = 0;
            }
            return true;
        };
        assertTrue(SourceTakeover.waitUntilFree(cfg(false), () -> true, sleeper, null));
        assertTrue("mesti menunggu lebih daripada satu pusingan", calls.get() >= 3);
    }

    @Test
    public void autoDjProceedsNormallyWhenNotAutoDjOrStatusUnknown() throws Exception {
        fake = new FakeServer(1);
        assertTrue(SourceTakeover.waitUntilFree(cfg(false), () -> false, NO_SLEEP, null));
        assertTrue(SourceTakeover.waitUntilFree(cfg(false), null, NO_SLEEP, null));
        fake.close(); // pelayan tidak dapat dicapai -> tidak dapat memastikan -> sambung semula biasa
        assertTrue(SourceTakeover.waitUntilFree(cfg(false), () -> true, NO_SLEEP, null));
    }

    @Test
    public void autoDjWaitStopsWhenCancelled() throws Exception {
        fake = new FakeServer(1);
        assertFalse(SourceTakeover.waitUntilFree(cfg(false), () -> true, ms -> false, null));
    }
}
