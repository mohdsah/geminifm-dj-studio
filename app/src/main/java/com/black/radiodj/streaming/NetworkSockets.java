package com.black.radiodj.streaming;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Penyambung soket dengan timeout, TLS, dan pengesahan hostname. */
public final class NetworkSockets {

    private static final int MAX_HEADER_BYTES = 8192;
    private static final int MAX_LINE_BYTES = 512;

    private NetworkSockets() {
    }

    /** Sambung TCP, dan jika TLS diaktifkan, buat handshake dan sahkan hostname. */
    public static Socket connect(StreamingConfig c) throws IOException {
        return connect(c, c.getPort());
    }

    /** Seperti connect(c) tetapi ke port tertentu (contoh port source SHOUTcast = port pendengar + 1). */
    public static Socket connect(StreamingConfig c, int port) throws IOException {
        Socket plain = null;
        try {
            plain = new Socket();
            plain.connect(new InetSocketAddress(c.getHost(), port), c.getConnectTimeoutMs());
            plain.setSoTimeout(c.getConnectTimeoutMs());
            plain.setTcpNoDelay(true);
            if (!c.isTlsEnabled()) {
                return plain;
            }
            SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                    .createSocket(plain, c.getHost(), port, true);
            ssl.setSoTimeout(c.getConnectTimeoutMs());
            ssl.startHandshake();
            if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(c.getHost(), ssl.getSession())) {
                ssl.close();
                throw new StreamErrors.ServerUnavailableException(
                        "Sijil TLS tidak sepadan dengan hostname pelayan");
            }
            return ssl;
        } catch (StreamErrors.ServerUnavailableException e) {
            closeQuietly(plain);
            throw e;
        } catch (UnknownHostException e) {
            closeQuietly(plain);
            throw new StreamErrors.ServerUnavailableException("Hostname tidak dapat diselesaikan: " + c.getHost());
        } catch (SocketTimeoutException e) {
            closeQuietly(plain);
            throw new StreamErrors.ServerUnavailableException("Tamat masa sambungan ke pelayan");
        } catch (IOException e) {
            closeQuietly(plain);
            throw new StreamErrors.ServerUnavailableException(
                    "Pelayan tidak dapat dihubungi" + (e.getMessage() != null ? ": " + e.getMessage() : ""));
        }
    }

    /** Baca blok header HTTP sehingga baris kosong atau tamat aliran. */
    public static String readHeaderBlock(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        try {
            while (sb.length() < MAX_HEADER_BYTES) {
                int b = in.read();
                if (b < 0) {
                    break;
                }
                sb.append((char) b);
                if (b == '\n' && sb.length() >= 4 && sb.substring(sb.length() - 4).equals("\r\n\r\n")) {
                    break;
                }
            }
        } catch (SocketTimeoutException e) {
            throw new StreamErrors.ServerUnavailableException("Tamat masa menunggu respons pelayan");
        }
        if (sb.length() == 0) {
            throw new StreamErrors.ServerUnavailableException("Pelayan menutup sambungan tanpa respons");
        }
        return sb.toString();
    }

    /** Baca satu baris (sehingga LF). Mengembalikan null jika aliran ditutup tanpa sebarang byte. */
    public static String readLine(InputStream in) throws IOException {
        StringBuilder sb = new StringBuilder();
        boolean anyByte = false;
        try {
            while (sb.length() < MAX_LINE_BYTES) {
                int b = in.read();
                if (b < 0) {
                    break;
                }
                anyByte = true;
                if (b == '\n') {
                    break;
                }
                sb.append((char) b);
            }
        } catch (SocketTimeoutException e) {
            throw new StreamErrors.ServerUnavailableException("Tamat masa menunggu respons pelayan");
        }
        if (!anyByte) {
            return null;
        }
        return new String(sb.toString().getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8).trim();
    }

    public static void closeQuietly(Socket s) {
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
                // Sudah ditutup.
            }
        }
    }

    /** Buang CR dan LF supaya nilai header tidak boleh menyuntik header lain. */
    public static String headerSafe(String v) {
        return v == null ? "" : v.replace("\r", " ").replace("\n", " ").trim();
    }
}
