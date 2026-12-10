package com.black.radiodj.streaming;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.black.radiodj.audio.AudioBuffer;
import com.black.radiodj.audio.AudioEncoder;
import com.black.radiodj.audio.AudioMixerEngine;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Enjin streaming: Master PCM -> AudioBuffer -> AudioEncoder (AAC-LC/ADTS) -> StreamingBuffer
 * -> StreamingTransport. Semua operasi rangkaian dan encoding berjalan pada executor dan thread
 * khusus, bukan pada thread UI. Status LIVE hanya ditetapkan selepas paket audio pertama berjaya
 * ditulis ke transport rangkaian (pengesahan setakat soket; pelayan tidak menghantar ACK audio).
 *
 * Fasa 6:
 * - "generation" membatalkan sambungan yang sedang dibuka apabila STOP/DISCONNECT/RECONNECT dipanggil,
 *   dan menghalang thread penghantar lama mengganggu sesi baharu.
 * - Transport ditutup SEBELUM menunggu thread penghantar supaya tulis yang tersekat dibebaskan.
 * - Watchdog menutup transport jika satu operasi tulis tersekat lebih lama daripada WRITE_STALL_MS.
 * - Metadata dihantar pada executor berasingan supaya tidak menyekat arahan stop.
 */
public final class StreamingEngine {

    public interface Listener {
        /** Dipanggil pada thread utama. */
        void onStreamingChanged();
    }

    /** ~6 saat paket AAC pada 128 kbps (satu frame ~23 ms). */
    private static final int PACKET_CAPACITY = 256;
    private static final long POLL_MS = 200L;
    private static final long MAX_TEST_BYTES = 20L * 1024L * 1024L;
    private static final long JOIN_TIMEOUT_MS = 2000L;
    private static final long WRITE_STALL_MS = 10_000L;
    private static final long BITRATE_WINDOW_MS = 5000L;
    private static final long STATS_FIRST_DELAY_S = 3L;
    private static final long STATS_INTERVAL_S = 15L;
    private static final int STATS_FAILURES_BEFORE_UNKNOWN = 3;

    private static final class CancelledException extends IOException {
        CancelledException() {
            super("Dibatalkan");
        }
    }

    private final Context appContext;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService metadataExecutor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final MetadataManager metadata = new MetadataManager();
    private final AudioBuffer pcmTap =
            new AudioBuffer(AudioMixerEngine.SAMPLE_RATE * AudioMixerEngine.CHANNELS);
    private final BitrateMeter bitrateMeter = new BitrateMeter(BITRATE_WINDOW_MS);
    private final Object transportLock = new Object();
    private final AtomicInteger generation = new AtomicInteger();

    private final AtomicLong bytesSent = new AtomicLong();
    private final AtomicLong packetsSent = new AtomicLong();
    private final AtomicLong encodedPackets = new AtomicLong();
    private final AtomicInteger reconnects = new AtomicInteger();

    private volatile StreamingConfig config = new StreamingConfig();
    private volatile StreamingStatus status = StreamingStatus.OFFLINE;
    private volatile String message = "Belum dimulakan";
    private volatile boolean sessionActive;
    private volatile boolean starting;
    private volatile int sessionGen;
    private volatile StreamingBuffer packets;
    private volatile StreamingTransport transport;
    private volatile AudioMixerEngine mixer;
    private volatile AudioMixerEngine lastMixer;
    private volatile AudioEncoder encoder;
    private volatile Thread sender;
    private volatile ScheduledExecutorService watchdog;
    private volatile ScheduledExecutorService statsPoller;
    /** Bilangan pendengar daripada statistik pelayan; -1 jika tidak diketahui. */
    private volatile int listenerCount = -1;
    private int statsFailures;
    private volatile boolean liveConfirmed;
    private volatile long liveStartedAtMs;
    private volatile long writeStartedNs;
    private volatile String reconnectFailure;
    /** Minta percubaan reconnect serta-merta (rangkaian pulih) tanpa menunggu backoff. */
    private volatile boolean retryNow;
    /** Kegagalan terakhir boleh disambung semula secara automatik apabila rangkaian pulih (bukan ralat pengesahan). */
    private volatile boolean autoResume;
    private volatile boolean lastFailureRetryable = true;
    /** true semasa AutoDJ aktif: apabila terputus, mengalah kepada sumber lain (DJ) dan bukan merebut semula. */
    private volatile java.util.function.BooleanSupplier yieldPolicy;

    public StreamingEngine(Context context) {
        this.appContext = context.getApplicationContext();
        metadata.addListener(snapshot -> pushMetadata(snapshot.title, snapshot.artist));
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Tetapkan dasar mengalah AutoDJ. Dipanggil sekali oleh servis. */
    public void setYieldPolicy(java.util.function.BooleanSupplier policy) {
        yieldPolicy = policy;
    }

    /** Putuskan sumber lain (mod DJ) jika diaktifkan pada profil. Dipanggil pada thread executor/penghantar. */
    private void takeOverIfNeeded(int gen) throws IOException {
        SourceTakeover.takeOver(config, ms -> sleepWhileCurrentOrConnecting(ms, gen),
                () -> setStatus(StreamingStatus.CONNECTING, "Sumber lain sedang siaran. Mengambil alih..."));
    }

    /** Tidur tetapi hormati pembatalan (STOP) semasa menyambung, bukan hanya semasa sesi aktif. */
    private boolean sleepWhileCurrentOrConnecting(long ms, int gen) {
        long end = System.nanoTime() + ms * 1_000_000L;
        while (gen == generation.get()) {
            long left = (end - System.nanoTime()) / 1_000_000L;
            if (left <= 0L) {
                return true;
            }
            try {
                Thread.sleep(Math.min(left, 200L));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return gen == generation.get();
            }
        }
        return false;
    }

    public MetadataManager getMetadata() {
        return metadata;
    }

    public StreamingStatus getStatus() {
        return status;
    }

    public String getMessage() {
        return message;
    }

    /** true jika sesi encoder/penghantar sedang berjalan (termasuk semasa reconnect). */
    public boolean isActive() {
        return sessionActive;
    }

    /** true semasa menyambung atau sesi berjalan. UI dan servis menggunakan ini untuk STOP/foreground. */
    public boolean isBusy() {
        return sessionActive || starting;
    }

    /** true jika sesi terakhir boleh disambung semula (mixer masih wujud). */
    public boolean canReconnect() {
        return lastMixer != null;
    }

    /** Masa mula LIVE (jam dinding) berdasarkan paket pertama berjaya dihantar; 0 jika belum LIVE. */
    /** Kadar upload sebenar (kbps) dalam tetingkap 5 saat. 0 jika tiada penghantaran. */
    public double getUploadKbps() {
        return bitrateMeter.kbps(nowMs());
    }

    /** @return null jika sah. Tidak boleh ditukar semasa sesi aktif. */
    public String setConfig(StreamingConfig newConfig) {
        if (newConfig == null) {
            return "Konfigurasi tidak boleh kosong";
        }
        if (isBusy()) {
            return "Hentikan strim sebelum menukar tetapan";
        }
        String error = newConfig.validate();
        if (error == null) {
            config = newConfig;
        }
        return error;
    }

    public StreamingStatistics getStatistics() {
        StreamingBuffer b = packets;
        return new StreamingStatistics(
                b == null ? PACKET_CAPACITY : b.getCapacity(),
                b == null ? 0 : b.size(),
                b == null ? 0L : b.getDroppedPackets(),
                b == null ? 0L : b.getUnderruns(),
                encodedPackets.get(),
                packetsSent.get(),
                bytesSent.get(),
                reconnects.get(),
                pcmTap.getDroppedSamples());
    }

    /** Gambaran keadaan semasa untuk dashboard dan notifikasi. Semua nilai daripada enjin sebenar. */
    public LiveSnapshot snapshot() {
        StreamingConfig c = config;
        StreamingBuffer b = packets;
        long started = liveStartedAtMs;
        boolean network = c.getDestination() != StreamingConfig.Destination.TEST_FILE;
        return new LiveSnapshot(status, message,
                network ? c.getStationName() : "",
                network ? c.getServerName() : "",
                isBusy(), canReconnect(),
                getUploadKbps(), c.getBitrateKbps(),
                started > 0L ? System.currentTimeMillis() - started : 0L,
                bytesSent.get(),
                b == null ? 0L : b.getDroppedPackets(),
                reconnects.get(),
                listenerCount);
    }

    /** Sambung ke destinasi sahaja. Tiada encoding dimulakan. */
    public void connect() {
        final int gen = generation.get();
        submit(() -> doConnect(gen));
    }

    /** Mula encoding dan penghantaran dari Master PCM mixer. Mixer mesti berjalan. */
    public void startStreaming(AudioMixerEngine mixerEngine) {
        final int gen = generation.get();
        submit(() -> doStart(mixerEngine, gen, false));
    }

    /** Dipanggil apabila pengguna menghentikan siaran dengan sengaja (stopStreaming/disconnect). */
    private volatile Runnable userStopHook;

    public void setUserStopHook(Runnable hook) {
        userStopHook = hook;
    }

    private void notifyUserStop() {
        Runnable h = userStopHook;
        if (h != null) {
            h.run();
        }
    }

    /** Hentikan sesi. Membatalkan sambungan yang sedang dibuka. Selamat dipanggil dari mana-mana thread. */
    public void stopStreaming() {
        notifyUserStop();
        generation.incrementAndGet();
        submit(this::doStop);
    }

    /** Hentikan sesi (jika ada) dan tutup sambungan ke destinasi. Tiada reconnect automatik. */
    public void disconnect() {
        notifyUserStop();
        generation.incrementAndGet();
        submit(this::doDisconnect);
    }

    /** Sambung semula secara manual menggunakan mixer sesi terakhir. */
    public void reconnect() {
        submit(this::doReconnect);
    }

    /**
     * Rangkaian hilang semasa siaran: tutup sambungan serta-merta supaya laluan reconnect bermula sekarang,
     * bukan menunggu tulis soket gagal atau watchdog 10 saat. Selamat dipanggil dari mana-mana thread.
     */
    public void onNetworkLost() {
        if (sessionActive) {
            closeTransport();
        }
    }

    /**
     * Rangkaian utama bertukar (contoh Wi-Fi ke data mudah alih): sambungan lama terikat pada rangkaian lama,
     * jadi ditutup dan reconnect dicuba segera pada rangkaian baharu.
     */
    public void onNetworkChanged() {
        if (sessionActive) {
            retryNow = true;
            closeTransport();
        }
    }

    /**
     * Rangkaian tersedia: jika sedang RECONNECTING, percubaan seterusnya dibuat serta-merta; jika siaran sudah ERROR
     * kerana sambungan terputus (bukan ralat pengesahan) dan pengguna tidak menghentikannya, sambung semula automatik.
     */
    public void onNetworkAvailable() {
        if (status == StreamingStatus.RECONNECTING && sessionActive) {
            retryNow = true;
            return;
        }
        if (status == StreamingStatus.ERROR && autoResume && lastMixer != null && !isBusy()) {
            submit(() -> {
                if (status == StreamingStatus.ERROR && autoResume && !isBusy()) {
                    doReconnect();
                }
            });
        }
    }

    /** Hentikan dan tutup semua sumber. Engine tidak boleh digunakan selepas ini. */
    public void release() {
        generation.incrementAndGet();
        stopSessionResources();
        executor.shutdownNow();
        metadataExecutor.shutdownNow();
        listeners.clear();
    }

    // ---------- Operasi pada thread executor ----------

    private void submit(Runnable r) {
        if (!executor.isShutdown()) {
            try {
                executor.execute(r);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Engine sudah ditutup.
            }
        }
    }

    private void doConnect(int gen) {
        if (gen != generation.get() || isBusy()) {
            return;
        }
        String error = config.validate();
        if (error != null) {
            setStatus(StreamingStatus.ERROR, error);
            return;
        }
        setStatus(StreamingStatus.CONNECTING, "Menyambung ke destinasi...");
        try {
            openTransport(gen, false);
            setStatus(StreamingStatus.OFFLINE, "Destinasi disambung. Belum strim.");
        } catch (CancelledException e) {
            setStatus(StreamingStatus.OFFLINE, "Sambungan dibatalkan");
        } catch (IOException e) {
            closeTransport();
            setStatus(StreamingStatus.ERROR, messageOf(e));
        }
    }

    private void doStart(AudioMixerEngine mixerEngine, int gen, boolean keepCounters) {
        if (gen != generation.get()) {
            return; // dibatalkan oleh STOP/DISCONNECT sebelum sempat bermula
        }
        if (sessionActive || starting) {
            return; // Pencegahan dua sesi LIVE serentak: sesi kedua diabaikan.
        }
        starting = true;
        try {
            startSession(mixerEngine, gen, keepCounters);
        } finally {
            starting = false;
        }
    }

    private void startSession(AudioMixerEngine mixerEngine, int gen, boolean keepCounters) {
        if (mixerEngine == null || !mixerEngine.isRunning()) {
            failStart(StreamingStatus.ERROR, "Audio mixer belum berjalan. Mula Audio Engine dahulu.");
            return;
        }
        String error = config.validate();
        if (error != null) {
            failStart(StreamingStatus.ERROR, error);
            return;
        }
        setStatus(StreamingStatus.CONNECTING, "Menyambung ke pelayan...");
        try {
            if (transport == null) {
                takeOverIfNeeded(gen);
                openTransport(gen, true);
            }
        } catch (CancelledException e) {
            closeTransport();
            failStart(StreamingStatus.OFFLINE, "Sambungan dibatalkan");
            return;
        } catch (IOException e) {
            closeTransport();
            failStart(StreamingStatus.ERROR, messageOf(e));
            return;
        }
        if (gen != generation.get()) {
            closeTransport();
            failStart(StreamingStatus.OFFLINE, "Sambungan dibatalkan");
            return;
        }

        if (!keepCounters) {
            resetCounters();
        }
        bitrateMeter.reset();
        reconnectFailure = null;
        lastFailureRetryable = true;
        autoResume = false;
        retryNow = false;
        StreamingBuffer buffer = new StreamingBuffer(PACKET_CAPACITY);
        packets = buffer;
        pcmTap.reopen();
        pcmTap.clear();

        AudioEncoder enc = new AudioEncoder(config.getSampleRate(), config.getChannels(),
                config.getBitrateBps(), pcmTap, new AudioEncoder.Output() {
                    @Override
                    public void onEncodedPacket(byte[] packet) {
                        if (sessionActive) {
                            encodedPackets.incrementAndGet();
                            buffer.offer(packet);
                        }
                    }

                    @Override
                    public void onEncoderError(String msg) {
                        autoResume = false;
                        submit(() -> failSession(gen, msg));
                    }
                });
        String encError = enc.start();
        if (encError != null) {
            closeTransport();
            failStart(StreamingStatus.ERROR, encError);
            return;
        }
        encoder = enc;
        mixer = mixerEngine;
        lastMixer = mixerEngine;
        sessionGen = gen;
        sessionActive = true;
        mixerEngine.setOutputTap(pcmTap);

        liveConfirmed = false;
        StreamingTransport current = transport;
        boolean isNet = current != null && current.isNetwork();
        setStatus(isNet ? StreamingStatus.SOURCE_CONNECTED : StreamingStatus.TEST_FILE,
                isNet ? "Source diterima. Menunggu audio pertama..." : "Menulis ke fail ujian (bukan siaran)");
        startWatchdog(gen);
        startStatsPoller(gen);
        Thread t = new Thread(() -> senderLoop(gen, buffer), "dj-stream-sender");
        sender = t;
        t.start();
    }

    private void failStart(StreamingStatus s, String msg) {
        liveStartedAtMs = 0L;
        setStatus(s, msg);
    }

    private void doStop() {
        stopSessionResources();
        setStatus(StreamingStatus.OFFLINE, "Strim dihentikan");
    }

    private void doDisconnect() {
        boolean wasBusy = isBusy();
        stopSessionResources();
        closeTransport();
        setStatus(StreamingStatus.OFFLINE,
                wasBusy ? "Sambungan diputuskan. Siaran dihentikan." : "Destinasi diputuskan");
    }

    private void doReconnect() {
        AudioMixerEngine m = lastMixer;
        if (m == null) {
            setStatus(StreamingStatus.ERROR, "Tiada sesi untuk disambung semula");
            return;
        }
        autoResume = false;
        long carry = status == StreamingStatus.OFFLINE || status == StreamingStatus.ERROR
                ? 0L : liveStartedAtMs;
        stopSessionResources();
        int gen = generation.incrementAndGet();
        reconnects.incrementAndGet();
        liveStartedAtMs = carry;
        doStart(m, gen, true);
    }

    /** Dipanggil pada executor apabila sesi gagal. Hanya sesi semasa yang boleh digagalkan. */
    private void failSession(int gen, String msg) {
        if (!sessionActive || gen != sessionGen) {
            return;
        }
        stopSessionResources();
        setStatus(StreamingStatus.ERROR, msg);
    }

    /** Tutup semua sumber sesi. Boleh dipanggil berulang kali dan dari thread mana-mana. */
    private void stopSessionResources() {
        sessionActive = false;
        stopWatchdog();
        stopStatsPoller();
        // Tutup transport dahulu: membebaskan thread penghantar yang tersekat pada tulis soket.
        closeTransport();
        Thread s = sender;
        if (s != null && s != Thread.currentThread()) {
            s.interrupt(); // bangunkan backoff reconnect
        }
        AudioMixerEngine m = mixer;
        if (m != null) {
            m.setOutputTap(null);
        }
        mixer = null;
        AudioEncoder enc = encoder;
        if (enc != null) {
            enc.stop();
            encoder = null;
        }
        StreamingBuffer b = packets;
        if (b != null) {
            b.close();
        }
        joinSender();
        pcmTap.clear();
        liveStartedAtMs = 0L;
        liveConfirmed = false;
        bitrateMeter.reset();
    }

    // ---------- Thread penghantar ----------

    private boolean current(int gen) {
        return sessionActive && gen == sessionGen;
    }

    private void senderLoop(int gen, StreamingBuffer buffer) {
        while (current(gen)) {
            byte[] packet = buffer.poll(POLL_MS);
            if (packet == null) {
                continue;
            }
            if (!current(gen)) {
                break;
            }
            try {
                StreamingTransport tt = transport;
                if (tt == null) {
                    throw new IOException("Tiada sambungan ke pelayan");
                }
                writeStartedNs = System.nanoTime();
                tt.write(packet, 0, packet.length);
                writeStartedNs = 0L;
                long total = bytesSent.addAndGet(packet.length);
                packetsSent.incrementAndGet();
                bitrateMeter.record(nowMs(), total);
                if (!liveConfirmed) {
                    liveConfirmed = true;
                    if (tt.isNetwork()) {
                        if (liveStartedAtMs == 0L) {
                            liveStartedAtMs = System.currentTimeMillis();
                        }
                        setStatus(StreamingStatus.LIVE, "Strim aktif. Audio dihantar ke pelayan.");
                        MetadataManager.Snapshot snap = metadata.snapshot();
                        pushMetadata(snap.title, snap.artist);
                    }
                }
            } catch (IOException e) {
                writeStartedNs = 0L;
                if (!current(gen)) {
                    break;
                }
                if (config.isReconnectEnabled() && reconnectLoop(gen, buffer)) {
                    continue;
                }
                String msg = reconnectFailure != null
                        ? reconnectFailure : "Sambungan terputus: " + messageOf(e);
                // Hanya sambung semula automatik apabila rangkaian pulih jika reconnect dibenarkan dan kegagalan
                // bukan ralat pengesahan.
                autoResume = config.isReconnectEnabled() && lastFailureRetryable;
                submit(() -> failSession(gen, msg));
                break;
            }
        }
    }

    /** Dipanggil dari thread penghantar. Mengembalikan true jika berjaya disambung semula. */
    private boolean reconnectLoop(int gen, StreamingBuffer buffer) {
        reconnectFailure = null;
        lastFailureRetryable = true;
        int max = config.getReconnectMaxAttempts();
        setStatus(StreamingStatus.RECONNECTING, "Sambungan terputus. Cuba semula (maks " + max + ")...");
        String last = "ralat tidak diketahui";
        for (int attempt = 1; ReconnectPolicy.canRetry(attempt, max) && current(gen); attempt++) {
            // AutoDJ: jika sumber lain (DJ) sedang siaran, mengalah dan tunggu sehingga stream kosong. Menunggu ini
            // tidak dikira sebagai percubaan sambung semula.
            if (!SourceTakeover.waitUntilFree(config, yieldPolicy, ms -> sleepWhileCurrent(ms, gen),
                    () -> setStatus(StreamingStatus.RECONNECTING,
                            "AutoDJ mengalah: DJ sedang siaran. Menunggu stream kosong..."))) {
                return false;
            }
            long delay = ReconnectPolicy.delayMs(attempt);
            setStatus(StreamingStatus.RECONNECTING,
                    "Percubaan " + attempt + "/" + max + " dalam " + (delay / 1000L) + " saat...");
            if (!sleepWhileCurrent(delay, gen)) {
                return false;
            }
            try {
                closeTransport();
                takeOverIfNeeded(gen); // mod DJ: jika AutoDJ sempat merebut semasa DJ terputus, ambil alih semula
                openTransport(gen, false);
                if (!current(gen)) {
                    closeTransport();
                    return false;
                }
                reconnects.incrementAndGet();
                liveConfirmed = false;
                // Audio lama semasa terputus dibuang supaya siaran bersambung dengan audio semasa.
                buffer.clear();
                bitrateMeter.reset();
                StreamingTransport t = transport;
                setStatus(t != null && t.isNetwork() ? StreamingStatus.SOURCE_CONNECTED : StreamingStatus.TEST_FILE,
                        "Disambung semula (percubaan " + attempt + "). Menunggu audio...");
                return true;
            } catch (CancelledException e) {
                return false;
            } catch (IOException e) {
                last = messageOf(e);
                if (!ReconnectPolicy.isRetryable(e)) {
                    reconnectFailure = "Sambung semula dihentikan: " + last;
                    lastFailureRetryable = false;
                    return false;
                }
                setStatus(StreamingStatus.RECONNECTING, "Percubaan " + attempt + " gagal: " + last);
            }
        }
        if (current(gen)) {
            reconnectFailure = "Sambung semula gagal selepas " + max + " percubaan: " + last;
        }
        return false;
    }

    // ---------- Pembantu ----------

    private void openTransport(int gen, boolean reportStages) throws IOException {
        closeTransport();
        StreamingConfig c = config;
        StreamingTransport t = createTransport(c);
        if (reportStages) {
            t.setStageListener(() -> {
                if (gen == generation.get()) {
                    setStatus(StreamingStatus.AUTHENTICATING, "Mengesahkan source...");
                }
            });
        }
        try {
            t.open(c);
        } catch (IOException e) {
            t.close();
            if (gen != generation.get()) {
                throw new CancelledException();
            }
            throw e;
        }
        synchronized (transportLock) {
            if (gen != generation.get()) {
                t.close();
                throw new CancelledException();
            }
            transport = t;
        }
    }

    private void closeTransport() {
        StreamingTransport t;
        synchronized (transportLock) {
            t = transport;
            transport = null;
        }
        if (t != null) {
            t.close();
        }
    }

    private StreamingTransport createTransport(StreamingConfig c) {
        switch (c.getDestination()) {
            case SHOUTCAST:
                return new ShoutcastTransport();
            case ICECAST:
                return new IcecastTransport();
            default:
                File file = new File(appContext.getFilesDir(),
                        "stream_test_" + System.currentTimeMillis() + ".aac");
                return new FileTestTransport(file, MAX_TEST_BYTES);
        }
    }

    /** Menutup transport jika satu tulis tersekat (rangkaian hilang tanpa RST). Tulis kemudian melempar IOException. */
    private void startWatchdog(int gen) {
        stopWatchdog();
        ScheduledExecutorService w = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dj-stream-watchdog");
            t.setDaemon(true);
            return t;
        });
        w.scheduleWithFixedDelay(() -> {
            long started = writeStartedNs;
            if (current(gen) && started != 0L
                    && (System.nanoTime() - started) / 1_000_000L > WRITE_STALL_MS) {
                closeTransport();
            }
        }, 1, 1, TimeUnit.SECONDS);
        watchdog = w;
    }

    /** Ambil bilangan pendengar daripada statistik awam pelayan semasa siaran LIVE. Kegagalan tidak menjejaskan siaran. */
    private void startStatsPoller(int gen) {
        stopStatsPoller();
        final StreamingConfig c = config;
        if (ListenerStats.endpoints(c).isEmpty()) {
            return;
        }
        ScheduledExecutorService p = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "dj-listener-stats");
            t.setDaemon(true);
            return t;
        });
        p.scheduleWithFixedDelay(() -> pollListeners(gen, c), STATS_FIRST_DELAY_S, STATS_INTERVAL_S,
                TimeUnit.SECONDS);
        statsPoller = p;
    }

    private void pollListeners(int gen, StreamingConfig c) {
        if (!current(gen) || !liveConfirmed) {
            return;
        }
        try {
            ListenerStats.Stats st = ListenerStats.fetch(c);
            statsFailures = 0;
            if (st.current != listenerCount) {
                listenerCount = st.current;
                notifyChanged();
            }
        } catch (IOException | RuntimeException e) {
            if (++statsFailures >= STATS_FAILURES_BEFORE_UNKNOWN && listenerCount != -1) {
                listenerCount = -1;
                notifyChanged();
            }
        }
    }

    private void stopStatsPoller() {
        ScheduledExecutorService p = statsPoller;
        statsPoller = null;
        if (p != null) {
            p.shutdownNow();
        }
        listenerCount = -1;
        statsFailures = 0;
    }

    private void stopWatchdog() {
        ScheduledExecutorService w = watchdog;
        watchdog = null;
        if (w != null) {
            w.shutdownNow();
        }
        writeStartedNs = 0L;
    }

    private void joinSender() {
        Thread t = sender;
        sender = null;
        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(JOIN_TIMEOUT_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** Hantar metadata pada executor berasingan. Kegagalan tidak menjejaskan audio. */
    private void pushMetadata(String title, String artist) {
        if (metadataExecutor.isShutdown()) {
            return;
        }
        try {
            metadataExecutor.execute(() -> {
                StreamingTransport t = transport;
                if (sessionActive && t != null && title != null && !title.isEmpty()) {
                    try {
                        t.updateMetadata(title, artist);
                    } catch (RuntimeException ignored) {
                        // Metadata best-effort.
                    }
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // Engine sudah ditutup.
        }
    }

    private void resetCounters() {
        bytesSent.set(0L);
        packetsSent.set(0L);
        encodedPackets.set(0L);
        reconnects.set(0);
    }

    private void setStatus(StreamingStatus s, String msg) {
        status = s;
        message = msg;
        if (s == StreamingStatus.OFFLINE || s == StreamingStatus.ERROR) {
            liveStartedAtMs = 0L;
        }
        notifyChanged();
    }

    private void notifyChanged() {
        main.post(() -> {
            for (Listener l : listeners) {
                l.onStreamingChanged();
            }
        });
    }

    private static long nowMs() {
        return System.nanoTime() / 1_000_000L;
    }

    private static String messageOf(Exception e) {
        return e.getMessage() != null ? e.getMessage() : "ralat tidak diketahui";
    }

    /** Tidur sehingga habis tempoh atau sesi tidak lagi semasa. @return false jika sesi dibatalkan. */
    private boolean sleepWhileCurrent(long ms, int gen) {
        long end = System.nanoTime() + ms * 1_000_000L;
        while (current(gen)) {
            if (retryNow) {
                retryNow = false;
                return true; // rangkaian pulih atau bertukar: cuba sekarang
            }
            long left = (end - System.nanoTime()) / 1_000_000L;
            if (left <= 0L) {
                return true;
            }
            try {
                Thread.sleep(Math.min(left, 200L));
            } catch (InterruptedException e) {
                // Stop meminta penghentian; semak current() pada pusingan seterusnya.
                if (!current(gen)) {
                    return false;
                }
            }
        }
        return false;
    }
}
