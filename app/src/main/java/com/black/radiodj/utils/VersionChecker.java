package com.black.radiodj.utils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Semakan versi: muat turun fail JSON kecil (HTTPS) dan bandingkan dengan versionCode app.
 *
 * Format fail:
 * {"versionCode":3,"versionName":"1.2.0","url":"https://...","message":"Apa yang baharu","force":false}
 *
 * Logik tulen (tanpa Android) supaya boleh diuji di JVM. Sebarang ralat (tiada rangkaian, fail rosak, tamat masa)
 * menghasilkan null: app terus dibuka dan tidak pernah disekat oleh semakan yang gagal.
 */
public final class VersionChecker {

    public static final int MAX_BYTES = 16 * 1024;

    public static final class Info {
        public final long versionCode;
        public final String versionName;
        public final String url;
        public final String message;
        /** true: versi semasa tidak disokong lagi dan pengguna mesti mengemas kini. */
        public final boolean force;

        Info(long versionCode, String versionName, String url, String message, boolean force) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.url = url;
            this.message = message;
            this.force = force;
        }
    }

    private VersionChecker() {
    }

    /** Hanya HTTPS diterima untuk URL semakan dan URL kemas kini. */
    public static boolean isHttps(String url) {
        return url != null && url.trim().toLowerCase(java.util.Locale.ROOT).startsWith("https://");
    }

    public static boolean isNewer(long currentVersionCode, Info info) {
        return info != null && info.versionCode > currentVersionCode;
    }

    /** @return null jika JSON tidak sah atau tiada versionCode. */
    public static Info parse(String json) {
        if (json == null) {
            return null;
        }
        String code = raw(json, "versionCode");
        if (code == null) {
            return null;
        }
        long versionCode;
        try {
            versionCode = Long.parseLong(code.trim());
        } catch (NumberFormatException e) {
            return null;
        }
        String name = text(json, "versionName");
        String url = text(json, "url");
        if (url != null && !isHttps(url)) {
            url = null; // jangan buka pautan bukan-HTTPS
        }
        String message = text(json, "message");
        String force = raw(json, "force");
        return new Info(versionCode, name == null ? "" : name, url, message == null ? "" : message,
                "true".equals(force));
    }

    /** @return maklumat versi, atau null jika URL tidak sah / gagal. */
    public static Info fetch(String url, int timeoutMs) {
        return fetch(url, timeoutMs, false);
    }

    /** allowCleartext hanya untuk ujian. */
    static Info fetch(String url, int timeoutMs, boolean allowCleartext) {
        if (url == null || url.trim().isEmpty() || (!allowCleartext && !isHttps(url))) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url.trim()).openConnection();
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("User-Agent", "GeminiFMDJStudio");
            if (conn.getResponseCode() != 200) {
                return null;
            }
            try (InputStream in = conn.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[2048];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) {
                        return null; // terlalu besar: bukan fail versi
                    }
                }
                return parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    // ---------- Penghurai JSON rata (kunci tahap atas sahaja, cukup untuk fail ini) ----------

    private static String raw(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(\"(?:[^\"\\\\]|\\\\.)*\"|-?\\d+|true|false)").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    private static String text(String json, String key) {
        String r = raw(json, key);
        if (r == null || !r.startsWith("\"")) {
            return null;
        }
        String body = r.substring(1, r.length() - 1);
        return body.replace("\\n", "\n").replace("\\\"", "\"").replace("\\/", "/").replace("\\\\", "\\");
    }
}
