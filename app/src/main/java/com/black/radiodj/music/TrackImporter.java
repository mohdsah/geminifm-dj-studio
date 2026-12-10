package com.black.radiodj.music;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.util.ArrayList;
import java.util.List;

/**
 * Membaca maklumat lagu (tajuk, artis, album, tempoh, saiz) daripada URI yang dipilih pengguna melalui pemilih
 * fail sistem. Memerlukan thread latar (membuka setiap fail). Tidak memerlukan izin storan.
 */
public final class TrackImporter {

    public static final class Result {
        public final List<AudioTrack> tracks = new ArrayList<>();
        public int skipped;
    }

    private TrackImporter() {
    }

    public static Result read(Context context, List<Uri> uris) {
        Result result = new Result();
        ContentResolver resolver = context.getContentResolver();
        for (Uri uri : uris) {
            AudioTrack t = readOne(context, resolver, uri);
            if (t == null) {
                result.skipped++;
            } else {
                result.tracks.add(t);
            }
        }
        return result;
    }

    private static AudioTrack readOne(Context context, ContentResolver resolver, Uri uri) {
        String type = null;
        try {
            type = resolver.getType(uri);
        } catch (RuntimeException ignored) {
            // jenis tidak diketahui: dibenarkan, penyahkod akan menentukan
        }
        if (type != null && !type.startsWith("audio/") && !type.equals("application/ogg")) {
            return null;
        }
        String name = null;
        long size = 0L;
        try (Cursor c = resolver.query(uri, new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE},
                null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = c.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0) {
                    name = c.getString(n);
                }
                if (s >= 0 && !c.isNull(s)) {
                    size = c.getLong(s);
                }
            }
        } catch (RuntimeException ignored) {
            // lazim pada sesetengah penyedia; guna maklumat daripada penerima metadata
        }

        String title = null;
        String artist = null;
        String album = null;
        long duration = 0L;
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(context, uri);
            title = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            artist = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            album = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d != null) {
                duration = Long.parseLong(d);
            }
        } catch (RuntimeException e) {
            // fail tidak dapat dibaca sebagai audio: masih ditambah menggunakan nama fail; main akan gagal dengan mesej jelas
        } finally {
            try {
                r.release(); // melempar IOException pada compileSdk 35
            } catch (RuntimeException | java.io.IOException ignored) {
                // sudah dilepaskan
            }
        }

        if (title == null || title.trim().isEmpty()) {
            title = stripExtension(name);
        }
        if (title.isEmpty()) {
            return null;
        }
        long id = uri.toString().hashCode() & 0xffffffffL;
        return new AudioTrack(id, uri.toString(), title.trim(), artist, album, duration, size);
    }

    static String stripExtension(String name) {
        if (name == null) {
            return "";
        }
        int dot = name.lastIndexOf('.');
        String base = dot > 0 && name.length() - dot <= 6 ? name.substring(0, dot) : name;
        return base.trim();
    }
}
