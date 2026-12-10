package com.black.radiodj.streaming;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.After;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Ujian handshake dan penerimaan data menggunakan mock TCP server tempatan.
 * BUKAN pengesahan terhadap SHOUTcast/Icecast sebenar: pelayan palsu ini hanya meniru respons
 * minimum yang diinterpretasi oleh StreamResponses.
 */
public class MockServerTransportTest {

    /** Pelayan satu sambungan ringkas. */
    private static final class MockServer implements AutoCloseable {
        final ServerSocket server;
        final String response;
        final boolean shoutcast;
        final int expectedAudioBytes;
        final boolean closeAfterAudio;
        volatile String handshake = "";
        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        final CountDownLatch audioReceived = new CountDownLatch(1);
        final Thread thread;

        MockServer(String response, boolean shoutcast, int expectedAudioBytes, boolean closeAfterAudio)
                throws IOException {
            this(0, response, shoutcast, expectedAudioBytes, closeAfterAudio);
        }

        MockServer(int port, String response, boolean shoutcast, int expectedAudioBytes,
                   boolean closeAfterAudio) throws IOException {
            this.server = new ServerSocket(port, 1, java.net.InetAddress.getByName("127.0.0.1"));
            this.response = response;
            this.shoutcast = shoutcast;
            this.expectedAudioBytes = expectedAudioBytes;
            this.closeAfterAudio = closeAfterAudio;
            thread = new Thread(this::run, "mock-server");
            thread.setDaemon(true);
            thread.start();
        }

        int port() {
            return server.getLocalPort();
        }

        private void run() {
            try (Socket s = server.accept()) {
                InputStream in = s.getInputStream();
                StringBuilder sb = new StringBuilder();
                String terminator = shoutcast ? "\r\n\r\n" : "\r\n\r\n";
                int b;
                while ((b = in.read()) >= 0) {
                    sb.append((char) b);
                    if (sb.length() >= 4 && sb.substring(sb.length() - 4).equals(terminator)) {
                        break;
                    }
                }
                handshake = sb.toString();
                OutputStream out = s.getOutputStream();
                out.write(response.getBytes(StandardCharsets.US_ASCII));
                out.flush();
                if (!response.startsWith("HTTP/1.0 2") && !response.startsWith("OK")) {
                    return;
                }
                byte[] buf = new byte[4096];
                while (audio.size() < expectedAudioBytes) {
                    int n = in.read(buf);
                    if (n < 0) {
                        break;
                    }
                    audio.write(buf, 0, n);
                }
                audioReceived.countDown();
                if (closeAfterAudio) {
                    return; // menutup sambungan: mensimulasi kehilangan rangkaian
                }
                while (in.read(buf) >= 0) {
                    // tunggu klien menutup
                }
            } catch (IOException ignored) {
                // Pelayan ujian ditutup.
            }
        }

        @Override
        public void close() {
            try {
                server.close();
            } catch (IOException ignored) {
            }
        }
    }

    private MockServer current;

    @After
    public void tearDown() {
        if (current != null) {
            current.close();
        }
    }

    private static StreamingConfig config(StreamingConfig.Destination d, int port) {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(d);
        c.setHost("127.0.0.1");
        c.setPort(port);
        c.setMount("/live");
        c.setUsername("source");
        c.setPassword("password-ujian");
        c.setConnectTimeoutMs(2000);
        return c;
    }

    private static byte[] sampleAudio(int n) {
        byte[] data = new byte[n];
        for (int i = 0; i < n; i++) {
            data[i] = (byte) (i * 31);
        }
        return data;
    }

    @Test
    public void icecastHandshakeAndAudioArrive() throws Exception {
        byte[] audio = sampleAudio(3000);
        current = new MockServer("HTTP/1.0 200 OK\r\n\r\n", false, audio.length, false);
        IcecastTransport t = new IcecastTransport();
        final boolean[] authStage = {false};
        t.setStageListener(() -> authStage[0] = true);
        t.open(config(StreamingConfig.Destination.ICECAST, current.port()));
        assertTrue("peringkat AUTHENTICATING mesti dilaporkan", authStage[0]);
        t.write(audio, 0, audio.length);
        assertTrue(current.audioReceived.await(5, TimeUnit.SECONDS));
        t.close();
        assertTrue(current.handshake.startsWith("SOURCE /live HTTP/1.0\r\n"));
        assertTrue(current.handshake.contains("Content-Type: audio/aac\r\n"));
        assertArrayEquals(audio, current.audio.toByteArray());
        assertTrue("password tidak boleh ada dalam baris permintaan",
                !current.handshake.substring(0, current.handshake.indexOf("\r\n")).contains("password-ujian"));
    }

    @Test
    public void shoutcastHandshakeAndAudioArrive() throws Exception {
        byte[] audio = sampleAudio(2000);
        current = new MockServer("OK2\r\n", true, audio.length, false);
        ShoutcastTransport t = new ShoutcastTransport();
        StreamingConfig c = config(StreamingConfig.Destination.SHOUTCAST, current.port());
        c.setStreamId(2);
        t.open(c);
        t.write(audio, 0, audio.length);
        assertTrue(current.audioReceived.await(5, TimeUnit.SECONDS));
        t.close();
        assertTrue(current.handshake.startsWith("password-ujian:#2\r\n"));
        assertArrayEquals(audio, current.audio.toByteArray());
    }

    @Test
    public void icecast401IsAuthFailure() throws Exception {
        current = new MockServer("HTTP/1.0 401 Unauthorized\r\n\r\n", false, 0, false);
        IcecastTransport t = new IcecastTransport();
        try {
            t.open(config(StreamingConfig.Destination.ICECAST, current.port()));
            fail("sepatutnya melempar AuthFailedException");
        } catch (StreamErrors.AuthFailedException expected) {
            assertTrue(!ReconnectPolicy.isRetryable(expected));
        }
        t.close();
    }

    @Test
    public void unreachableServerThrowsCleanlyWithoutCrash() throws Exception {
        int freePort;
        try (ServerSocket s = new ServerSocket(0, 1, java.net.InetAddress.getByName("127.0.0.1"))) {
            freePort = s.getLocalPort();
        }
        IcecastTransport t = new IcecastTransport();
        try {
            t.open(config(StreamingConfig.Destination.ICECAST, freePort));
            fail("sepatutnya gagal kerana tiada pelayan");
        } catch (StreamErrors.ServerUnavailableException expected) {
            assertTrue(expected.getMessage() != null && !expected.getMessage().isEmpty());
        }
        t.close();
        t.close(); // close berulang mesti selamat
    }

    @Test
    public void writeFailsAfterServerDropsThenReconnectWorks() throws Exception {
        byte[] first = sampleAudio(1000);
        current = new MockServer("HTTP/1.0 200 OK\r\n\r\n", false, first.length, true);
        IcecastTransport t = new IcecastTransport();
        t.open(config(StreamingConfig.Destination.ICECAST, current.port()));
        t.write(first, 0, first.length);
        assertTrue(current.audioReceived.await(5, TimeUnit.SECONDS));

        // Pelayan telah menutup sambungan: tulis berterusan mesti akhirnya gagal dengan IOException.
        boolean failed = false;
        byte[] chunk = sampleAudio(8192);
        for (int i = 0; i < 400 && !failed; i++) {
            try {
                t.write(chunk, 0, chunk.length);
                Thread.sleep(5);
            } catch (IOException e) {
                failed = true;
            }
        }
        assertTrue("tulis mesti gagal selepas sambungan terputus", failed);
        t.close();

        // Pelayan pulih pada port yang sama: transport baharu mesti boleh bersambung dan menghantar audio.
        int port = current.port();
        current.close();
        byte[] second = sampleAudio(1500);
        MockServer revived = null;
        for (int i = 0; i < 30 && revived == null; i++) {
            try {
                revived = new MockServer(port, "HTTP/1.0 200 OK\r\n\r\n", false, second.length, false);
            } catch (IOException e) {
                Thread.sleep(100);
            }
        }
        assertTrue("port ujian mesti boleh digunakan semula", revived != null);
        current = revived;
        IcecastTransport t2 = new IcecastTransport();
        t2.open(config(StreamingConfig.Destination.ICECAST, port));
        t2.write(second, 0, second.length);
        assertTrue(current.audioReceived.await(5, TimeUnit.SECONDS));
        t2.close();
        assertEquals(second.length, current.audio.size());
    }
}
