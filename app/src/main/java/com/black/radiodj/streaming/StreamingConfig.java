package com.black.radiodj.streaming;

/**
 * Konfigurasi streaming. Password disimpan dalam memori sahaja, tidak dipersist dan tidak dilog.
 * Penyimpanan berterusan password dibuat oleh ServerManager menggunakan Android Keystore.
 */
public final class StreamingConfig {

    public enum Destination { TEST_FILE, SHOUTCAST, ICECAST }

    public static final int SAMPLE_RATE = 44100;
    public static final int[] ALLOWED_BITRATES_KBPS = {64, 96, 128, 192};

    private Destination destination = Destination.TEST_FILE;
    private int sampleRate = SAMPLE_RATE;
    private int channels = 2;
    private int bitrateKbps = 128;
    private String host = "";
    private int port = 8000;
    private String mount = "/live";
    private String username = "source";
    private String password = "";
    private boolean tlsEnabled;
    private int connectTimeoutMs = 5000;
    private boolean reconnectEnabled = true;
    private int reconnectMaxAttempts = 5;
    private int streamId;
    private String stationName = "GEMINIFM";
    private String description = "";
    private String genre = "";
    private String url = "";
    private String serverName = "";
    /** Password admin (pilihan) untuk kemas kini tajuk lagu SHOUTcast v2 melalui Basic auth; bukan password source. */
    private String adminPassword = "";
    /** Port source SHOUTcast yang terbukti berfungsi dalam sesi ini (0 = belum diketahui). */
    private volatile int sourcePortHint;

    public Destination getDestination() { return destination; }
    public void setDestination(Destination d) { destination = d; }

    public int getSampleRate() { return sampleRate; }
    public void setSampleRate(int v) { sampleRate = v; }

    public int getChannels() { return channels; }
    public void setChannels(int v) { channels = v; }

    public int getBitrateKbps() { return bitrateKbps; }
    public int getBitrateBps() { return bitrateKbps * 1000; }
    public void setBitrateKbps(int v) { bitrateKbps = v; }

    public String getHost() { return host; }
    public void setHost(String v) { host = v == null ? "" : v.trim(); }

    public int getPort() { return port; }
    public void setPort(int v) { port = v; }

    public String getMount() { return mount; }
    public void setMount(String v) { mount = v == null ? "" : v.trim(); }

    public String getUsername() { return username; }
    public void setUsername(String v) { username = v == null ? "" : v.trim(); }

    public String getPassword() { return password; }
    public void setPassword(String v) { password = v == null ? "" : v; }

    public boolean isTlsEnabled() { return tlsEnabled; }
    public void setTlsEnabled(boolean v) { tlsEnabled = v; }

    public int getConnectTimeoutMs() { return connectTimeoutMs; }
    public void setConnectTimeoutMs(int v) { connectTimeoutMs = v; }

    public boolean isReconnectEnabled() { return reconnectEnabled; }

    public int getReconnectMaxAttempts() { return reconnectMaxAttempts; }
    public void setReconnectMaxAttempts(int v) { reconnectMaxAttempts = v; }

    public int getStreamId() { return streamId; }
    public void setStreamId(int v) { streamId = v; }

    public String getStationName() { return stationName; }
    public void setStationName(String v) { stationName = v == null ? "" : v.trim(); }

    public String getDescription() { return description; }
    public void setDescription(String v) { description = v == null ? "" : v.trim(); }

    public String getGenre() { return genre; }
    public void setGenre(String v) { genre = v == null ? "" : v.trim(); }

    /**
     * Mod DJ: jika sumber lain (contoh AutoDJ) sedang siaran, putuskannya melalui admin.cgi (SHOUTcast) sebelum
     * menyambung. Memerlukan password admin.
     */
    private boolean takeover;

    public boolean isTakeover() { return takeover; }
    public void setTakeover(boolean v) { takeover = v; }

    public String getAdminPassword() { return adminPassword; }
    public void setAdminPassword(String v) { adminPassword = v == null ? "" : v; }

    public int getSourcePortHint() { return sourcePortHint; }
    public void setSourcePortHint(int p) { sourcePortHint = p; }

    /**
     * Port yang dicuba untuk source SHOUTcast, mengikut keutamaan.
     * - SHOUTcast v2 (streamId > 0, login "password:#sid"): port asas dahulu. Disahkan pada peranti pengguna
     *   (DNAS v2 Listen2MyRadio menerima source ber-stream-ID pada port asas).
     * - SHOUTcast v1 legacy (streamId <= 0, password biasa): port asas + 1 dahulu (PortBase+1).
     * Port yang pernah berjaya dalam sesi ini dicuba paling awal. Port yang satu lagi ialah pilihan kedua.
     */
    public int[] shoutcastSourcePorts() {
        int base = getPort();
        boolean v2 = getStreamId() > 0;
        java.util.LinkedHashSet<Integer> ordered = new java.util.LinkedHashSet<>();
        int hint = sourcePortHint;
        if (hint > 0) {
            ordered.add(hint);
        }
        if (v2) {
            ordered.add(base);
            if (base + 1 <= 65535) {
                ordered.add(base + 1);
            }
        } else {
            if (base + 1 <= 65535) {
                ordered.add(base + 1);
            }
            ordered.add(base);
        }
        int[] out = new int[ordered.size()];
        int k = 0;
        for (int p : ordered) {
            out[k++] = p;
        }
        return out;
    }

    public String getServerName() { return serverName; }
    public void setServerName(String v) { serverName = v == null ? "" : v.trim(); }

    public String getUrl() { return url; }
    public void setUrl(String v) { url = v == null ? "" : v.trim(); }

    /** @return null jika sah, atau mesej ralat dalam Bahasa Melayu. */
    public String validate() {
        if (sampleRate != SAMPLE_RATE) {
            return "Kadar sampel mesti 44100 Hz (Master Output Fasa 3)";
        }
        if (channels != 1 && channels != 2) {
            return "Saluran mesti 1 (mono) atau 2 (stereo)";
        }
        boolean allowed = false;
        for (int b : ALLOWED_BITRATES_KBPS) {
            if (b == bitrateKbps) {
                allowed = true;
            }
        }
        if (!allowed) {
            return "Bitrate tidak disokong. Pilih 64, 96, 128 atau 192 kbps";
        }
        if (connectTimeoutMs < 1000 || connectTimeoutMs > 60000) {
            return "Tamat masa sambungan mesti antara 1 dan 60 saat";
        }
        if (streamId < 0 || streamId > 99) {
            return "Stream ID mesti antara 0 dan 99";
        }
        if (reconnectMaxAttempts < 0 || reconnectMaxAttempts > 20) {
            return "Percubaan semula mesti antara 0 dan 20";
        }
        if (destination == Destination.SHOUTCAST || destination == Destination.ICECAST) {
            if (host.isEmpty()) {
                return "Hostname atau IP pelayan diperlukan";
            }
            if (port < 1 || port > 65535) {
                return "Port mesti antara 1 dan 65535";
            }
            if (!isValidHost(host)) {
                return "Hostname atau IP pelayan tidak sah (huruf, nombor, titik dan sempang sahaja)";
            }
            if (destination == Destination.ICECAST) {
                if (!mount.startsWith("/")) {
                    return "Mount point Icecast mesti bermula dengan /";
                }
                if (!isValidMount(mount)) {
                    return "Mount point tidak sah (huruf, nombor, / . _ - ~ sahaja, maksimum 128 aksara)";
                }
                if (username.isEmpty() || username.indexOf(':') >= 0 || hasControlChars(username)) {
                    return "Username source tidak sah (tidak boleh kosong atau mengandungi ':')";
                }
            }
            if (hasControlChars(password) || hasControlChars(adminPassword)) {
                return "Password mengandungi aksara kawalan yang tidak dibenarkan";
            }
        }
        return null;
    }

    /** Hostname DNS, alamat IPv4 atau literal IPv6. Menolak ruang, '/', '?', '@' dan aksara kawalan. */
    static boolean isValidHost(String h) {
        if (h == null || h.isEmpty() || h.length() > 253) {
            return false;
        }
        if (h.indexOf(':') >= 0) {
            return h.matches("[0-9A-Fa-f:.]+");
        }
        return h.matches("[A-Za-z0-9]([A-Za-z0-9.\\-]*[A-Za-z0-9])?") && !h.contains("..");
    }

    static boolean isValidMount(String m) {
        return m != null && m.length() <= 128 && m.matches("/[A-Za-z0-9/._~\\-]*") && !m.contains("..");
    }

    private static boolean hasControlChars(String v) {
        if (v == null) {
            return false;
        }
        for (int i = 0; i < v.length(); i++) {
            if (Character.isISOControl(v.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** Password tidak pernah dipaparkan. */
    @Override
    public String toString() {
        return "StreamingConfig{destination=" + destination
                + ", host=" + host + ", port=" + port + ", mount=" + mount
                + ", bitrateKbps=" + bitrateKbps + ", channels=" + channels
                + ", password=***}";
    }
}
