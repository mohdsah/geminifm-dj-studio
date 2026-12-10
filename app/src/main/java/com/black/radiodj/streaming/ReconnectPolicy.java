package com.black.radiodj.streaming;

/** Dasar sambung semula: bilangan percubaan terhad dan backoff eksponen berhad (1s, 2s, 4s, 8s, 8s...). */
public final class ReconnectPolicy {

    public static final long BASE_DELAY_MS = 1000L;
    public static final long MAX_DELAY_MS = 8000L;

    private ReconnectPolicy() {
    }

    /** @param attempt percubaan ke-N bermula dari 1. */
    public static long delayMs(int attempt) {
        int a = Math.max(1, attempt);
        int shift = Math.min(a - 1, 3);
        return Math.min(MAX_DELAY_MS, BASE_DELAY_MS << shift);
    }

    public static boolean canRetry(int attempt, int maxAttempts) {
        return attempt >= 1 && attempt <= maxAttempts;
    }

    /** Ralat pengesahan tidak patut diulang kerana kredensial yang sama akan ditolak lagi. */
    public static boolean isRetryable(java.io.IOException e) {
        return !(e instanceof StreamErrors.AuthFailedException);
    }
}
