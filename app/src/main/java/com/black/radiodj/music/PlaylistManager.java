package com.black.radiodj.music;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Penyimpanan beberapa playlist dalam SharedPreferences (JSON). "My Playlist" dan "AutoDJ" sentiasa ada;
 * pengguna boleh menambah playlist kategori sendiri (contoh Dusun, Iban, Melayu) supaya lagu tidak bercampur.
 *
 * Kaedah tanpa ID playlist (getTracks, contains, addTrack, removeTrack) kekal berfungsi pada "My Playlist"
 * supaya skrin lama (Player, Beranda) tidak berubah kelakuan. Data lama (satu playlist) dipindahkan secara
 * automatik ke "My Playlist".
 */
public final class PlaylistManager {


    private static final String PREFS_NAME = "black_radio_playlists";
    private static final String KEY_LEGACY_TRACKS = "my_playlist_tracks";
    private static final String KEY_V2 = "playlists_v2";
    private static PlaylistManager instance;

    /** Ringkasan satu playlist untuk paparan senarai. */
    public static final class Summary {
        public final String id;
        public final String name;
        public final int count;
        public final boolean system;

        Summary(String id, String name, int count, boolean system) {
            this.id = id;
            this.name = name;
            this.count = count;
            this.system = system;
        }
    }

    private final SharedPreferences prefs;
    private final PlaylistModel model = new PlaylistModel();

    private PlaylistManager(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        load();
    }

    public static synchronized PlaylistManager getInstance(Context context) {
        if (instance == null) {
            instance = new PlaylistManager(context);
        }
        return instance;
    }

    // ---------- Capaian ----------

    public synchronized List<Summary> summaries() {
        List<Summary> out = new ArrayList<>();
        for (PlaylistModel.Playlist p : model.playlists()) {
            out.add(new Summary(p.id, p.name, p.tracks.size(), p.isSystem()));
        }
        return out;
    }

    public synchronized String name(String id) {
        PlaylistModel.Playlist p = model.get(id);
        return p == null ? "" : p.name;
    }

    public synchronized boolean exists(String id) {
        return model.get(id) != null;
    }

    public synchronized boolean isSystem(String id) {
        PlaylistModel.Playlist p = model.get(id);
        return p != null && p.isSystem();
    }

    public synchronized List<AudioTrack> tracks(String id) {
        return model.tracks(id);
    }

    public synchronized int count(String id) {
        return model.count(id);
    }

    public synchronized boolean contains(String id, String uri) {
        return model.contains(id, uri);
    }

    public synchronized String validateName(String raw, String ignoreId) {
        return model.validateName(raw, ignoreId);
    }

    // ---------- Perubahan (disimpan serta-merta) ----------

    /** @return ID playlist baharu, atau null jika nama tidak sah. */
    public synchronized String create(String name) {
        PlaylistModel.Playlist p = model.create(name);
        if (p == null) {
            return null;
        }
        save();
        return p.id;
    }

    public synchronized boolean rename(String id, String name) {
        boolean ok = model.rename(id, name);
        if (ok) {
            save();
        }
        return ok;
    }

    public synchronized boolean delete(String id) {
        boolean ok = model.delete(id);
        if (ok) {
            save();
        }
        return ok;
    }

    public synchronized boolean addTrack(String id, AudioTrack track) {
        boolean ok = model.add(id, track);
        if (ok) {
            save();
        }
        return ok;
    }

    /** @return bilangan lagu baharu yang ditambah. */
    public synchronized int addTracks(String id, List<AudioTrack> tracks) {
        int n = model.addAll(id, tracks);
        if (n > 0) {
            save();
        }
        return n;
    }

    public synchronized boolean removeTrack(String id, String uri) {
        boolean ok = model.remove(id, uri);
        if (ok) {
            save();
        }
        return ok;
    }

    public synchronized boolean move(String id, int from, int to) {
        boolean ok = model.move(id, from, to);
        if (ok && from != to) {
            save();
        }
        return ok;
    }

    public synchronized void clear(String id) {
        model.clear(id);
        save();
    }

    public synchronized boolean transfer(String fromId, String toId, String uri, boolean removeFromSource) {
        boolean ok = model.transfer(fromId, toId, uri, removeFromSource);
        if (ok) {
            save();
        }
        return ok;
    }

    // ---------- API lama: "My Playlist" ----------

    public synchronized List<AudioTrack> getTracks() {
        return model.tracks(PlaylistModel.DEFAULT_ID);
    }

    public synchronized boolean contains(String uri) {
        return model.contains(PlaylistModel.DEFAULT_ID, uri);
    }

    /** @return false jika lagu sudah ada dalam My Playlist. */
    public synchronized boolean addTrack(AudioTrack track) {
        return addTrack(PlaylistModel.DEFAULT_ID, track);
    }

    /** @return false jika lagu tidak ditemui dalam My Playlist. */
    public synchronized boolean removeTrack(String uri) {
        return removeTrack(PlaylistModel.DEFAULT_ID, uri);
    }

    // ---------- Simpanan ----------

    private void load() {
        String raw = prefs.getString(KEY_V2, null);
        if (raw != null) {
            try {
                JSONArray arr = new JSONObject(raw).getJSONArray("playlists");
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    model.restore(o.getString("id"), o.optString("name", ""), readTracks(o.optJSONArray("tracks")));
                }
                model.ensureSystem();
                return;
            } catch (JSONException e) {
                // Data rosak: jatuh balik kepada data lama / kosong dan bukan crash.
            }
        }
        migrateLegacy();
    }

    /** Data versi lama: satu senarai lagu = My Playlist. Kunci lama tidak dipadam. */
    private void migrateLegacy() {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_LEGACY_TRACKS, "[]"));
            model.restore(PlaylistModel.DEFAULT_ID, PlaylistModel.DEFAULT_NAME, readTracks(arr));
        } catch (JSONException e) {
            // Data rosak: My Playlist kosong.
        }
        model.ensureSystem();
        save();
    }

    private static List<AudioTrack> readTracks(JSONArray arr) {
        List<AudioTrack> out = new ArrayList<>();
        if (arr == null) {
            return out;
        }
        for (int i = 0; i < arr.length(); i++) {
            try {
                out.add(AudioTrack.fromJson(arr.getJSONObject(i)));
            } catch (JSONException e) {
                // Langkau entri rosak sahaja.
            }
        }
        return out;
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (PlaylistModel.Playlist p : model.playlists()) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                JSONArray tracks = new JSONArray();
                for (AudioTrack t : p.tracks) {
                    tracks.put(t.toJson());
                }
                o.put("tracks", tracks);
                arr.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("v", 2);
            root.put("playlists", arr);
            prefs.edit().putString(KEY_V2, root.toString()).apply();
        } catch (JSONException e) {
            // Gagal menyimpan: data dalam memori kekal; cuba lagi pada perubahan seterusnya.
        }
    }
}
