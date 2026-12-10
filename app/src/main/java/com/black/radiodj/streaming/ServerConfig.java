package com.black.radiodj.streaming;

import java.util.UUID;

/**
 * Konfigurasi satu pelayan yang disimpan pengguna. Password berada dalam memori semasa digunakan,
 * dan disimpan dalam bentuk tersulit oleh ServerManager.
 */
public final class ServerConfig {

    public enum Type { SHOUTCAST, ICECAST }

    private String id = "";
    private String name = "";
    private Type type = Type.ICECAST;
    private String host = "";
    private int port = 8000;
    private boolean tls;
    private String mount = "/live";
    private int streamId;
    private String username = "source";
    private String password = "";
    private String adminPassword = "";
    private boolean takeover;
    private int bitrateKbps = 128;
    private int channels = 2;
    private String stationName = "GEMINIFM";
    private String description = "";
    private String genre = "";
    private String url = "";

    public static ServerConfig create(String name, Type type) {
        ServerConfig c = new ServerConfig();
        c.id = UUID.randomUUID().toString();
        c.name = name == null ? "" : name.trim();
        c.type = type;
        return c;
    }

    public String getId() { return id; }
    void setId(String v) { id = v == null ? "" : v; }

    public String getName() { return name; }
    public void setName(String v) { name = v == null ? "" : v.trim(); }

    public Type getType() { return type; }
    public void setType(Type v) { type = v; }

    public String getHost() { return host; }
    public void setHost(String v) { host = v == null ? "" : v.trim(); }

    public int getPort() { return port; }
    public void setPort(int v) { port = v; }

    public boolean isTls() { return tls; }
    public void setTls(boolean v) { tls = v; }

    public String getMount() { return mount; }
    public void setMount(String v) { mount = v == null ? "" : v.trim(); }

    public int getStreamId() { return streamId; }
    public void setStreamId(int v) { streamId = v; }

    public String getUsername() { return username; }
    public void setUsername(String v) { username = v == null ? "" : v.trim(); }

    public String getPassword() { return password; }
    public void setPassword(String v) { password = v == null ? "" : v; }
    public String getAdminPassword() { return adminPassword; }
    public void setAdminPassword(String v) { adminPassword = v == null ? "" : v; }

    /** Mod DJ: ambil alih daripada sumber lain (AutoDJ) apabila Start Live. */
    public boolean isTakeover() { return takeover; }
    public void setTakeover(boolean v) { takeover = v; }

    public int getBitrateKbps() { return bitrateKbps; }
    public void setBitrateKbps(int v) { bitrateKbps = v; }

    public int getChannels() { return channels; }
    public void setChannels(int v) { channels = v; }

    public String getStationName() { return stationName; }
    public void setStationName(String v) { stationName = v == null ? "" : v.trim(); }

    public String getDescription() { return description; }
    public void setDescription(String v) { description = v == null ? "" : v.trim(); }

    public String getGenre() { return genre; }
    public void setGenre(String v) { genre = v == null ? "" : v.trim(); }

    public String getUrl() { return url; }
    public void setUrl(String v) { url = v == null ? "" : v.trim(); }

    /** Tukar kepada konfigurasi runtime yang digunakan oleh StreamingEngine. */
    public StreamingConfig toStreamingConfig() {
        StreamingConfig c = new StreamingConfig();
        c.setDestination(type == Type.SHOUTCAST
                ? StreamingConfig.Destination.SHOUTCAST
                : StreamingConfig.Destination.ICECAST);
        c.setHost(host);
        c.setPort(port);
        c.setTlsEnabled(tls);
        c.setMount(mount);
        c.setStreamId(streamId);
        c.setUsername(username);
        c.setPassword(password);
        c.setAdminPassword(adminPassword);
        c.setTakeover(takeover);
        c.setBitrateKbps(bitrateKbps);
        c.setChannels(channels);
        c.setStationName(stationName);
        c.setDescription(description);
        c.setGenre(genre);
        c.setUrl(url);
        c.setServerName(name);
        return c;
    }

    /** @return null jika sah, atau mesej ralat. */
    public String validate() {
        if (name.isEmpty()) {
            return "Nama pelayan diperlukan";
        }
        return toStreamingConfig().validate();
    }

    /** Password tidak pernah dipaparkan. */
    @Override
    public String toString() {
        return "ServerConfig{name=" + name + ", type=" + type + ", host=" + host
                + ", port=" + port + ", password=***}";
    }
}
