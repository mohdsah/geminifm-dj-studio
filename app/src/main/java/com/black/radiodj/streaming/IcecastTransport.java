package com.black.radiodj.streaming;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Transport Icecast source menggunakan kaedah SOURCE (HTTP/1.0 gaya ICY) dengan Basic auth.
 * Audio dihantar sebagai aliran mentah selepas respons 200 OK.
 *
 * Catatan pengesahan: kaedah SOURCE dan PUT kedua-duanya diterima oleh Icecast 2.4 mengikut
 * dokumentasi rasmi, tetapi tingkah laku sebenar bergantung pada versi dan konfigurasi pelayan.
 * Belum diuji dengan pelayan Icecast sebenar dalam persekitaran ini.
 */
public final class IcecastTransport implements StreamingTransport {

    private Socket socket;
    private OutputStream out;
    private StreamingConfig config;
    private volatile StageListener stageListener;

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
        socket = NetworkSockets.connect(c);
        try {
            StageListener sl = stageListener;
            if (sl != null) {
                sl.onAuthenticating();
            }
            out = socket.getOutputStream();
            out.write(buildSourceRequest(c).getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String response = NetworkSockets.readHeaderBlock(socket.getInputStream());
            IOException rejection = StreamResponses.interpretIcecast(response);
            if (rejection != null) {
                throw rejection;
            }
        } catch (IOException e) {
            close();
            throw e;
        }
    }

    static String buildSourceRequest(StreamingConfig c) {
        StringBuilder sb = new StringBuilder();
        sb.append("SOURCE ").append(NetworkSockets.headerSafe(c.getMount())).append(" HTTP/1.0\r\n");
        sb.append("Authorization: ")
                .append(SourceAuthentication.basic(c.getUsername(), c.getPassword())).append("\r\n");
        sb.append("User-Agent: GeminiFMDJStudio/1.1\r\n");
        sb.append("Content-Type: audio/aac\r\n");
        sb.append("ice-name: ").append(NetworkSockets.headerSafe(c.getStationName())).append("\r\n");
        sb.append("ice-description: ").append(NetworkSockets.headerSafe(c.getDescription())).append("\r\n");
        sb.append("ice-url: ").append(NetworkSockets.headerSafe(c.getUrl())).append("\r\n");
        sb.append("ice-genre: ").append(NetworkSockets.headerSafe(c.getGenre())).append("\r\n");
        sb.append("ice-bitrate: ").append(c.getBitrateKbps()).append("\r\n");
        sb.append("ice-audio-info: samplerate=").append(c.getSampleRate())
                .append(";channels=").append(c.getChannels())
                .append(";bitrate=").append(c.getBitrateKbps()).append("\r\n");
        sb.append("ice-public: 0\r\n");
        sb.append("\r\n");
        return sb.toString();
    }

    @Override
    public void write(byte[] data, int off, int len) throws IOException {
        OutputStream o = out;
        if (o == null) {
            throw new IOException("Tidak disambung ke Icecast");
        }
        o.write(data, off, len);
    }

    @Override
    public void close() {
        out = null;
        NetworkSockets.closeQuietly(socket);
        socket = null;
    }

    /**
     * Hantar metadata lagu melalui /admin/metadata dengan kredential source.
     * Best effort: kegagalan tidak menjejaskan audio. Belum disahkan dengan pelayan sebenar.
     */
    @Override
    public void updateMetadata(String title, String artist) {
        StreamingConfig c = config;
        if (c == null || title == null || title.trim().isEmpty()) {
            return;
        }
        String song = artist == null || artist.trim().isEmpty() ? title : artist + " - " + title;
        String path = "/admin/metadata?mode=updinfo&charset=UTF-8&mount="
                + enc(c.getMount()) + "&song=" + enc(song);
        Socket s = null;
        try {
            s = NetworkSockets.connect(c);
            OutputStream o = s.getOutputStream();
            String req = "GET " + path + " HTTP/1.0\r\n"
                    + "Authorization: " + SourceAuthentication.basic(c.getUsername(), c.getPassword()) + "\r\n"
                    + "User-Agent: GeminiFMDJStudio/1.1\r\n\r\n";
            o.write(req.getBytes(StandardCharsets.US_ASCII));
            o.flush();
            NetworkSockets.readHeaderBlock(s.getInputStream());
        } catch (IOException ignored) {
            // Best effort. Ralat metadata tidak menghentikan audio.
        } finally {
            NetworkSockets.closeQuietly(s);
        }
    }

    private static String enc(String v) {
        try {
            return URLEncoder.encode(v == null ? "" : v, "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) {
            return "";
        }
    }
}
