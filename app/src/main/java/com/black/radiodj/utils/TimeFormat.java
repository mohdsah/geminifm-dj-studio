package com.black.radiodj.utils;

import java.util.Locale;

/** Penukaran masa untuk dashboard dan player. */
public final class TimeFormat {

    private TimeFormat() {
    }

    /** Saat kepada HH:MM:SS (digunakan oleh dashboard Fasa 1). */
    public static String formatDuration(long totalSeconds) {
        long s = Math.max(0L, totalSeconds);
        long hours = s / 3600;
        long minutes = (s % 3600) / 60;
        long seconds = s % 60;
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds);
    }

    /** Milisaat kepada M:SS, atau H:MM:SS jika melebihi satu jam. */
    public static String formatClock(long millis) {
        long totalSeconds = Math.max(0L, millis) / 1000L;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, seconds);
    }
}
