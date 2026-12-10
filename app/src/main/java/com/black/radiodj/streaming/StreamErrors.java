package com.black.radiodj.streaming;

import java.io.IOException;

/** Ralat transport yang dibezakan supaya mesej dan status tepat. */
public final class StreamErrors {

    private StreamErrors() {
    }

    /** Pelayan tidak dapat dihubungi: DNS, TCP, TLS, atau tamat masa. */
    public static final class ServerUnavailableException extends IOException {
        public ServerUnavailableException(String message) {
            super(message);
        }
    }

    /** Pengesahan source gagal (username atau password salah). */
    public static final class AuthFailedException extends IOException {
        public AuthFailedException(String message) {
            super(message);
        }
    }

    /** Source ditolak: mount sedang digunakan, mount tidak wujud, atau format ditolak. */
    public static final class SourceRejectedException extends IOException {
        public SourceRejectedException(String message) {
            super(message);
        }
    }
}
