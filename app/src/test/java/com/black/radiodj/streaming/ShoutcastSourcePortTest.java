package com.black.radiodj.streaming;

import static org.junit.Assert.assertEquals;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Meniru sifat DNAS: port pendengar (n) tidak memahami login source dan menutup sambungan, manakala
 * source diterima pada n+1. BUKAN pengesahan terhadap pelayan SHOUTcast sebenar.
 */
public class ShoutcastSourcePortTest {

    private final List<ServerSocket> sockets = new ArrayList<>();

    @After
    public void tearDown() {
        for (ServerSocket s : sockets) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Pelayan: reply == null bermaksud tutup serta-merta tanpa membalas. */
    private AtomicInteger serve(ServerSocket ss, String reply) {
        AtomicInteger accepted = new AtomicInteger();
        sockets.add(ss);
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    Socket s = ss.accept();
                    accepted.incrementAndGet();
                    Thread h = new Thread(() -> handle(s, reply));
                    h.setDaemon(true);
                    h.start();
                }
            } catch (IOException ignored) {
            }
        });
        t.setDaemon(true);
        t.start();
        return accepted;
    }

    private static void handle(Socket s, String reply) {
        try (Socket sock = s) {
            if (reply == null) {
                return; // tutup tanpa respons
            }
            InputStream in = sock.getInputStream();
            StringBuilder sb = new StringBuilder();
            int b;
            while ((b = in.read()) >= 0) {
                sb.append((char) b);
                if (sb.length() >= 4 && sb.substring(sb.length() - 4).equals("\r\n\r\n")) {
                    break;
                }
            }
            OutputStream out = sock.getOutputStream();
            out.write(reply.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            byte[] buf = new byte[1024];
            while (in.read(buf) >= 0) {
                // tunggu klien menutup
            }
        } catch (IOException ignored) {
        }
    }

    /** Cari pasangan port bersebelahan (p, p+1) yang bebas dan buka kedua-duanya. */
    private ServerSocket[] adjacentPair() throws IOException {
        InetAddress lo = InetAddress.getByName("127.0.0.1");
        for (int i = 0; i < 200; i++) {
            ServerSocket a = new ServerSocket(0, 5, lo);
            int p = a.getLocalPort();
            if (p >= 65535) {
                a.close();
                continue;
            }
            try {
                ServerSocket b = new ServerSocket(p + 1, 5, lo);
                return new ServerSocket[] {a, b};
            } catch (IOException e) {
                a.close();
            }
        }
        throw new IOException("tiada pasangan port bebas");
    }

    private static StreamingConfig config(int port) {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(StreamingConfig.Destination.SHOUTCAST);
        c.setHost("127.0.0.1");
        c.setPort(port);
        c.setPassword("pw-ujian");
        c.setConnectTimeoutMs(2000);
        return c;
    }

    @Test
    public void sourceConnectsToListenerPortPlusOne() throws Exception {
        ServerSocket[] pair = adjacentPair();
        AtomicInteger listener = serve(pair[0], null);   // port pendengar: tutup tanpa respons
        AtomicInteger source = serve(pair[1], "OK2\r\nicy-caps:11\r\n\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(c);
        t.write(new byte[100], 0, 100);
        t.close();
        assertEquals("port source mesti diutamakan", pair[1].getLocalPort(), c.getSourcePortHint());
        assertEquals(1, source.get());
        assertEquals("port pendengar tidak patut disentuh", 0, listener.get());
    }

    @Test
    public void fallsBackToGivenPortWhenPlusOneRefused() throws Exception {
        ServerSocket[] pair = adjacentPair();
        pair[1].close(); // n+1 ditutup: sambungan ditolak
        AtomicInteger base = serve(pair[0], "OK2\r\n\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(c);
        t.close();
        assertEquals(pair[0].getLocalPort(), c.getSourcePortHint());
        assertEquals(1, base.get());
    }

    @Test
    public void v2WithStreamIdUsesBasePortFirst() throws Exception {
        ServerSocket[] pair = adjacentPair();
        AtomicInteger base = serve(pair[0], "OK2\r\nicy-caps:11\r\n\r\n");
        AtomicInteger plusOne = serve(pair[1], "invalid password\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        c.setStreamId(1);
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(c);
        t.close();
        assertEquals(pair[0].getLocalPort(), c.getSourcePortHint());
        assertEquals(1, base.get());
        assertEquals("v2 tidak patut menyentuh port +1 jika port asas berjaya", 0, plusOne.get());
    }

    @Test
    public void v2FallsBackToPlusOneWhenBasePortGivesNoResponse() throws Exception {
        ServerSocket[] pair = adjacentPair();
        serve(pair[0], null);
        AtomicInteger plusOne = serve(pair[1], "OK2\r\n\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        c.setStreamId(1);
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(c);
        t.close();
        assertEquals(pair[1].getLocalPort(), c.getSourcePortHint());
        assertEquals(1, plusOne.get());
    }

    @Test
    public void rejectionOnFirstPortStillTriesTheOtherPort() throws Exception {
        ServerSocket[] pair = adjacentPair();
        serve(pair[0], "invalid password\r\n");
        AtomicInteger plusOne = serve(pair[1], "OK2\r\n\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        c.setStreamId(1);
        ShoutcastTransport t = new ShoutcastTransport();
        t.open(c);
        t.close();
        assertEquals(1, plusOne.get());
    }

    @Test
    public void badPasswordOnAllPortsIsAuthFailure() throws Exception {
        ServerSocket[] pair = adjacentPair();
        AtomicInteger base = serve(pair[0], "invalid password\r\n");
        AtomicInteger plusOne = serve(pair[1], "invalid password\r\n");
        StreamingConfig c = config(pair[0].getLocalPort());
        ShoutcastTransport t = new ShoutcastTransport();
        try {
            t.open(c);
            fail("sepatutnya AuthFailedException");
        } catch (StreamErrors.AuthFailedException expected) {
            assertTrue(!ReconnectPolicy.isRetryable(expected));
        }
        assertEquals(1, base.get());
        assertEquals(1, plusOne.get());
    }

    @Test
    public void noResponseOnAnyPortGivesClearMessage() throws Exception {
        ServerSocket[] pair = adjacentPair();
        serve(pair[0], null);
        serve(pair[1], null);
        StreamingConfig c = config(pair[0].getLocalPort());
        ShoutcastTransport t = new ShoutcastTransport();
        try {
            t.open(c);
            fail("sepatutnya gagal");
        } catch (StreamErrors.ServerUnavailableException e) {
            assertTrue(e.getMessage().contains(String.valueOf(pair[0].getLocalPort())));
            assertTrue(e.getMessage().contains(String.valueOf(pair[0].getLocalPort() + 1)));
            assertTrue(e.getMessage().contains("Semak port"));
        }
    }

    @Test
    public void candidatePortOrderDependsOnProtocol() {
        StreamingConfig v1 = config(34684);
        int[] a = v1.shoutcastSourcePorts();
        assertEquals(34685, a[0]);
        assertEquals(34684, a[1]);
        StreamingConfig v2 = config(10644);
        v2.setStreamId(1);
        int[] b = v2.shoutcastSourcePorts();
        assertEquals(10644, b[0]);
        assertEquals(10645, b[1]);
        v2.setSourcePortHint(10645);
        int[] h = v2.shoutcastSourcePorts();
        assertEquals(10645, h[0]);
        assertEquals(10644, h[1]);
        assertEquals(2, h.length);
    }
}
