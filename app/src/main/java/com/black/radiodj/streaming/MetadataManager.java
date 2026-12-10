package com.black.radiodj.streaming;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pengurus metadata siaran. Menyimpan nama stesen, tajuk dan artis.
 * Metadata TIDAK dihantar bersama audio secara automatik. StreamingEngine memanggil
 * StreamingTransport.updateMetadata, dan setiap protokol memutuskan cara menghantarnya.
 */
public final class MetadataManager {

    public interface Listener {
        void onMetadataChanged(Snapshot snapshot);
    }

    public static final class Snapshot {
        public final String stationName;
        public final String title;
        public final String artist;

        Snapshot(String stationName, String title, String artist) {
            this.stationName = stationName;
            this.title = title;
            this.artist = artist;
        }
    }

    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private String stationName = "GEMINIFM";
    private String title = "";
    private String artist = "";

    public void addListener(Listener l) {
        listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    public synchronized void setStationName(String v) {
        stationName = safe(v);
        notifyChanged();
    }

    public synchronized void setCurrentSong(String songTitle, String songArtist) {
        title = safe(songTitle);
        artist = safe(songArtist);
        notifyChanged();
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(stationName, title, artist);
    }

    private void notifyChanged() {
        Snapshot s = new Snapshot(stationName, title, artist);
        for (Listener l : listeners) {
            l.onMetadataChanged(s);
        }
    }

    private static String safe(String v) {
        return v == null ? "" : v.trim();
    }
}
