package com.black.radiodj.streaming;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * Putuskan sumber yang sedang disambung pada pelayan SHOUTcast melalui admin.cgi?mode=kicksrc. Pengesahan Basic
 * (pengguna "admin"), password TIDAK dalam URL. Pada SHOUTcast v2 (stream ID lebih daripada 0) sid disertakan.
 */
final class SourceKicker {

    private SourceKicker() {
    }

    /** @return permintaan HTTP, atau null jika destinasi bukan SHOUTcast atau password admin kosong. */
    static String buildRequest(StreamingConfig c) {
        if (c == null || c.getDestination() != StreamingConfig.Destination.SHOUTCAST
                || c.getAdminPassword().isEmpty()) {
            return null;
        }
        String path = c.getStreamId() > 0
                ? "/admin.cgi?sid=" + c.getStreamId() + "&mode=kicksrc"
                : "/admin.cgi?mode=kicksrc";
        return "GET " + path + " HTTP/1.0\r\n"
                + "Host: " + c.getHost() + ":" + c.getPort() + "\r\n"
                + "Authorization: " + SourceAuthentication.basic("admin", c.getAdminPassword()) + "\r\n"
                + "User-Agent: Mozilla/5.0 (GeminiFMDJ)\r\n"
                + "Connection: close\r\n\r\n";
    }

    /** @throws StreamErrors.AuthFailedException jika password admin ditolak (401). */
    static void kick(StreamingConfig c) throws IOException {
        String request = buildRequest(c);
        if (request == null) {
            throw new IOException("Putuskan sumber memerlukan SHOUTcast dan password admin");
        }
        Socket socket = NetworkSockets.connect(c, c.getPort());
        try {
            OutputStream out = socket.getOutputStream();
            out.write(request.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String statusLine = NetworkSockets.readLine(socket.getInputStream());
            int code = statusCode(statusLine);
            if (code == 401) {
                throw new StreamErrors.AuthFailedException("Password admin salah (tidak dapat memutuskan sumber lain)");
            }
            if (code < 200 || code >= 400) {
                throw new IOException("Pelayan menolak arahan putuskan sumber: " + statusLine);
            }
        } finally {
            NetworkSockets.closeQuietly(socket);
        }
    }

    /** "HTTP/1.0 200 OK" -> 200; -1 jika tidak dikenali. */
    static int statusCode(String statusLine) {
        if (statusLine == null) {
            return -1;
        }
        String[] parts = statusLine.trim().split("\\s+", 3);
        if (parts.length < 2) {
            return -1;
        }
        try {
            return Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
