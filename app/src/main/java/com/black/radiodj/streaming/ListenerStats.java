package com.black.radiodj.streaming;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bilangan pendengar sebenar daripada titik akhir statistik awam pelayan (tiada password diperlukan):
 * - SHOUTcast v1: /7.html (memerlukan User-Agent "Mozilla")
 * - SHOUTcast v2: /stats?sid=N&json=1
 * - Icecast: /status-json.xsl
 * Titik akhir dicuba mengikut keutamaan; jika tiada yang berjaya, pengiraan dianggap tidak diketahui.
 * Pelanggan HTTP dan penghurai ialah logik tulen (diuji di JVM dengan pelayan HTTP palsu).
 */
public final class ListenerStats {

    public static final class Stats {
        public final int current;
        public final int peak;
        /** SHOUTcast v1 (/7.html): 1 = ada sumber disambung, 0 = tiada sumber. -1 jika tidak diketahui. */
        public final int streamStatus;

        public Stats(int current, int peak) {
            this(current, peak, -1);
        }

        public Stats(int current, int peak, int streamStatus) {
            this.current = current;
            this.peak = peak;
            this.streamStatus = streamStatus;
        }
    }

    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private static final Pattern BODY = Pattern.compile("<body[^>]*>(.*?)</body>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    private ListenerStats() {
    }

    // ---------- Penghurai ----------

    /** SHOUTcast v1 /7.html: "semasa,status,puncak,maksimum,unik,bitrate,lagu". */
    public static Stats parseSevenHtml(String html) {
        if (html == null) {
            return null;
        }
        Matcher m = BODY.matcher(html);
        String body = m.find() ? m.group(1) : html;
        String[] parts = body.trim().split(",", 7);
        if (parts.length < 5) {
            return null;
        }
        try {
            int current = Integer.parseInt(parts[0].trim());
            int peak = Integer.parseInt(parts[2].trim());
            int status = Integer.parseInt(parts[1].trim());
            Integer.parseInt(parts[3].trim());
            Integer.parseInt(parts[4].trim());
            return current < 0 ? null : new Stats(current, peak, status);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** SHOUTcast v2 /stats?json=1: medan currentlisteners dan peaklisteners. */
    public static Stats parseShoutcast2Json(String json) {
        Integer current = firstInt(json, "currentlisteners");
        if (current == null) {
            return null;
        }
        Integer peak = firstInt(json, "peaklisteners");
        return new Stats(current, peak == null ? current : peak);
    }

    /** Icecast /status-json.xsl: objek source yang listenurl-nya berakhir dengan mount. */
    public static Stats parseIcecastStatusJson(String json, String mount) {
        if (json == null || mount == null || mount.isEmpty()) {
            return null;
        }
        Matcher m = Pattern.compile("\"listenurl\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
        while (m.find()) {
            if (!m.group(1).endsWith(mount)) {
                continue;
            }
            int start = json.lastIndexOf('{', m.start());
            int end = json.indexOf('}', m.end());
            if (start < 0 || end < 0) {
                continue;
            }
            String obj = json.substring(start, end + 1);
            Integer current = firstInt(obj, "listeners");
            if (current == null) {
                continue;
            }
            Integer peak = firstInt(obj, "listener_peak");
            return new Stats(current, peak == null ? current : peak);
        }
        return null;
    }

    private static Integer firstInt(String text, String key) {
        if (text == null) {
            return null;
        }
        Matcher m = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(\\d+)").matcher(text);
        if (!m.find()) {
            return null;
        }
        try {
            return Integer.parseInt(m.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---------- Titik akhir ----------

    /** Laluan yang dicuba mengikut keutamaan. Kosong untuk destinasi tanpa pelayan (fail ujian). */
    static List<String> endpoints(StreamingConfig c) {
        List<String> out = new ArrayList<>();
        switch (c.getDestination()) {
            case SHOUTCAST:
                if (c.getStreamId() > 0) {
                    out.add("/stats?sid=" + c.getStreamId() + "&json=1");
                    out.add("/7.html");
                } else {
                    out.add("/7.html");
                    out.add("/stats?json=1");
                }
                break;
            case ICECAST:
                out.add("/status-json.xsl");
                break;
            default:
                break;
        }
        return out;
    }

    static Stats parse(String path, String body, StreamingConfig c) {
        if (path.startsWith("/7.html")) {
            return parseSevenHtml(body);
        }
        if (path.startsWith("/status-json.xsl")) {
            return parseIcecastStatusJson(body, c.getMount());
        }
        return parseShoutcast2Json(body);
    }

    /**
     * Ambil statistik daripada port pendengar pelayan. Melempar IOException jika semua titik akhir gagal.
     * Menghormati tetapan TLS dan timeout sambungan.
     */
    public static Stats fetch(StreamingConfig c) throws IOException {
        IOException last = null;
        for (String path : endpoints(c)) {
            try {
                Stats s = parse(path, httpGet(c, path), c);
                if (s != null) {
                    return s;
                }
                last = new IOException("Format statistik tidak dikenali: " + path);
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("Statistik pendengar tidak tersedia untuk destinasi ini");
    }

    static String httpGet(StreamingConfig c, String path) throws IOException {
        Socket socket = NetworkSockets.connect(c, c.getPort());
        try {
            String request = "GET " + path + " HTTP/1.0\r\n"
                    + "Host: " + c.getHost() + ":" + c.getPort() + "\r\n"
                    + "User-Agent: Mozilla/5.0 (GeminiFMDJ)\r\n"
                    + "Accept: */*\r\n"
                    + "Connection: close\r\n\r\n";
            OutputStream out = socket.getOutputStream();
            out.write(request.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            InputStream in = socket.getInputStream();
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] chunk = new byte[2048];
            int n;
            while (buf.size() < MAX_RESPONSE_BYTES && (n = in.read(chunk)) >= 0) {
                buf.write(chunk, 0, n);
            }
            String raw = new String(buf.toByteArray(), StandardCharsets.UTF_8);
            int headerEnd = raw.indexOf("\r\n\r\n");
            int sepLen = 4;
            if (headerEnd < 0) {
                headerEnd = raw.indexOf("\n\n");
                sepLen = 2;
            }
            if (headerEnd < 0) {
                throw new IOException("Respons HTTP tidak lengkap");
            }
            String statusLine = raw.substring(0, raw.indexOf('\n') < 0 ? raw.length() : raw.indexOf('\n')).trim();
            String upper = statusLine.toUpperCase(Locale.ROOT);
            if (!(upper.startsWith("HTTP/") || upper.startsWith("ICY")) || !upper.contains(" 200")) {
                throw new IOException("Respons: " + statusLine);
            }
            return raw.substring(headerEnd + sepLen);
        } finally {
            NetworkSockets.closeQuietly(socket);
        }
    }
}
