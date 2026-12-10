package com.black.radiodj.music;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;

import com.black.radiodj.utils.AudioPermissionHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Membaca lagu daripada MediaStore di luar thread utama.
 * Callback sentiasa dipanggil pada thread utama.
 */
public final class MusicLibraryManager {

    public enum LoadStatus { OK, PERMISSION_DENIED, ERROR }

    public interface Callback {
        void onLoaded(List<AudioTrack> tracks, LoadStatus status);
    }

    private static final String MEDIASTORE_UNKNOWN_ARTIST = "<unknown>";
    private static MusicLibraryManager instance;

    private final Context appContext;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private MusicLibraryManager(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public static synchronized MusicLibraryManager getInstance(Context context) {
        if (instance == null) {
            instance = new MusicLibraryManager(context);
        }
        return instance;
    }

    public void refresh(Callback callback) {
        if (!AudioPermissionHelper.hasAudioPermission(appContext)) {
            mainHandler.post(() -> callback.onLoaded(Collections.emptyList(), LoadStatus.PERMISSION_DENIED));
            return;
        }
        executor.execute(() -> {
            List<AudioTrack> result = Collections.emptyList();
            LoadStatus status = LoadStatus.OK;
            try {
                result = queryMediaStore();
            } catch (SecurityException e) {
                status = LoadStatus.PERMISSION_DENIED;
            } catch (RuntimeException e) {
                status = LoadStatus.ERROR;
            }
            final List<AudioTrack> finalResult = result;
            final LoadStatus finalStatus = status;
            mainHandler.post(() -> callback.onLoaded(finalResult, finalStatus));
        });
    }

    private List<AudioTrack> queryMediaStore() {
        Uri collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        List<AudioTrack> list = new ArrayList<>();

        try (Cursor c = appContext.getContentResolver().query(collection, projection, selection, null, null)) {
            if (c == null) {
                return list;
            }
            int idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
            int artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
            int albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
            int durationCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
            int sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE);

            while (c.moveToNext()) {
                long id = c.getLong(idCol);
                String title = c.getString(titleCol);
                if (title == null || title.trim().isEmpty()) {
                    title = c.getString(nameCol);
                }
                String artist = c.getString(artistCol);
                if (MEDIASTORE_UNKNOWN_ARTIST.equals(artist)) {
                    artist = null;
                }
                Uri uri = ContentUris.withAppendedId(collection, id);
                list.add(new AudioTrack(id, uri.toString(), title, artist,
                        c.getString(albumCol), c.getLong(durationCol), c.getLong(sizeCol)));
            }
        }
        return list;
    }

    /** Susun mengikut tajuk, tanpa mengira huruf besar atau kecil. */
    public static void sortByTitle(List<AudioTrack> list, boolean ascending) {
        Comparator<AudioTrack> byTitle = Comparator.comparing(t -> t.title.toLowerCase(Locale.ROOT));
        Collections.sort(list, ascending ? byTitle : byTitle.reversed());
    }
}
