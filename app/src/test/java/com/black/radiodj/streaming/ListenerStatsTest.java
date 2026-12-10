package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ListenerStatsTest {

    // ---------- Penghurai ----------

    @Test
    public void parsesShoutcast1SevenHtml() {
        String body = "<HTML><meta http-equiv=\"Pragma\" content=\"no-cache\"></head><body>3,1,5,100,3,128,Artis - Lagu, dengan koma</body></HTML>";
        ListenerStats.Stats s = ListenerStats.parseSevenHtml(body);
        assertNotNull(s);
        assertEquals(3, s.current);
        assertEquals(5, s.peak);
    }

    @Test
    public void rejectsBadSevenHtml() {
        assertNull(ListenerStats.parseSevenHtml(null));
        assertNull(ListenerStats.parseSevenHtml("<html><body>Forbidden</body></html>"));
        assertNull(ListenerStats.parseSevenHtml("<body>a,b,c,d,e,f</body>"));
        assertNull(ListenerStats.parseSevenHtml("<body>1,2,3</body>"));
        assertNull(ListenerStats.parseSevenHtml("<body>-1,1,2,3,4,128,x</body>"));
    }

    @Test
    public void parsesShoutcast2Json() {
        String json = "{\"currentlisteners\":12,\"peaklisteners\":30,\"maxlisteners\":10000,\"uniquelisteners\":9}";
        ListenerStats.Stats s = ListenerStats.parseShoutcast2Json(json);
        assertEquals(12, s.current);
        assertEquals(30, s.peak);
        assertEquals(4, ListenerStats.parseShoutcast2Json("{\"currentlisteners\": 4}").peak);
        assertNull(ListenerStats.parseShoutcast2Json("{\"foo\":1}"));
        assertNull(ListenerStats.parseShoutcast2Json(null));
    }

    @Test
    public void parsesIcecastStatusForTheRightMount() {
        String json = "{\"icestats\":{\"admin\":\"x\",\"source\":[{\"listeners\":2,\"listener_peak\":3,"
                + "\"listenurl\":\"http://h:8000/other\"},{\"listeners\":7,\"listener_peak\":11,"
                + "\"listenurl\":\"http://h:8000/live\"}]}}";
        ListenerStats.Stats s = ListenerStats.parseIcecastStatusJson(json, "/live");
        assertEquals(7, s.current);
        assertEquals(11, s.peak);
        assertNull(ListenerStats.parseIcecastStatusJson(json, "/tiada"));
        String single = "{\"icestats\":{\"source\":{\"listeners\":1,\"listenurl\":\"http://h:8000/live\"}}}";
        assertEquals(1, ListenerStats.parseIcecastStatusJson(single, "/live").current);
    }

    // ---------- Titik akhir ----------

    private static StreamingConfig cfg(StreamingConfig.Destination d, int port, int streamId) {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(d);
        c.setHost("127.0.0.1");
        c.setPort(port);
        c.setMount("/live");
        c.setStreamId(streamId);
        c.setConnectTimeoutMs(2000);
        return c;
    }

    @Test
    public void endpointsFollowProtocol() {
        assertEquals(java.util.Arrays.asList("/stats?sid=2&json=1", "/7.html"),
                ListenerStats.endpoints(cfg(StreamingConfig.Destination.SHOUTCAST, 1, 2)));
        assertEquals(java.util.Arrays.asList("/7.html", "/stats?json=1"),
                ListenerStats.endpoints(cfg(StreamingConfig.Destination.SHOUTCAST, 1, 0)));
        assertEquals(java.util.Arrays.asList("/status-json.xsl"),
                ListenerStats.endpoints(cfg(StreamingConfig.Destination.ICECAST, 1, 0)));
        assertTrue(ListenerStats.endpoints(cfg(StreamingConfig.Destination.TEST_FILE, 1, 0)).isEmpty());
    }

    // ---------- Pelayan HTTP palsu ----------

    private final List<ServerSocket> sockets = new ArrayList<>();
    private final Map<String, String> requests = new ConcurrentHashMap<>();
    private final List<String> requestLines = Collections.synchronizedList(new ArrayList<>());

    @After
    public void tearDown() {
        for (ServerSocket s : sockets) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** routes: laluan -> badan respons (null = 404). */
    private int serve(Map<String, String> routes, String statusForKnown) throws IOException {
        ServerSocket ss = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"));
        sockets.add(ss);
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Socket s = ss.accept();
                    Thread h = new Thread(() -> handle(s, routes, statusForKnown));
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

    private void handle(Socket sock, Map<String, String> routes, String status) {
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
            String req = sb.toString();
            String line = req.substring(0, req.indexOf("\r\n"));
            requestLines.add(line);
            requests.put(line, req);
            String path = line.split(" ")[1];
            String body = routes.get(path);
            OutputStream out = s.getOutputStream();
            String resp = body == null
                    ? "HTTP/1.0 404 Not Found\r\n\r\nno"
                    : status + "\r\nContent-Type: text/html\r\n\r\n" + body;
            out.write(resp.getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (IOException ignored) {
        }
    }

    @Test
    public void fetchesShoutcast1ViaSevenHtmlWithMozillaUserAgent() throws Exception {
        Map<String, String> routes = new ConcurrentHashMap<>();
        routes.put("/7.html", "<HTML><body>4,1,9,100,4,128,Lagu</body></HTML>");
        int port = serve(routes, "HTTP/1.0 200 OK");
        ListenerStats.Stats s = ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port, 0));
        assertEquals(4, s.current);
        assertEquals(9, s.peak);
        String req = requests.get("GET /7.html HTTP/1.0");
        assertNotNull(req);
        assertTrue("User-Agent mesti Mozilla untuk /7.html", req.contains("User-Agent: Mozilla"));
        assertTrue(req.contains("Host: 127.0.0.1:" + port));
    }

    @Test
    public void shoutcast2UsesStatsJsonAndFallsBackToSevenHtml() throws Exception {
        Map<String, String> routes = new ConcurrentHashMap<>();
        routes.put("/stats?sid=1&json=1", "{\"currentlisteners\":6,\"peaklisteners\":8}");
        int port = serve(routes, "HTTP/1.0 200 OK");
        assertEquals(6, ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port, 1)).current);

        Map<String, String> only7 = new ConcurrentHashMap<>();
        only7.put("/7.html", "<body>2,1,3,50,2,128,x</body>");
        int port2 = serve(only7, "HTTP/1.0 200 OK");
        assertEquals("tiada /stats -> jatuh balik ke /7.html", 2,
                ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port2, 1)).current);
        assertTrue(requestLines.contains("GET /stats?sid=1&json=1 HTTP/1.0"));
    }

    @Test
    public void fetchesIcecastStatusForMount() throws Exception {
        Map<String, String> routes = new ConcurrentHashMap<>();
        routes.put("/status-json.xsl", "{\"icestats\":{\"source\":{\"listeners\":5,\"listener_peak\":6,\"listenurl\":\"http://h/live\"}}}");
        int port = serve(routes, "HTTP/1.0 200 OK");
        assertEquals(5, ListenerStats.fetch(cfg(StreamingConfig.Destination.ICECAST, port, 0)).current);
    }

    @Test
    public void icyStatusLineIsAccepted() throws Exception {
        Map<String, String> routes = new ConcurrentHashMap<>();
        routes.put("/7.html", "<body>1,1,1,10,1,64,x</body>");
        int port = serve(routes, "ICY 200 OK");
        assertEquals(1, ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port, 0)).current);
    }

    @Test
    public void nonSuccessAndGarbageThrowIoExceptionNotCrash() throws Exception {
        Map<String, String> none = new ConcurrentHashMap<>();
        int port = serve(none, "HTTP/1.0 200 OK");
        try {
            ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port, 0));
            fail("sepatutnya IOException");
        } catch (IOException expected) {
            assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
        }
        Map<String, String> garbage = new ConcurrentHashMap<>();
        garbage.put("/7.html", "bukan statistik");
        garbage.put("/stats?json=1", "{}");
        int port2 = serve(garbage, "HTTP/1.0 200 OK");
        try {
            ListenerStats.fetch(cfg(StreamingConfig.Destination.SHOUTCAST, port2, 0));
            fail("sepatutnya IOException");
        } catch (IOException expected) {
            // format tidak dikenali
        }
    }

    @Test
    public void unreachableServerThrows() throws Exception {
        int free;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            free = s.getLocalPort();
        }
        try {
            ListenerStats.fetch(cfg(StreamingConfig.Destination.ICECAST, free, 0));
            fail("sepatutnya IOException");
        } catch (IOException expected) {
            // pelayan tidak dapat dicapai
        }
    }

    @Test
    public void testFileDestinationHasNoStats() {
        try {
            ListenerStats.fetch(cfg(StreamingConfig.Destination.TEST_FILE, 1, 0));
            fail("sepatutnya IOException");
        } catch (IOException expected) {
            // tiada titik akhir
        }
    }
}
