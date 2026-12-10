package com.black.radiodj.music;

/** Keputusan tulen (tanpa Android) untuk mula semula dan pemantauan AutoDJ; mudah diuji di JVM. */
public final class AutoDjPolicy {

    private AutoDjPolicy() {
    }

    /**
     * Pemantau servis: cuba mulakan semula siaran jika AutoDJ mahu siaran, AutoDJ sedang berjalan, tiada sesi siaran
     * aktif dan pelayan tidak mempunyai sumber lain (streamStatus 1 = ada DJ lain sedang siaran).
     */
    public static boolean shouldRestartStream(boolean wantLive, boolean autoDjActive, boolean streamBusy,
                                              int streamStatus) {
        return wantLive && autoDjActive && !streamBusy && streamStatus != 1;
    }

    /**
     * Boleh Receiver memulakan servis foreground serta-merta? Sebelum Android 12 sentiasa. Android 12-14 hanya
     * selepas BOOT_COMPLETED. Android 15+ tidak membenarkan servis mediaPlayback dimulakan dari BOOT_COMPLETED.
     */
    public static boolean canStartForegroundFromReceiver(int sdk, boolean bootCompleted) {
        if (sdk < 31) {
            return true;
        }
        return bootCompleted && sdk < 35;
    }
}
