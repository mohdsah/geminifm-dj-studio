package com.black.radiodj.streaming;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Transport SHOUTcast source menyokong protokol v1 (legacy) dan v2.
 *
 * - SHOUTcast v1 (streamId <= 0 atau mod v1): menghantar "<password>\r\n" diikuti header icy-*
 *   dan content-type, kemudian membaca baris respons pertama ("OK" / "OK2" / "ICY 200 OK").
 * - SHOUTcast v2 (streamId > 0): menghantar "<password>:#<streamId>\r\n" diikuti header icy-*
 *   dan content-type.
 */
public final class ShoutcastTransport implements StreamingTransport {

    private Socket socket;
    private OutputStream out;
    private volatile StageListener stageListener;
    private volatile StreamingConfig config;

    /**
     * Permintaan kemas kini tajuk lagu untuk SHOUTcast v2, atau null jika tidak boleh dibuat dengan selamat.
     * Password admin dihantar melalui pengepala Authorization (Basic), TIDAK dalam URL. SHOUTcast v1 (stream ID 0)
     * hanya menerima password dalam URL (admin.cgi?pass=...), jadi tidak disokong; begitu juga jika password admin kosong.
     */
    static String buildMetadataRequest(StreamingConfig c, String title, String artist) {
        if (c == null || title == null || title.trim().isEmpty()
                || c.getStreamId() <= 0 || c.getAdminPassword().isEmpty()) {
            return null;
        }
        String song = artist == null || artist.trim().isEmpty() ? title : artist + " - " + title;
        String path = "/admin.cgi?sid=" + c.getStreamId() + "&mode=updinfo&song=" + enc(song);
        return "GET " + path + " HTTP/1.0\r\n"
                + "Host: " + c.getHost() + ":" + c.getPort() + "\r\n"
                + "Authorization: " + SourceAuthentication.basic("admin", c.getAdminPassword()) + "\r\n"
                + "User-Agent: Mozilla/5.0 (GeminiFMDJ)\r\n"
                + "Connection: close\r\n\r\n";
    }

    private static String enc(String v) {
        try {
            return java.net.URLEncoder.encode(v == null ? "" : v, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "";
        }
    }

    /** Best effort: kegagalan tidak menjejaskan audio. Belum disahkan terhadap pelayan sebenar. */
    @Override
    public void updateMetadata(String title, String artist) {
        StreamingConfig c = config;
        String request = buildMetadataRequest(c, title, artist);
        if (request == null) {
            return;
        }
        Socket s = null;
        try {
            s = NetworkSockets.connect(c, c.getPort());
            OutputStream o = s.getOutputStream();
            o.write(request.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            o.flush();
            NetworkSockets.readHeaderBlock(s.getInputStream());
        } catch (IOException ignored) {
            // Best effort. Ralat metadata tidak menghentikan audio.
        } finally {
            NetworkSockets.closeQuietly(s);
        }
    }

    @Override
    public void setStageListener(StageListener listener) {
        stageListener = listener;
    }

    @Override
    public boolean isNetwork() {
        return true;
    }

    @Override
    public void open(StreamingConfig c) throws IOException {
        close();
        config = c;
        IOException last = null;
        StreamErrors.AuthFailedException authFailure = null;
        int[] ports = c.shoutcastSourcePorts();
        for (int port : ports) {
            try {
                openOnPort(c, port);
                c.setSourcePortHint(port);
                return;
            } catch (StreamErrors.AuthFailedException e) {
                // Port ini menolak login. Port lain mungkin menggunakan protokol berbeza (v1 lawan v2),
                // jadi dicuba juga; jika semua menolak, ralat pengesahan dilaporkan.
                close();
                authFailure = e;
            } catch (IOException e) {
                close();
                last = e;
            }
        }
        if (authFailure != null) {
            throw authFailure;
        }
        StringBuilder tried = new StringBuilder();
        for (int i = 0; i < ports.length; i++) {
            tried.append(i == 0 ? "" : ", ").append(ports[i]);
        }
        String reason = last != null && last.getMessage() != null ? last.getMessage() : "tiada respons";
        throw new StreamErrors.ServerUnavailableException(
                "Source SHOUTcast gagal pada port " + tried + ": " + reason
                        + ". Semak port, password dan stream ID.");
    }

    private void openOnPort(StreamingConfig c, int port) throws IOException {
        socket = NetworkSockets.connect(c, port);
        try {
            StageListener sl = stageListener;
            if (sl != null) {
                sl.onAuthenticating();
            }
            out = socket.getOutputStream();
            String loginPayload = buildSourceLogin(c);
            out.write(loginPayload.getBytes(StandardCharsets.ISO_8859_1));
            out.flush();

            InputStream in = socket.getInputStream();
            String first = NetworkSockets.readLine(in);
            if (first != null && first.regionMatches(true, 0, "ICY 200", 0, 7)) {
                String next = NetworkSockets.readLine(in);
                if (next != null && !next.isEmpty()) {
                    first = next;
                } else {
                    first = "OK";
                }
            }
            IOException rejection = StreamResponses.interpretShoutcast(first);
            if (rejection != null) {
                throw rejection;
            }
        } catch (IOException e) {
            close();
            throw e;
        }
    }

    static String buildSourceLogin(StreamingConfig c) {
        StringBuilder sb = new StringBuilder();
        // headerSafe: password tidak boleh membawa CR/LF yang menyuntik header tambahan.
        String password = NetworkSockets.headerSafe(c.getPassword());

        // Gunakan format SHOUTcast v2 (:#streamId) hanya jika streamId > 0;
        // untuk SHOUTcast v1 / stream tunggal (streamId <= 0), hantar password sahaja.
        if (c.getStreamId() > 0) {
            password = password + ":#" + c.getStreamId();
        }

        String name = NetworkSockets.headerSafe(c.getStationName());
        if (name.isEmpty()) {
            name = "GEMINIFM";
        }
        String genre = NetworkSockets.headerSafe(c.getGenre());
        if (genre.isEmpty()) {
            genre = "Misc";
        }
        String url = NetworkSockets.headerSafe(c.getUrl());
        if (url.isEmpty()) {
            url = "http://localhost";
        }

        sb.append(password).append("\r\n");
        sb.append("icy-name:").append(name).append("\r\n");
        sb.append("icy-genre:").append(genre).append("\r\n");
        sb.append("icy-url:").append(url).append("\r\n");
        sb.append("icy-pub:1\r\n");
        sb.append("icy-br:").append(Math.max(1, c.getBitrateKbps())).append("\r\n");
        sb.append("content-type:audio/aacp\r\n");
        sb.append("\r\n");
        return sb.toString();
    }

    @Override
    public void write(byte[] data, int off, int len) throws IOException {
        OutputStream o = out;
        if (o == null) {
            throw new IOException("Tidak disambung ke SHOUTcast");
        }
        if (data == null || len <= 0) {
            return;
        }
        o.write(data, off, len);
    }

    @Override
    public void close() {
        OutputStream o = out;
        out = null;
        if (o != null) {
            try {
                o.flush();
            } catch (IOException ignored) {
            }
            try {
                o.close();
            } catch (IOException ignored) {
            }
        }
        NetworkSockets.closeQuietly(socket);
        socket = null;
    }
}
