package com.black.radiodj.music;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Model library manual: senarai lagu yang ditambah pengguna dan folder buatan pengguna. Tiada imbasan automatik.
 * Logik tulen (tiada Android) supaya boleh diuji di JVM. Penyimpanan dibuat oleh LibraryStore.
 *
 * Satu lagu (dikenali melalui URI) berada dalam paling banyak satu folder; lagu tanpa folder ialah FOLDER_NONE.
 */
public final class LibraryModel {

    /** Penapis: semua lagu. */
    public static final String FOLDER_ALL = "*";
    /** Penapis dan nilai folder bagi lagu yang tiada folder. */
    public static final String FOLDER_NONE = "";
    public static final int MAX_FOLDER_NAME = 40;
    /** Folder yang digunakan AutoDJ sebagai sumber jingle (dipadankan tanpa mengira huruf besar/kecil). */
    public static final String PROMO_FOLDER_NAME = "Lagu Promo";

    /** Cadangan nama folder (pengguna boleh menambah semuanya dengan satu sentuhan, atau membuat sendiri). */
    public static final String[] SUGGESTED_FOLDERS = {
            "Lagu Dusun", "Lagu Melayu", "Lagu Murut", "Lagu English",
            "Lagu AutoDJ", "Lagu GeminiFM", "Lagu AI Sendiri", PROMO_FOLDER_NAME
    };

    public static final class Folder {
        public final String id;
        public final String name;

        public Folder(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private final List<Folder> folders = new ArrayList<>();
    private final List<AudioTrack> tracks = new ArrayList<>();
    private final Map<String, String> folderOfUri = new HashMap<>();

    // ---------- Nama folder ----------

    /** Buang ruang berlebihan: trim dan satukan ruang berturutan. */
    public static String normalizeName(String raw) {
        return raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
    }

    /**
     * @param ignoreId folder yang sedang ditukar nama (dikecualikan daripada semakan pendua), atau null.
     * @return mesej ralat, atau null jika nama sah.
     */
    public String validateName(String raw, String ignoreId) {
        String name = normalizeName(raw);
        if (name.isEmpty()) {
            return "Nama folder tidak boleh kosong";
        }
        if (name.length() > MAX_FOLDER_NAME) {
            return "Nama folder terlalu panjang (maksimum " + MAX_FOLDER_NAME + " aksara)";
        }
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i))) {
                return "Nama folder mengandungi aksara yang tidak dibenarkan";
            }
        }
        String lower = name.toLowerCase(Locale.ROOT);
        for (Folder f : folders) {
            if (!f.id.equals(ignoreId) && f.name.toLowerCase(Locale.ROOT).equals(lower)) {
                return "Folder dengan nama ini sudah ada";
            }
        }
        return null;
    }

    // ---------- Folder ----------

    public synchronized List<Folder> folders() {
        return new ArrayList<>(folders);
    }

    public synchronized Folder folder(String id) {
        for (Folder f : folders) {
            if (f.id.equals(id)) {
                return f;
            }
        }
        return null;
    }

    /** @return folder baharu, atau null jika nama tidak sah. */
    public synchronized Folder createFolder(String raw) {
        if (validateName(raw, null) != null) {
            return null;
        }
        Folder f = new Folder("f" + UUID.randomUUID(), normalizeName(raw));
        folders.add(f);
        return f;
    }

    public synchronized boolean renameFolder(String id, String raw) {
        if (validateName(raw, id) != null) {
            return false;
        }
        for (int i = 0; i < folders.size(); i++) {
            if (folders.get(i).id.equals(id)) {
                folders.set(i, new Folder(id, normalizeName(raw)));
                return true;
            }
        }
        return false;
    }

    /** Padam folder sahaja. Lagu di dalamnya kekal dalam library sebagai "tanpa folder". */
    public synchronized boolean deleteFolder(String id) {
        Folder target = folder(id);
        if (target == null) {
            return false;
        }
        folders.remove(target);
        for (Map.Entry<String, String> e : folderOfUri.entrySet()) {
            if (id.equals(e.getValue())) {
                e.setValue(FOLDER_NONE);
            }
        }
        return true;
    }

    /** Tambah folder cadangan yang belum wujud. @return bilangan folder yang ditambah. */
    public synchronized int addSuggestedFolders() {
        int added = 0;
        for (String name : SUGGESTED_FOLDERS) {
            if (createFolder(name) != null) {
                added++;
            }
        }
        return added;
    }

    // ---------- Lagu ----------

    /**
     * Tambah lagu ke folder. Lagu yang sudah ada dalam library (URI sama) dilangkau dan tidak dialihkan.
     * @param folderId folder sasaran; ID tidak dikenali atau FOLDER_ALL dianggap tanpa folder.
     * @return bilangan lagu baharu yang ditambah.
     */
    public synchronized int addTracks(List<AudioTrack> newTracks, String folderId) {
        String target = folder(folderId) != null ? folderId : FOLDER_NONE;
        int added = 0;
        for (AudioTrack t : newTracks) {
            if (t.uri.isEmpty() || folderOfUri.containsKey(t.uri)) {
                continue;
            }
            tracks.add(t);
            folderOfUri.put(t.uri, target);
            added++;
        }
        return added;
    }

    public synchronized boolean moveTrack(String uri, String folderId) {
        if (!folderOfUri.containsKey(uri)) {
            return false;
        }
        folderOfUri.put(uri, folder(folderId) != null ? folderId : FOLDER_NONE);
        return true;
    }

    public synchronized boolean removeTrack(String uri) {
        if (!folderOfUri.containsKey(uri)) {
            return false;
        }
        folderOfUri.remove(uri);
        for (int i = 0; i < tracks.size(); i++) {
            if (tracks.get(i).uri.equals(uri)) {
                tracks.remove(i);
                break;
            }
        }
        return true;
    }

    public synchronized String folderIdOf(String uri) {
        String id = folderOfUri.get(uri);
        return id == null ? FOLDER_NONE : id;
    }

    /** @param folderId FOLDER_ALL, FOLDER_NONE atau ID folder. */
    public synchronized List<AudioTrack> tracksIn(String folderId) {
        List<AudioTrack> out = new ArrayList<>();
        for (AudioTrack t : tracks) {
            if (FOLDER_ALL.equals(folderId) || folderIdOf(t.uri).equals(folderId)) {
                out.add(t);
            }
        }
        return out;
    }

    public synchronized int count(String folderId) {
        return tracksIn(folderId).size();
    }

    // ---------- Pemulihan daripada storan ----------

    /** Gantikan keseluruhan keadaan. Rujukan folder yang tidak wujud dianggap tanpa folder. */
    public synchronized void restore(List<Folder> savedFolders, List<AudioTrack> savedTracks,
                                     Map<String, String> savedAssignments) {
        folders.clear();
        tracks.clear();
        folderOfUri.clear();
        folders.addAll(savedFolders);
        for (AudioTrack t : savedTracks) {
            if (t.uri.isEmpty() || folderOfUri.containsKey(t.uri)) {
                continue;
            }
            String f = savedAssignments.get(t.uri);
            tracks.add(t);
            folderOfUri.put(t.uri, f != null && folder(f) != null ? f : FOLDER_NONE);
        }
    }

    public synchronized List<AudioTrack> allTracks() {
        return new ArrayList<>(tracks);
    }
}
