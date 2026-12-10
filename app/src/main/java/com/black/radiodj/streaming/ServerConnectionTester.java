package com.black.radiodj.streaming;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

/**
 * Ujian sambungan berperingkat. Panggil dari thread latar, bukan UI thread.
 *
 * testReachability: hanya DNS, TCP dan TLS. TIDAK menghantar source handshake.
 * testSourceHandshake: membuat source login sebenar lalu menutupnya tanpa menghantar audio.
 *   Hanya dijalankan jika pengguna mengesahkan. Jika mount sedang digunakan, pelayan menolak
 *   dan siaran sedia ada tidak terjejas. Jika mount kosong, mount itu dipegang sebentar.
 */
public final class ServerConnectionTester {

    public static final class Step {
        public final String name;
        public final boolean ok;
        /** false = langkah tidak dijalankan (paparkan "BELUM DIUJI", bukan "GAGAL"). */
        public final boolean tested;
        public final String detail;

        Step(String name, boolean ok, String detail) {
            this(name, ok, true, detail);
        }

        Step(String name, boolean ok, boolean tested, String detail) {
            this.name = name;
            this.ok = ok;
            this.tested = tested;
            this.detail = detail;
        }
    }

    public static final class Result {
        public final List<Step> steps = new ArrayList<>();

        void add(String name, boolean ok, String detail) {
            steps.add(new Step(name, ok, detail));
        }

        void addNotTested(String name, String detail) {
            steps.add(new Step(name, false, false, detail));
        }
    }

    private ServerConnectionTester() {
    }

    public static Result testReachability(StreamingConfig c) {
        Result r = new Result();
        String error = c.validate();
        if (error != null) {
            r.add("Konfigurasi", false, error);
            return r;
        }
        try {
            InetAddress address = InetAddress.getByName(c.getHost());
            r.add("Hostname (DNS)", true, "Diselesaikan ke " + address.getHostAddress());
        } catch (IOException e) {
            r.add("Hostname (DNS)", false, "Hostname tidak dapat diselesaikan");
            return r;
        }
        Socket s = null;
        try {
            s = NetworkSockets.connect(c);
            String detail = c.isTlsEnabled() ? "TCP dan TLS berjaya" : "TCP berjaya";
            r.add(c.isTlsEnabled() ? "TCP + TLS" : "TCP", true, detail);
        } catch (IOException e) {
            String hint = c.isTlsEnabled()
                    ? " (pelayan mungkin tidak menyokong TLS pada port ini; cuba matikan TLS)" : "";
            r.add("TCP" + (c.isTlsEnabled() ? " + TLS" : ""), false, e.getMessage() + hint);
            return r;
        } finally {
            NetworkSockets.closeQuietly(s);
        }
        if (c.getDestination() == StreamingConfig.Destination.SHOUTCAST && c.getStreamId() <= 0) {
            // SHOUTcast v1 legacy: source menggunakan port asas + 1 (PortBase+1). v2 (stream ID > 0) menggunakan port asas.
            int srcPort = c.getPort() + 1;
            Socket sp = null;
            try {
                sp = NetworkSockets.connect(c, srcPort);
                r.add("Port source SHOUTcast (" + srcPort + ")", true, "TCP berjaya");
            } catch (IOException e) {
                r.add("Port source SHOUTcast (" + srcPort + ")", false,
                        e.getMessage() + ". Aplikasi akan cuba juga port " + c.getPort() + ".");
            } finally {
                NetworkSockets.closeQuietly(sp);
            }
        }
        r.addNotTested("Pengesahan dan source handshake",
                "Belum diuji. Gunakan Test Source untuk menguji pengesahan sebenar.");
        return r;
    }

    /** Hanya dijalankan jika userConfirmed true. */
    public static Result testSourceHandshake(StreamingConfig c, boolean userConfirmed) {
        Result r = new Result();
        if (!userConfirmed) {
            r.add("Test Source", false, "Pengguna belum mengesahkan ujian source");
            return r;
        }
        String error = c.validate();
        if (error != null) {
            r.add("Konfigurasi", false, error);
            return r;
        }
        StreamingTransport t = c.getDestination() == StreamingConfig.Destination.SHOUTCAST
                ? new ShoutcastTransport()
                : new IcecastTransport();
        try {
            t.open(c);
            r.add("Source handshake", true, "Pelayan menerima source. Sambungan ditutup semula.");
        } catch (IOException e) {
            r.add("Source handshake", false, e.getMessage());
        } finally {
            t.close();
        }
        return r;
    }
}
