package com.black.radiodj.music;

import org.json.JSONException;
import org.json.JSONObject;

/** Model satu fail audio daripada Android MediaStore. Nilai teks tidak pernah null. */
public final class AudioTrack {

    public final long id;
    public final String uri;
    public final String title;
    public final String artist;
    public final String album;
    public final long durationMs;
    public final long sizeBytes;

    public AudioTrack(long id, String uri, String title, String artist, String album,
                      long durationMs, long sizeBytes) {
        this.id = id;
        this.uri = uri == null ? "" : uri;
        this.title = title == null ? "" : title;
        this.artist = artist == null ? "" : artist;
        this.album = album == null ? "" : album;
        this.durationMs = Math.max(0L, durationMs);
        this.sizeBytes = Math.max(0L, sizeBytes);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("uri", uri);
        o.put("title", title);
        o.put("artist", artist);
        o.put("album", album);
        o.put("durationMs", durationMs);
        o.put("sizeBytes", sizeBytes);
        return o;
    }

    public static AudioTrack fromJson(JSONObject o) throws JSONException {
        return new AudioTrack(
                o.getLong("id"),
                o.getString("uri"),
                o.optString("title", ""),
                o.optString("artist", ""),
                o.optString("album", ""),
                o.optLong("durationMs", 0L),
                o.optLong("sizeBytes", 0L));
    }

    /** Identiti lagu ialah URI MediaStore. */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof AudioTrack)) return false;
        return uri.equals(((AudioTrack) other).uri);
    }

    @Override
    public int hashCode() {
        return uri.hashCode();
    }
}
