package com.black.radiodj.music;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Penyimpanan library manual (lagu dan folder) dalam SharedPreferences sebagai JSON. Hanya lagu yang pengguna
 * tambah sendiri; tiada imbasan MediaStore. Data rosak tidak menyebabkan crash: library bermula kosong.
 */
public final class LibraryStore {

    private static final String PREFS_NAME = "black_radio_library";
    private static final String KEY_DATA = "library_v1";
    private static LibraryStore instance;

    private final SharedPreferences prefs;
    private final LibraryModel model = new LibraryModel();

    private LibraryStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        load();
    }

    public static synchronized LibraryStore getInstance(Context context) {
        if (instance == null) {
            instance = new LibraryStore(context);
        }
        return instance;
    }

    // ---------- Capaian ----------

    public List<LibraryModel.Folder> folders() {
        return model.folders();
    }

    public LibraryModel.Folder folder(String id) {
        return model.folder(id);
    }

    public List<AudioTrack> tracksIn(String folderId) {
        return model.tracksIn(folderId);
    }

    public int count(String folderId) {
        return model.count(folderId);
    }

    public String validateFolderName(String raw, String ignoreId) {
        return model.validateName(raw, ignoreId);
    }

    // ---------- Perubahan (disimpan serta-merta) ----------

    public LibraryModel.Folder createFolder(String name) {
        LibraryModel.Folder f = model.createFolder(name);
        if (f != null) {
            save();
        }
        return f;
    }

    public boolean renameFolder(String id, String name) {
        boolean ok = model.renameFolder(id, name);
        if (ok) {
            save();
        }
        return ok;
    }

    public boolean deleteFolder(String id) {
        boolean ok = model.deleteFolder(id);
        if (ok) {
            save();
        }
        return ok;
    }

    public int addSuggestedFolders() {
        int n = model.addSuggestedFolders();
        if (n > 0) {
            save();
        }
        return n;
    }

    public int addTracks(List<AudioTrack> tracks, String folderId) {
        int n = model.addTracks(tracks, folderId);
        if (n > 0) {
            save();
        }
        return n;
    }

    public boolean moveTrack(String uri, String folderId) {
        boolean ok = model.moveTrack(uri, folderId);
        if (ok) {
            save();
        }
        return ok;
    }

    public boolean removeTrack(String uri) {
        boolean ok = model.removeTrack(uri);
        if (ok) {
            save();
        }
        return ok;
    }

    // ---------- Storan ----------

    private synchronized void load() {
        List<LibraryModel.Folder> folders = new ArrayList<>();
        List<AudioTrack> tracks = new ArrayList<>();
        Map<String, String> assign = new HashMap<>();
        try {
            JSONObject root = new JSONObject(prefs.getString(KEY_DATA, "{}"));
            JSONArray fa = root.optJSONArray("folders");
            if (fa != null) {
                for (int i = 0; i < fa.length(); i++) {
                    JSONObject o = fa.optJSONObject(i);
                    if (o != null && !o.optString("id", "").isEmpty() && !o.optString("name", "").isEmpty()) {
                        folders.add(new LibraryModel.Folder(o.getString("id"), o.getString("name")));
                    }
                }
            }
            JSONArray ta = root.optJSONArray("tracks");
            if (ta != null) {
                for (int i = 0; i < ta.length(); i++) {
                    try {
                        JSONObject o = ta.getJSONObject(i);
                        AudioTrack t = AudioTrack.fromJson(o);
                        tracks.add(t);
                        assign.put(t.uri, o.optString("folder", LibraryModel.FOLDER_NONE));
                    } catch (JSONException | RuntimeException e) {
                        // Satu entri rosak dilangkau; entri lain selamat.
                    }
                }
            }
        } catch (JSONException | RuntimeException e) {
            folders.clear();
            tracks.clear();
            assign.clear();
        }
        model.restore(folders, tracks, assign);
    }

    private synchronized void save() {
        try {
            JSONArray fa = new JSONArray();
            for (LibraryModel.Folder f : model.folders()) {
                fa.put(new JSONObject().put("id", f.id).put("name", f.name));
            }
            JSONArray ta = new JSONArray();
            for (AudioTrack t : model.allTracks()) {
                JSONObject o = t.toJson();
                o.put("folder", model.folderIdOf(t.uri));
                ta.put(o);
            }
            JSONObject root = new JSONObject().put("v", 1).put("folders", fa).put("tracks", ta);
            prefs.edit().putString(KEY_DATA, root.toString()).apply();
        } catch (JSONException e) {
            // Tidak dapat menyimpan: keadaan dalam memori kekal untuk sesi ini.
        }
    }
}
