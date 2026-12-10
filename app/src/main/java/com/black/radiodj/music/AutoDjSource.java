package com.black.radiodj.music;

import android.content.Context;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Sumber lagu AutoDJ: satu playlist (contoh playlist "AutoDJ") atau satu folder Library. Senarai dibaca semula
 * setiap kali AutoDJ merancang pusingan baharu, jadi lagu yang ditambah semasa siaran berjalan turut masuk
 * pada pusingan seterusnya. Jingle sentiasa datang daripada folder Lagu Promo dan tidak dimainkan sebagai lagu.
 */
public final class AutoDjSource {

    public final boolean playlist;
    /** ID playlist atau ID folder (termasuk LibraryModel.FOLDER_ALL / FOLDER_NONE). */
    public final String id;

    private AutoDjSource(boolean playlist, String id) {
        this.playlist = playlist;
        this.id = id;
    }

    public static AutoDjSource ofPlaylist(String playlistId) {
        return new AutoDjSource(true, playlistId);
    }

    public static AutoDjSource ofFolder(String folderId) {
        return new AutoDjSource(false, folderId);
    }

    public List<AudioTrack> jingles(Context context) {
        LibraryStore store = LibraryStore.getInstance(context);
        for (LibraryModel.Folder f : store.folders()) {
            if (f.name.equalsIgnoreCase(LibraryModel.PROMO_FOLDER_NAME)) {
                return store.tracksIn(f.id);
            }
        }
        return new ArrayList<>();
    }

    public List<AudioTrack> songs(Context context) {
        Set<String> jingleUris = new HashSet<>();
        for (AudioTrack t : jingles(context)) {
            jingleUris.add(t.uri);
        }
        List<AudioTrack> all = playlist
                ? PlaylistManager.getInstance(context).tracks(id)
                : LibraryStore.getInstance(context).tracksIn(id);
        List<AudioTrack> songs = new ArrayList<>();
        for (AudioTrack t : all) {
            if (!jingleUris.contains(t.uri)) {
                songs.add(t);
            }
        }
        return songs;
    }
}
