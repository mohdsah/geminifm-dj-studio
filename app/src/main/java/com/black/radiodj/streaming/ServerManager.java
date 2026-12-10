package com.black.radiodj.streaming;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.List;

/**
 * Menyimpan beberapa konfigurasi pelayan. Password disulitkan dengan CredentialCipher.
 * Tiada password disimpan dalam teks biasa atau dilog.
 */
public final class ServerManager {

    private static final String PREFS = "black_radio_servers";
    private static final String KEY_SERVERS = "servers_json";
    private static final String KEY_ACTIVE = "active_server_id";

    private final SharedPreferences prefs;

    public ServerManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public synchronized List<ServerConfig> list() {
        List<ServerConfig> result = new ArrayList<>();
        JSONArray arr;
        try {
            arr = new JSONArray(prefs.getString(KEY_SERVERS, "[]"));
        } catch (JSONException | RuntimeException e) {
            return result; // data rosak keseluruhan: mulakan semula tanpa crash
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                result.add(fromJson(arr.getJSONObject(i)));
            } catch (JSONException | RuntimeException e) {
                // Satu entri rosak dilangkau; entri lain kekal selamat.
            }
        }
        return result;
    }

    /** Ringkasan pelayan aktif untuk paparan. Tidak menyahsulit password dan tidak menyentuh Keystore. */
    public static final class Summary {
        public final String name;
        public final String type;
        public final String host;
        public final int port;
        public final String stationName;

        Summary(String name, String type, String host, int port, String stationName) {
            this.name = name;
            this.type = type;
            this.host = host;
            this.port = port;
            this.stationName = stationName;
        }
    }

    /** @return ringkasan pelayan aktif, atau null jika tiada / data rosak. */
    public synchronized Summary getActiveSummary() {
        String id = getActiveId();
        if (id.isEmpty()) {
            return null;
        }
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_SERVERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && id.equals(o.optString("id", ""))) {
                    return new Summary(o.optString("name", ""), o.optString("type", ""),
                            o.optString("host", ""), o.optInt("port", 0),
                            o.optString("stationName", ""));
                }
            }
        } catch (JSONException | RuntimeException ignored) {
            // Data rosak: anggap tiada pelayan aktif.
        }
        return null;
    }

    public synchronized ServerConfig get(String id) {
        for (ServerConfig c : list()) {
            if (c.getId().equals(id)) {
                return c;
            }
        }
        return null;
    }

    /**
     * Simpan atau kemas kini konfigurasi.
     * @throws IOException jika penyulitan tidak tersedia; konfigurasi tidak disimpan.
     */
    public synchronized void save(ServerConfig config) throws IOException {
        String error = config.validate();
        if (error != null) {
            throw new IOException(error);
        }
        if (config.getId().isEmpty()) {
            config.setId(java.util.UUID.randomUUID().toString());
        }
        List<ServerConfig> all = list();
        boolean replaced = false;
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).getId().equals(config.getId())) {
                all.set(i, config);
                replaced = true;
            }
        }
        if (!replaced) {
            all.add(config);
        }
        persist(all);
    }

    public synchronized void delete(String id) throws IOException {
        List<ServerConfig> all = list();
        List<ServerConfig> kept = new ArrayList<>();
        for (ServerConfig c : all) {
            if (!c.getId().equals(id)) {
                kept.add(c);
            }
        }
        persist(kept);
    }

    public synchronized String getActiveId() {
        return prefs.getString(KEY_ACTIVE, "");
    }

    public synchronized void setActiveId(String id) {
        prefs.edit().putString(KEY_ACTIVE, id == null ? "" : id).apply();
    }

    /** Pelayan aktif, atau null jika tiada / sudah dipadam. */
    public synchronized ServerConfig getActive() {
        String id = getActiveId();
        return id.isEmpty() ? null : get(id);
    }

    private void persist(List<ServerConfig> configs) throws IOException {
        JSONArray arr = new JSONArray();
        try {
            for (ServerConfig c : configs) {
                arr.put(toJson(c));
            }
        } catch (JSONException e) {
            throw new IOException("Gagal menyusun konfigurasi");
        }
        prefs.edit().putString(KEY_SERVERS, arr.toString()).apply();
    }

    private static JSONObject toJson(ServerConfig c) throws JSONException, IOException {
        JSONObject o = new JSONObject();
        o.put("id", c.getId());
        o.put("name", c.getName());
        o.put("type", c.getType().name());
        o.put("host", c.getHost());
        o.put("port", c.getPort());
        o.put("tls", c.isTls());
        o.put("mount", c.getMount());
        o.put("streamId", c.getStreamId());
        o.put("username", c.getUsername());
        try {
            o.put("passwordEnc", CredentialCipher.encrypt(c.getPassword()));
            o.put("adminPasswordEnc", CredentialCipher.encrypt(c.getAdminPassword()));
        } catch (GeneralSecurityException e) {
            throw new IOException("Penyimpanan selamat tidak tersedia pada peranti ini");
        }
        o.put("takeover", c.isTakeover());
        o.put("bitrateKbps", c.getBitrateKbps());
        o.put("channels", c.getChannels());
        o.put("stationName", c.getStationName());
        o.put("description", c.getDescription());
        o.put("genre", c.getGenre());
        o.put("url", c.getUrl());
        return o;
    }

    private static ServerConfig fromJson(JSONObject o) throws JSONException {
        ServerConfig c = new ServerConfig();
        c.setId(o.getString("id"));
        c.setName(o.optString("name", ""));
        c.setType("SHOUTCAST".equals(o.optString("type", "ICECAST"))
                ? ServerConfig.Type.SHOUTCAST : ServerConfig.Type.ICECAST);
        c.setHost(o.optString("host", ""));
        c.setPort(o.optInt("port", 8000));
        c.setTls(o.optBoolean("tls", false));
        c.setMount(o.optString("mount", "/live"));
        c.setStreamId(o.optInt("streamId", 0));
        c.setUsername(o.optString("username", "source"));
        try {
            c.setPassword(CredentialCipher.decrypt(o.optString("passwordEnc", "")));
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            // Kunci hilang atau data rosak (termasuk Base64 tidak sah): password kosong,
            // pengguna perlu memasukkannya semula. Mesej ralat tidak dilog kerana mungkin sensitif.
            c.setPassword("");
        }
        try {
            c.setAdminPassword(CredentialCipher.decrypt(o.optString("adminPasswordEnc", "")));
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            c.setAdminPassword("");
        }
        c.setTakeover(o.optBoolean("takeover", false));
        c.setBitrateKbps(o.optInt("bitrateKbps", 128));
        c.setChannels(o.optInt("channels", 2));
        String savedStation = o.optString("stationName", "GEMINIFM");
        // Profil lama menyimpan nama stesen asal sebelum penjenamaan GEMINIFM.
        c.setStationName("BLACK RADIO".equals(savedStation) ? "GEMINIFM" : savedStation);
        c.setDescription(o.optString("description", ""));
        c.setGenre(o.optString("genre", ""));
        c.setUrl(o.optString("url", ""));
        return c;
    }
}
