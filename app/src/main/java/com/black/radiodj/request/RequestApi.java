package com.black.radiodj.request;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Klien HTTP untuk Worker request lagu (laluan /dj/*). Pengesahan melalui header
 * {@code Authorization: Bearer <token DJ>}. Semua kaedah menyekat: panggil dari thread latar.
 */
public final class RequestApi {

    public static final class PollResult {
        public final boolean needCatalog;
        public final List<RemoteRequest> requests;
        /** Nama DJ yang dikenali Worker daripada sesi akaun, atau "" jika tiada. */
        public final String djName;

        PollResult(boolean needCatalog, List<RemoteRequest> requests) {
            this(needCatalog, requests, "");
        }

        PollResult(boolean needCatalog, List<RemoteRequest> requests, String djName) {
            this.needCatalog = needCatalog;
            this.requests = requests;
            this.djName = djName == null ? "" : djName;
        }
    }

    public static final class Ack {
        public final long id;
        public final boolean done;
        public final String reason;

        public Ack(long id, boolean done, String reason) {
            this.id = id;
            this.done = done;
            this.reason = reason == null ? "" : reason;
        }
    }

    private static final int CONNECT_TIMEOUT_MS = 8_000;
    private static final int READ_TIMEOUT_MS = 15_000;
    private static final int CATALOG_TIMEOUT_MS = 40_000;

    private final String baseUrl;
    private final String token;
    private String djSession = "";

    public RequestApi(String baseUrl, String token) {
        this.baseUrl = baseUrl;
        this.token = token;
    }

    /** Sesi akaun DJ; dihantar sebagai header X-Dj-Session supaya Worker tahu DJ mana yang menyiar. */
    public RequestApi withDjSession(String session) {
        this.djSession = session == null ? "" : session;
        return this;
    }

    /**
     * Log masuk akaun GeMiniFm (tidak memerlukan token DJ).
     *
     * @return {sesi, nama, tag}; lontar IOException dengan mesej boleh dipaparkan.
     */
    public String[] login(String email, String password) throws IOException {
        // 1) Akaun tunggal Supabase.
        try {
            JSONObject sb = supabase("/auth/v1/token?grant_type=password",
                    new JSONObject().put("email", email).put("password", password));
            if (sb.optInt("_code") == 200 && sb.has("access_token")) {
                String access = sb.getString("access_token");
                JSONObject me = request2("GET", "/auth/me", null, access);
                JSONObject u = me.optJSONObject("user");
                if (u == null) {
                    throw new IOException("Jawapan log masuk tidak sah");
                }
                if (!u.optBoolean("dj", false) && !u.optBoolean("admin", false)) {
                    throw new IOException("Akaun ini bukan DJ. Minta admin lantik anda sebagai DJ.");
                }
                long exp = System.currentTimeMillis() + sb.optLong("expires_in", 3600) * 1000L;
                String sess = "sb:" + sb.optString("refresh_token") + "|" + access + "|" + exp;
                return new String[]{sess, u.optString("name", ""), u.optString("tag", "")};
            }
            if (sb.optInt("_code") == 429) {
                throw new IOException("Terlalu banyak percubaan. Cuba lagi sebentar");
            }
        } catch (JSONException ignored) {
        } catch (ApiException e) {
            throw new IOException("Gagal mengesahkan akaun (" + e.code + ")");
        }
        // 2) Akaun lama di Worker.
        try {
            JSONObject res = request("POST", "/auth/login",
                    new JSONObject().put("email", email).put("password", password), READ_TIMEOUT_MS);
            JSONObject u = res.optJSONObject("user");
            String sess = res.optString("token", "");
            if (u == null || sess.isEmpty()) {
                throw new IOException("Jawapan log masuk tidak sah");
            }
            if (!u.optBoolean("dj", false) && !u.optBoolean("admin", false)) {
                throw new IOException("Akaun ini bukan DJ. Minta admin lantik anda sebagai DJ.");
            }
            return new String[]{sess, u.optString("name", ""), u.optString("tag", "")};
        } catch (ApiException e) {
            if (e.code == 401) {
                throw new IOException("E-mel atau kata laluan salah");
            }
            if (e.code == 429) {
                throw new IOException("Terlalu banyak percubaan. Cuba lagi dalam 15 minit");
            }
            throw e;
        } catch (JSONException e) {
            throw new IOException("Permintaan tidak sah: " + e.getMessage());
        }
    }

    private static final String SB_URL = "https://gvwxmwhlxfnkgsmkcxmx.supabase.co";
    private static final String SB_KEY = "sb_publishable_DgxzsJAnBoB_E-aWcbn64g_L_5I7ViE";

    /** Panggilan Supabase Auth; pulangkan JSON dengan medan _code. */
    static JSONObject supabase(String path, JSONObject body) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(SB_URL + path).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            conn.setRequestProperty("apikey", SB_KEY);
            conn.setRequestProperty("Authorization", "Bearer " + SB_KEY);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        sb.append(line);
                    }
                }
            }
            JSONObject j;
            try {
                j = sb.length() == 0 ? new JSONObject() : new JSONObject(sb.toString());
                j.put("_code", code);
            } catch (JSONException e) {
                j = new JSONObject();
                try { j.put("_code", code); } catch (JSONException ignored) { }
            }
            return j;
        } finally {
            conn.disconnect();
        }
    }

    /** Tukar refresh token Supabase kepada {access, refreshBaharu, tamatMs}; null jika gagal. */
    public static String[] refreshSupabase(String refresh) {
        try {
            JSONObject r = supabase("/auth/v1/token?grant_type=refresh_token", new JSONObject().put("refresh_token", refresh));
            if (r.optInt("_code") == 200 && r.has("access_token")) {
                long exp = System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000L;
                return new String[]{r.getString("access_token"), r.optString("refresh_token", refresh), String.valueOf(exp)};
            }
        } catch (IOException | JSONException ignored) {
        }
        return null;
    }

    private JSONObject request2(String method, String path, JSONObject body, String bearer) throws IOException, ApiException {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setRequestProperty("Authorization", "Bearer " + bearer);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            int code = conn.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            StringBuilder sb = new StringBuilder();
            if (in != null) {
                try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        sb.append(line);
                    }
                }
            }
            if (code != 200) {
                throw new ApiException(code, "HTTP " + code);
            }
            try {
                return new JSONObject(sb.toString());
            } catch (JSONException e) {
                throw new IOException("Jawapan tidak sah");
            }
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Bersihkan URL Worker yang ditaip pengguna. Mesti https. Akhiran /chat atau /dj/... (contoh pengguna
     * menampal URL penuh daripada app pendengar) dibuang.
     *
     * @return URL asas tanpa "/" di hujung, atau "" jika tidak sah.
     */
    public static String normalizeBaseUrl(String raw) {
        String s = raw == null ? "" : raw.trim();
        final String scheme = "https://";
        if (!s.toLowerCase(Locale.ROOT).startsWith(scheme)) {
            return "";
        }
        String rest = s.substring(scheme.length());
        int cut = rest.length();
        for (char c : new char[]{'?', '#'}) {
            int i = rest.indexOf(c);
            if (i >= 0) {
                cut = Math.min(cut, i);
            }
        }
        rest = stripTrailingSlashes(rest.substring(0, cut));
        for (String suffix : new String[]{"/chat", "/dj/poll", "/dj/ping", "/dj/catalog", "/dj/ack", "/dj/history", "/status"}) {
            if (rest.toLowerCase(Locale.ROOT).endsWith(suffix)) {
                rest = stripTrailingSlashes(rest.substring(0, rest.length() - suffix.length()));
                break;
            }
        }
        if (rest.isEmpty() || rest.startsWith("/") || rest.contains(" ")) {
            return "";
        }
        return scheme + rest;
    }

    private static String stripTrailingSlashes(String s) {
        int end = s.length();
        while (end > 0 && s.charAt(end - 1) == '/') {
            end--;
        }
        return s.substring(0, end);
    }

    /** Satu baris sejarah request. */
    public static final class HistoryItem {
        public final long id;
        public final String title;
        public final String artist;
        public final String mode;
        /** pending, done, rejected atau expired. */
        public final String status;
        public final String reason;
        public final long atMs;
        /** 4 aksara terakhir ID peranti (tanpa nama). */
        public final String who;

        public HistoryItem(long id, String title, String artist, String mode, String status, String reason,
                           long atMs, String who) {
            this.id = id;
            this.title = title;
            this.artist = artist;
            this.mode = mode;
            this.status = status;
            this.reason = reason;
            this.atMs = atMs;
            this.who = who;
        }
    }

    public List<HistoryItem> history(int limit) throws IOException {
        JSONObject res = request("GET", "/dj/history?limit=" + Math.max(1, Math.min(100, limit)), null, READ_TIMEOUT_MS);
        List<HistoryItem> out = new ArrayList<>();
        JSONArray arr = res.optJSONArray("items");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                out.add(new HistoryItem(o.optLong("id", -1L), o.optString("title", ""), o.optString("artist", ""),
                        o.optString("mode", "next"), o.optString("status", ""), o.optString("reason", ""),
                        o.optLong("at", 0L), o.optString("who", "")));
            }
        }
        return out;
    }

    /** Semak URL dan token. Lontar IOException dengan mesej yang boleh dipaparkan kepada DJ. */
    public void ping() throws IOException {
        request("GET", "/dj/ping", null, READ_TIMEOUT_MS);
    }

    public PollResult poll(boolean autoDj, boolean allowNow, String nowTitle, String nowArtist, String catalogHash)
            throws IOException {
        return poll(autoDj, allowNow, nowTitle, nowArtist, catalogHash, null, -1);
    }

    /** @param blocked perkataan dilarang (null = jangan hantar); @param daily had harian (<0 = jangan hantar) */
    public PollResult poll(boolean autoDj, boolean allowNow, String nowTitle, String nowArtist, String catalogHash,
                           String blocked, int daily) throws IOException {
        return poll(autoDj, allowNow, nowTitle, nowArtist, catalogHash, blocked, daily, false);
    }

    /** @param streaming true jika stesen sedang menyiar (siaran langsung atau AutoDJ) => DJ dipaparkan ON AIR */
    public PollResult poll(boolean autoDj, boolean allowNow, String nowTitle, String nowArtist, String catalogHash,
                           String blocked, int daily, boolean streaming) throws IOException {
        JSONObject body = new JSONObject();
        JSONObject res;
        try {
            body.put("autodj", autoDj);
            body.put("allowNow", allowNow);
            if (nowTitle != null && !nowTitle.isEmpty()) {
                body.put("now", new JSONObject().put("title", nowTitle).put("artist", nowArtist == null ? "" : nowArtist));
            }
            body.put("hash", catalogHash == null ? "" : catalogHash);
            body.put("streaming", streaming);
            if (blocked != null && daily >= 0) {
                body.put("limits", new JSONObject().put("blocked", blocked).put("daily", daily));
            }
            res = request("POST", "/dj/poll", body, READ_TIMEOUT_MS);
        } catch (JSONException e) {
            throw new IOException("Permintaan tidak sah: " + e.getMessage());
        }

        List<RemoteRequest> list = new ArrayList<>();
        JSONArray arr = res.optJSONArray("requests");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                long id = o.optLong("id", -1L);
                if (id < 0) {
                    continue;
                }
                list.add(new RemoteRequest(id, o.optString("song", ""), o.optString("mode", "next"),
                        o.optString("title", ""), o.optString("artist", "")));
            }
        }
        return new PollResult(res.optBoolean("needCatalog", false), list, res.optString("dj", ""));
    }

    /** Bilangan lagu bagi satu kepingan muat naik (memastikan setiap permintaan ringan pada Worker). */
    public static final int CATALOG_CHUNK = 250;

    /** Hantar katalog berkeping; Worker hanya menukar katalog lama selepas kepingan terakhir diterima. */
    public void uploadCatalog(String hash, List<CatalogBuilder.Entry> entries) throws IOException {
        int total = entries.size();
        int parts = Math.max(1, (total + CATALOG_CHUNK - 1) / CATALOG_CHUNK);
        try {
            for (int part = 0; part < parts; part++) {
                JSONArray songs = new JSONArray();
                int end = Math.min(total, (part + 1) * CATALOG_CHUNK);
                for (int i = part * CATALOG_CHUNK; i < end; i++) {
                    CatalogBuilder.Entry e = entries.get(i);
                    songs.put(new JSONObject()
                            .put("id", e.id)
                            .put("title", e.title)
                            .put("artist", e.artist)
                            .put("category", e.category));
                }
                JSONObject body = new JSONObject()
                        .put("hash", hash)
                        .put("part", part)
                        .put("parts", parts)
                        .put("songs", songs);
                request("POST", "/dj/catalog", body, CATALOG_TIMEOUT_MS);
            }
        } catch (JSONException e) {
            throw new IOException("Katalog tidak sah: " + e.getMessage());
        }
    }

    public void ack(List<Ack> acks) throws IOException {
        if (acks.isEmpty()) {
            return;
        }
        try {
            JSONArray arr = new JSONArray();
            for (Ack a : acks) {
                arr.put(new JSONObject()
                        .put("id", a.id)
                        .put("status", a.done ? "done" : "rejected")
                        .put("reason", a.reason));
            }
            request("POST", "/dj/ack", new JSONObject().put("results", arr), READ_TIMEOUT_MS);
        } catch (JSONException e) {
            throw new IOException("Ack tidak sah: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------

    private JSONObject request(String method, String path, JSONObject body, int readTimeoutMs) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            conn.setRequestMethod(method);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(readTimeoutMs);
            conn.setUseCaches(false);
            conn.setRequestProperty("Authorization", "Bearer " + token);
            conn.setRequestProperty("Accept", "application/json");
            if (!djSession.isEmpty()) {
                conn.setRequestProperty("X-Dj-Session", djSession);
            }
            if (body != null) {
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
            }

            int code = conn.getResponseCode();
            String text = readAll(code >= 400 ? conn.getErrorStream() : conn.getInputStream());
            JSONObject json;
            try {
                json = text.isEmpty() ? new JSONObject() : new JSONObject(text);
            } catch (JSONException e) {
                if (code >= 400) {
                    throw new ApiException(code, "");
                }
                throw new IOException("Jawapan Worker tidak sah");
            }
            if (code >= 400) {
                throw new ApiException(code, json.optString("error", ""));
            }
            return json;
        } finally {
            conn.disconnect();
        }
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            char[] buf = new char[2048];
            int n;
            while ((n = r.read(buf)) != -1 && sb.length() < 1_000_000) {
                sb.append(buf, 0, n);
            }
        }
        return sb.toString();
    }

    /** Ralat HTTP daripada Worker dengan mesej mesra DJ. */
    public static final class ApiException extends IOException {
        public final int code;

        ApiException(int code, String serverMessage) {
            super(describe(code, serverMessage));
            this.code = code;
        }

        private static String describe(int code, String msg) {
            switch (code) {
                case 401:
                    return "Token DJ salah (HTTP 401)";
                case 501:
                    return "Pangkalan data D1 belum dipasang pada Worker (HTTP 501)";
                case 404:
                    return "URL Worker tidak betul (HTTP 404)";
                default:
                    return "Ralat pelayan HTTP " + code + (msg == null || msg.isEmpty() ? "" : ": " + msg);
            }
        }
    }
}
