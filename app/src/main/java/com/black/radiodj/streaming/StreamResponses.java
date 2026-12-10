package com.black.radiodj.streaming;

import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pengurai respons pelayan. Tiada I/O, jadi boleh diuji tanpa Android.
 * Kod status HTTP sahaja tidak mencukupi: sambungan diterima hanya jika respons jelas menyatakan
 * source diterima.
 */
public final class StreamResponses {

    private static final Pattern ICECAST_STATUS =
            Pattern.compile("^(HTTP/\\d\\.\\d|ICY)\\s+(\\d{3})\\s*(.*)$");

    private StreamResponses() {
    }

    /** Kod status Icecast. Mengembalikan null jika source diterima, atau pengecualian yang sesuai. */
    public static IOException interpretIcecast(String headerBlock) {
        String statusLine = firstLine(headerBlock);
        Matcher m = ICECAST_STATUS.matcher(statusLine);
        if (!m.find()) {
            return new StreamErrors.ServerUnavailableException(
                    "Respons pelayan tidak dikenali: " + truncate(statusLine));
        }
        int code = Integer.parseInt(m.group(2));
        String reason = m.group(3) == null ? "" : m.group(3).trim();
        String lower = (headerBlock == null ? "" : headerBlock).toLowerCase(java.util.Locale.ROOT);

        if (code == 200) {
            return null;
        }
        if (code == 401) {
            return new StreamErrors.AuthFailedException(
                    "Pengesahan gagal: username atau password source salah");
        }
        if (code == 403 && (lower.contains("in use") || reason.toLowerCase(java.util.Locale.ROOT).contains("in use"))) {
            return new StreamErrors.SourceRejectedException(
                    "Mount point sedang digunakan oleh source lain");
        }
        if (code == 403) {
            return new StreamErrors.SourceRejectedException("Sambungan source ditolak pelayan (403)");
        }
        if (code == 404) {
            return new StreamErrors.SourceRejectedException(
                    "Mount point tidak tersedia. Semak nama mount point");
        }
        if (code == 400 || code == 415) {
            return new StreamErrors.SourceRejectedException(
                    "Format audio ditolak pelayan. Semak content type dan format audio");
        }
        if (code >= 500) {
            return new StreamErrors.ServerUnavailableException(
                    "Pelayan tidak tersedia (" + code + " " + reason + ")");
        }
        return new StreamErrors.SourceRejectedException(
                "Source ditolak pelayan (" + code + " " + reason + ")");
    }

    /** Respons SHOUTcast v1 atau v2: baris pertama "OK" atau "OK2" bermaksud source diterima. */
    public static IOException interpretShoutcast(String firstLine) {
        String line = firstLine == null ? "" : firstLine.trim();
        if (line.isEmpty()) {
            return new StreamErrors.ServerUnavailableException("Tiada respons daripada pelayan SHOUTcast");
        }
        if (line.startsWith("OK")) {
            return null;
        }
        String lower = line.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("invalid password") || lower.contains("bad password")) {
            return new StreamErrors.AuthFailedException(
                    "Pengesahan gagal: source password SHOUTcast salah");
        }
        if (lower.contains("already") || lower.contains("in use")) {
            return new StreamErrors.SourceRejectedException(
                    "Stream SHOUTcast sudah digunakan oleh source lain");
        }
        return new StreamErrors.SourceRejectedException(
                "Source ditolak pelayan SHOUTcast: " + truncate(line));
    }

    private static String firstLine(String block) {
        if (block == null) {
            return "";
        }
        int nl = block.indexOf('\n');
        String first = nl >= 0 ? block.substring(0, nl) : block;
        return first.replace("\r", "").trim();
    }

    private static String truncate(String s) {
        return s.length() > 120 ? s.substring(0, 120) + "..." : s;
    }
}
