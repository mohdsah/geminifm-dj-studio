package com.black.radiodj.streaming;

/** Gambaran tidak berubah keadaan siaran pada satu saat, untuk dashboard dan notifikasi. */
public final class LiveSnapshot {

    public final StreamingStatus status;
    public final String message;
    public final String stationName;
    public final String serverName;
    /** true semasa menyambung atau sesi berjalan (termasuk reconnect). */
    public final boolean busy;
    public final boolean canReconnect;
    public final double uploadKbps;
    public final int targetBitrateKbps;
    /** Tempoh sejak audio pertama berjaya dihantar; 0 jika belum LIVE. */
    public final long broadcastMs;
    public final long bytesSent;
    public final long droppedPackets;
    public final int reconnectCount;
    /** Bilangan pendengar semasa daripada statistik pelayan; -1 jika tidak diketahui. */
    public final int listeners;

    public LiveSnapshot(StreamingStatus status, String message, String stationName, String serverName,
                        boolean busy, boolean canReconnect, double uploadKbps, int targetBitrateKbps,
                        long broadcastMs, long bytesSent, long droppedPackets, int reconnectCount) {
        this(status, message, stationName, serverName, busy, canReconnect, uploadKbps, targetBitrateKbps,
                broadcastMs, bytesSent, droppedPackets, reconnectCount, -1);
    }

    public LiveSnapshot(StreamingStatus status, String message, String stationName, String serverName,
                        boolean busy, boolean canReconnect, double uploadKbps, int targetBitrateKbps,
                        long broadcastMs, long bytesSent, long droppedPackets, int reconnectCount, int listeners) {
        this.status = status == null ? StreamingStatus.OFFLINE : status;
        this.message = message == null ? "" : message;
        this.stationName = stationName == null ? "" : stationName;
        this.serverName = serverName == null ? "" : serverName;
        this.busy = busy;
        this.canReconnect = canReconnect;
        this.uploadKbps = uploadKbps;
        this.targetBitrateKbps = targetBitrateKbps;
        this.broadcastMs = Math.max(0L, broadcastMs);
        this.bytesSent = bytesSent;
        this.droppedPackets = droppedPackets;
        this.reconnectCount = reconnectCount;
        this.listeners = listeners;
    }

    public static LiveSnapshot offline() {
        return new LiveSnapshot(StreamingStatus.OFFLINE, "", "", "", false, false, 0.0, 0, 0L, 0L, 0L, 0);
    }

    public boolean isLive() {
        return status == StreamingStatus.LIVE;
    }

    /** Status yang membenarkan butang RECONNECT dipaparkan. */
    public boolean showReconnect() {
        return canReconnect && (status == StreamingStatus.ERROR || status == StreamingStatus.RECONNECTING);
    }
}
