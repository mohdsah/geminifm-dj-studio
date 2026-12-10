package com.black.radiodj.request;

import android.content.Context;
import android.content.SharedPreferences;

import com.black.radiodj.streaming.CredentialCipher;

import java.io.IOException;
import java.security.GeneralSecurityException;

/**
 * Tetapan request pendengar. Token DJ disulitkan dengan Android Keystore (sama seperti katasandi pelayan),
 * jadi ia tidak tersimpan dalam teks biasa.
 */
public final class RequestSettings {

    /** URL Worker lalai (tanpa /chat). Dipakai jika URL belum diisi; boleh diubah dalam skrin tetapan. */
    public static final String DEFAULT_URL = "https://geminifm.geminifmr.workers.dev";

    public static final int DEFAULT_NOW_GAP_SEC = 120;
    public static final int MIN_NOW_GAP_SEC = 30;
    public static final int MAX_NOW_GAP_SEC = 3600;

    private static final String PREFS = "listener_requests";
    private static final String K_ENABLED = "enabled";
    private static final String K_URL = "url";
    private static final String K_TOKEN = "token_enc";
    private static final String K_ALLOW_NOW = "allow_now";
    private static final String K_GAP = "now_gap_sec";
    private static final String K_BLOCKED = "blocked_words";
    private static final String K_DAILY = "daily_limit";
    private static final String K_SESSION = "dj_session_enc";
    private static final String K_DJ_NAME = "dj_name";
    public static final int MAX_DAILY_LIMIT = 50;

    private static String cachedEncrypted = "";
    private static String cachedPlain = "";

    private final SharedPreferences prefs;

    private RequestSettings(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static RequestSettings get(Context context) {
        return new RequestSettings(context);
    }

    public boolean isEnabled() {
        return prefs.getBoolean(K_ENABLED, false);
    }

    public String baseUrl() {
        String saved = prefs.getString(K_URL, "");
        return saved.isEmpty() ? DEFAULT_URL : saved;
    }

    public boolean hasToken() {
        return !prefs.getString(K_TOKEN, "").isEmpty();
    }

    /** @return token DJ, atau "" jika belum ditetapkan / tidak dapat dinyahsulit. */
    public synchronized String token() {
        String enc = prefs.getString(K_TOKEN, "");
        if (enc.isEmpty()) {
            return "";
        }
        if (enc.equals(cachedEncrypted)) {
            return cachedPlain;
        }
        try {
            String plain = CredentialCipher.decrypt(enc);
            cachedEncrypted = enc;
            cachedPlain = plain;
            return plain;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return "";
        }
    }

    /** Sesi akaun GeMiniFm DJ (untuk status ON AIR dan profil). "" jika belum log masuk. */
    public synchronized String djSession() {
        String enc = prefs.getString(K_SESSION, "");
        if (enc.isEmpty()) {
            return "";
        }
        try {
            String plain = CredentialCipher.decrypt(enc);
            if (!plain.startsWith("sb:")) {
                return plain;
            }
            // Sesi Supabase: sb:<refresh>|<access>|<tamatMs>. Perbaharui jika hampir tamat (panggil di thread latar).
            String[] p = plain.substring(3).split("\\|");
            if (p.length < 3) {
                return "";
            }
            long exp = 0;
            try { exp = Long.parseLong(p[2]); } catch (NumberFormatException ignored) { }
            if (System.currentTimeMillis() > exp - 60_000L) {
                String[] n = RequestApi.refreshSupabase(p[0]);
                if (n != null) {
                    prefs.edit().putString(K_SESSION, CredentialCipher.encrypt("sb:" + n[1] + "|" + n[0] + "|" + n[2])).apply();
                    return n[0];
                }
            }
            return p[1];
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return "";
        }
    }

    /** Ada sesi tersimpan? (tanpa rangkaian; selamat di thread UI) */
    public boolean hasDjSession() {
        return !prefs.getString(K_SESSION, "").isEmpty();
    }

    public String djName() {
        return prefs.getString(K_DJ_NAME, "");
    }

    /** @return false jika sesi tidak dapat disimpan dengan selamat */
    public boolean saveDjSession(String session, String name) {
        try {
            prefs.edit().putString(K_SESSION, CredentialCipher.encrypt(session))
                    .putString(K_DJ_NAME, name == null ? "" : name).apply();
            return true;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return false;
        }
    }

    public void clearDjSession() {
        prefs.edit().remove(K_SESSION).remove(K_DJ_NAME).apply();
    }

    public boolean allowNow() {
        return prefs.getBoolean(K_ALLOW_NOW, true);
    }

    public int nowGapSec() {
        return Math.max(MIN_NOW_GAP_SEC, Math.min(MAX_NOW_GAP_SEC, prefs.getInt(K_GAP, DEFAULT_NOW_GAP_SEC)));
    }

    /** Perkataan/frasa dilarang dipisah koma (padan pada tajuk, artis atau kategori). */
    public String blockedWords() {
        return prefs.getString(K_BLOCKED, "");
    }

    /** Had request sehari bagi seorang pendengar; 0 = tiada had. */
    public int dailyLimit() {
        return Math.max(0, Math.min(MAX_DAILY_LIMIT, prefs.getInt(K_DAILY, 0)));
    }

    public void saveLimits(String blocked, int daily) {
        String cleaned = blocked == null ? "" : blocked.replaceAll("[\\r\\n;]+", ",").trim();
        if (cleaned.length() > 300) {
            cleaned = cleaned.substring(0, 300);
        }
        prefs.edit().putString(K_BLOCKED, cleaned)
                .putInt(K_DAILY, Math.max(0, Math.min(MAX_DAILY_LIMIT, daily))).apply();
    }

    /** Hidup, URL sah dan token ada: bridge boleh berjalan. */
    public boolean isUsable() {
        return isEnabled() && !RequestApi.normalizeBaseUrl(baseUrl()).isEmpty() && !token().isEmpty();
    }

    /**
     * Simpan tetapan.
     *
     * @param newToken token baharu; null atau kosong = kekalkan token sedia ada
     * @return mesej ralat, atau null jika berjaya
     */
    public String save(boolean enabled, String url, String newToken, boolean allowNow, int nowGapSec) {
        String normalized = RequestApi.normalizeBaseUrl(url);
        if (!url.trim().isEmpty() && normalized.isEmpty()) {
            return "URL Worker mesti bermula dengan https://";
        }
        SharedPreferences.Editor e = prefs.edit();
        if (newToken != null && !newToken.trim().isEmpty()) {
            try {
                e.putString(K_TOKEN, CredentialCipher.encrypt(newToken.trim()));
            } catch (GeneralSecurityException | IOException | RuntimeException ex) {
                return "Token tidak dapat disimpan dengan selamat pada peranti ini";
            }
        }
        boolean tokenAvailable = (newToken != null && !newToken.trim().isEmpty()) || hasToken();
        if (enabled && (normalized.isEmpty() || !tokenAvailable)) {
            return "Isi URL Worker dan token DJ dahulu";
        }
        e.putBoolean(K_ENABLED, enabled)
                .putString(K_URL, normalized)
                .putBoolean(K_ALLOW_NOW, allowNow)
                .putInt(K_GAP, Math.max(MIN_NOW_GAP_SEC, Math.min(MAX_NOW_GAP_SEC, nowGapSec)))
                .apply();
        return null;
    }
}
