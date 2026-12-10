package com.black.radiodj.streaming;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** Pengekodan HTTP Basic untuk source Icecast. Password tidak pernah dilog. */
public final class SourceAuthentication {

    private SourceAuthentication() {
    }

    public static String basic(String username, String password) {
        String raw = (username == null ? "" : username) + ":" + (password == null ? "" : password);
        return "Basic " + Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
