package com.black.radiodj.music;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Niat "AutoDJ patut berjalan" yang disimpan supaya AutoDJ boleh disambung semula selepas telefon dihidupkan semula
 * atau proses dimatikan sistem. Dikosongkan apabila pengguna menghentikan AutoDJ dengan sengaja.
 */
public final class AutoDjRunState {

    private static final String PREFS = "autodj_run";
    private static final String K_ACTIVE = "active";
    private static final String K_PLAYLIST = "playlist";
    private static final String K_SOURCE_ID = "source_id";
    private static final String K_SHUFFLE = "shuffle";
    private static final String K_JINGLE = "jingle_every";
    private static final String K_CROSSFADE = "crossfade_ms";
    private static final String K_LIVE = "live";

    /** true semasa AutoDJ benar-benar berjalan dalam proses ini (hilang apabila proses dimatikan). */
    public static volatile boolean runningInProcess;

    public static final class Config {
        public final AutoDjSource source;
        public final AutoDjPlanner.Options options;
        public final int crossfadeMs;

        Config(AutoDjSource source, AutoDjPlanner.Options options, int crossfadeMs) {
            this.source = source;
            this.options = options;
            this.crossfadeMs = crossfadeMs;
        }
    }

    private final SharedPreferences prefs;

    private AutoDjRunState(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static AutoDjRunState get(Context context) {
        return new AutoDjRunState(context);
    }

    public void save(AutoDjSource source, AutoDjPlanner.Options options, int crossfadeMs) {
        prefs.edit()
                .putBoolean(K_ACTIVE, true)
                .putBoolean(K_PLAYLIST, source.playlist)
                .putString(K_SOURCE_ID, source.id)
                .putBoolean(K_SHUFFLE, options.shuffle)
                .putInt(K_JINGLE, options.jingleEvery)
                .putInt(K_CROSSFADE, crossfadeMs)
                .apply();
    }

    public void saveCrossfade(int crossfadeMs) {
        if (isActive()) {
            prefs.edit().putInt(K_CROSSFADE, crossfadeMs).apply();
        }
    }

    public boolean isActive() {
        return prefs.getBoolean(K_ACTIVE, false);
    }

    /** @return null jika AutoDJ tidak aktif atau data tidak lengkap. */
    public Config load() {
        String id = prefs.getString(K_SOURCE_ID, null);
        if (!isActive() || id == null || id.isEmpty()) {
            return null;
        }
        AutoDjSource source = prefs.getBoolean(K_PLAYLIST, false) ? AutoDjSource.ofPlaylist(id) : AutoDjSource.ofFolder(id);
        AutoDjPlanner.Options o = new AutoDjPlanner.Options();
        o.shuffle = prefs.getBoolean(K_SHUFFLE, true);
        o.jingleEvery = prefs.getInt(K_JINGLE, 0);
        return new Config(source, o, prefs.getInt(K_CROSSFADE, 0));
    }

    /** Pengguna menghentikan AutoDJ (atau AutoDJ berhenti kerana tiada lagu): jangan sambung semula sendiri. */
    public void clear() {
        prefs.edit().putBoolean(K_ACTIVE, false).putBoolean(K_LIVE, false).apply();
    }

    /** AutoDJ mahu disiarkan ke pelayan (Start Live). Dimatikan apabila pengguna menghentikan siaran dengan sengaja. */
    public void setLive(boolean live) {
        prefs.edit().putBoolean(K_LIVE, live).apply();
    }

    public boolean isLive() {
        return prefs.getBoolean(K_LIVE, false);
    }
}
