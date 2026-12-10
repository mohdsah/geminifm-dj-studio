package com.black.radiodj.audio;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjPlanner;
import com.black.radiodj.music.AutoDjRequestQueue;
import com.black.radiodj.music.AutoDjRunState;
import com.black.radiodj.music.AutoDjSource;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.utils.PermissionHelper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pengawal mixer yang dimiliki oleh PlayerService supaya audio kekal berjalan apabila UI ditutup.
 * Semua panggilan dibuat pada thread utama. Callback dari thread decoder dipindahkan ke thread utama.
 */
public final class AudioMixerController implements MusicPlayerManager.BroadcastDelegate {

    public interface Listener {
        void onMixerChanged();
        void onMixerMessage(String message);
    }

    /** 2 saat audio stereo 44.1 kHz. */
    private static final int MUSIC_BUFFER_SAMPLES =
            AudioMixerEngine.SAMPLE_RATE * AudioMixerEngine.CHANNELS * 2;
    /** Sekitar 93 ms mikrofon mono untuk latency rendah. */
    /** Cukup besar supaya MicFeed (bukan pemotongan penimbal) mengawal kelewatan mikrofon. */
    private static final int MIC_BUFFER_SAMPLES = 8192;

    private final Context appContext;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioMixerEngine engine = new AudioMixerEngine();
    private final MicrophoneEngine mic = new MicrophoneEngine();
    private final AudioBuffer musicBuffer = new AudioBuffer(MUSIC_BUFFER_SAMPLES);
    private final AudioBuffer micBuffer = new AudioBuffer(MIC_BUFFER_SAMPLES);
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final List<AudioTrack> musicQueue = new ArrayList<>();
    private final AudioManager audioManager;
    private final MusicPlayerManager player;

    private AudioFocusRequest focusRequest;
    private PcmMusicSource music;
    private int musicIndex = -1;
    private boolean musicPlaying;
    private boolean trackLoaded;
    /** Ulang seluruh giliran apabila lagu terakhir tamat (siaran radio berterusan). */
    private boolean repeatAll = true;
    private boolean pausedByFocus;
    private int consecutiveErrors;
    /** Sesi AutoDJ: bukan null semasa AutoDJ aktif. Giliran dijana semula apabila habis (siaran 24 jam). */
    private volatile AutoDjSource autoSource;
    private AutoDjPlanner.Options autoOptions;
    /** Lagu yang gagal dimainkan dalam sesi ini; tidak dimasukkan dalam plan seterusnya. */
    private final Set<String> autoBad = new HashSet<>();
    private final Random autoRandom = new Random();
    /** true semasa AutoDJ sendiri menggantikan giliran (supaya tidak dianggap pertukaran manual). */
    private boolean replanning;
    private static final int AUTO_MAX_CONSECUTIVE_ERRORS = 10;
    /** Bilangan maksimum request pendengar yang menunggu giliran serentak. */
    public static final int MAX_PENDING_REQUESTS = 5;
    /**
     * Request pendengar untuk AutoDJ. Berasingan daripada pelan AutoDJ: apabila lagu tamat, request
     * dimainkan dahulu (FIFO) dan pelan diteruskan selepas itu. Hanya diakses pada thread utama.
     */
    private final AutoDjRequestQueue requests = new AutoDjRequestQueue(MAX_PENDING_REQUESTS);
    /** Crossfade AutoDJ dalam ms (0 = mati). Berkuat kuasa pada lagu seterusnya yang dimulakan. */
    private int autoCrossfadeMs;
    /** Sedang dilepaskan (servis dimusnahkan): niat AutoDJ yang disimpan dikekalkan untuk sambung semula. */
    private boolean releasing;
    private final PcmMusicSource.CrossfadeHost crossfadeHost = new PcmMusicSource.CrossfadeHost() {
        @Override
        public Uri peekNext() {
            if (autoSource == null || !musicPlaying || replanning) {
                return null;
            }
            AudioTrack req = requests.peek(autoBad);
            if (req != null) {
                return Uri.parse(req.uri); // request pendengar didahulukan
            }
            int i = nextAutoIndex();
            return i < 0 ? null : Uri.parse(musicQueue.get(i).uri);
        }

        @Override
        public boolean commitAdvance(Uri expected) {
            if (autoSource == null || !musicPlaying) {
                return false;
            }
            AudioTrack req = requests.peek(autoBad);
            if (req != null) {
                if (!req.uri.equals(expected.toString())) {
                    return false;
                }
                requests.poll(autoBad);
                insertAfterCurrent(req);
                musicIndex = musicIndex + 1;
                consecutiveErrors = 0;
                notifyChanged();
                return true;
            }
            int i = nextAutoIndex();
            if (i < 0 || !musicQueue.get(i).uri.equals(expected.toString())) {
                return false;
            }
            musicIndex = i;
            consecutiveErrors = 0;
            notifyChanged();
            return true;
        }
    };
    /** Semasa siaran sibuk, kehilangan fokus audio tidak menjeda muzik siaran. */
    private volatile boolean ignoreFocusLoss;
    /** Keutamaan pengguna untuk monitor; monitor sebenar mengambil kira fon telinga dan mikrofon. */
    private boolean monitorPreferred = true;
    private final AudioDeviceCallback deviceCallback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            main.post(AudioMixerController.this::applyMonitor);
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            main.post(AudioMixerController.this::applyMonitor);
        }
    };

    private final PcmMusicSource.Listener sourceListener = new PcmMusicSource.Listener() {
        @Override
        public void onTrackEnded() {
            main.post(() -> {
                consecutiveErrors = 0;
                if (musicPlaying) {
                    nextMusic();
                }
            });
        }

        @Override
        public void onTrackError(String message) {
            main.post(() -> {
                notifyMessage(message);
                if (!musicPlaying) {
                    return;
                }
                if (autoSource != null) {
                    // AutoDJ: tandakan lagu rosak, langkau, dan henti hanya jika terlalu banyak gagal berturutan.
                    AudioTrack bad = getCurrentMusicTrack();
                    if (bad != null) {
                        autoBad.add(bad.uri);
                    }
                    consecutiveErrors++;
                    if (consecutiveErrors >= AUTO_MAX_CONSECUTIVE_ERRORS) {
                        consecutiveErrors = 0;
                        endAutoDj();
                        stopMusic();
                        notifyMessage("AutoDJ berhenti: terlalu banyak lagu gagal dimainkan berturutan");
                    } else {
                        nextMusic();
                    }
                    return;
                }
                // Elak gelung pantas apabila semua lagu dalam giliran gagal dimainkan.
                consecutiveErrors++;
                if (consecutiveErrors >= Math.max(1, musicQueue.size())) {
                    consecutiveErrors = 0;
                    stopMusic();
                    notifyMessage("Semua lagu dalam giliran gagal dimainkan");
                } else {
                    nextMusic();
                }
            });
        }
    };

    public AudioMixerController(Context context, MusicPlayerManager player) {
        this.appContext = context.getApplicationContext();
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
        this.player = player;
        engine.setInputs(musicBuffer, micBuffer);
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        for (Listener l : listeners) {
            l.onMixerChanged();
        }
    }

    private void notifyMessage(String message) {
        for (Listener l : listeners) {
            l.onMixerMessage(message);
        }
    }

    public AudioMixerEngine getEngine() {
        return engine;
    }

    public boolean isEngineRunning() {
        return engine.getState() == AudioMixerEngine.State.RUNNING;
    }

    public boolean isMicCapturing() {
        return mic.isRunning();
    }

    // ---------- Enjin ----------

    public boolean startEngine() {
        if (!engine.start()) {
            notifyMessage("Audio engine tidak dapat dimulakan");
            notifyChanged();
            return false;
        }
        requestFocus();
        audioManager.registerAudioDeviceCallback(deviceCallback, main);
        applyMonitor();
        if (player != null && player.isLocallyPlaying()) {
            // Lagu sedang dimainkan oleh pemain tempatan: serahkan kepada mixer supaya turut disiarkan.
            playMusic();
        }
        notifyChanged();
        return true;
    }

    public void stopEngine() {
        if (autoSource != null) {
            autoSource = null;
            AutoDjRunState.runningInProcess = false;
            if (!releasing) {
                AutoDjRunState.get(appContext).clear(); // pengguna mematikan enjin dengan sengaja
            }
        }
        setMicOn(false);
        stopMusic();
        engine.stop();
        audioManager.unregisterAudioDeviceCallback(deviceCallback);
        abandonFocus();
        notifyChanged();
    }

    // ---------- Monitor dan pemprosesan mikrofon ----------

    public boolean isHeadsetConnected() {
        return HeadsetDetector.isHeadsetConnected(audioManager);
    }

    /** Keutamaan pengguna (butang Monitor). */
    public boolean isMonitorOn() {
        return monitorPreferred;
    }

    public void setMonitorOn(boolean on) {
        monitorPreferred = on;
        applyMonitor();
        notifyChanged();
    }

    /** true jika pengguna mahu monitor tetapi ia dimatikan automatik (mikrofon hidup tanpa fon telinga). */
    public boolean isMonitorAutoMuted() {
        return monitorPreferred && !engine.isMonitorEnabled();
    }

    public boolean isMicGateOn() {
        return engine.isMicGateEnabled();
    }

    public void setMicGateOn(boolean on) {
        engine.setMicGateEnabled(on);
        notifyChanged();
    }

    /**
     * Monitor tempatan dimatikan secara automatik apabila mikrofon merakam tanpa fon telinga: pembesar suara dan
     * mikrofon pada telefon yang sama membentuk gelung maklum balas (gema/bising) yang juga mengganggu campuran.
     */
    private void applyMonitor() {
        boolean wasEffective = engine.isMonitorEnabled();
        boolean headset = isHeadsetConnected();
        boolean micOpen = isMicCapturing();
        boolean effective = monitorPreferred && (headset || !micOpen);
        engine.setMonitorEnabled(effective);
        if (effective != wasEffective) {
            if (!effective && monitorPreferred && micOpen) {
                notifyMessage("Monitor dimatikan supaya mikrofon tidak menangkap pembesar suara. "
                        + "Pasang fon telinga untuk mendengar campuran semasa mikrofon hidup.");
            }
            notifyChanged();
        }
    }

    // ---------- Mikrofon ----------

    /** Hidupkan atau matikan penangkapan mikrofon. Permission mesti sudah diberikan oleh pengguna. */
    public boolean setMicOn(boolean on) {
        boolean ok = setMicOnInternal(on);
        applyMonitor();
        return ok;
    }

    private boolean setMicOnInternal(boolean on) {
        if (!on) {
            mic.stop();
            micBuffer.clear();
            engine.setMicEnabled(false);
            notifyChanged();
            return true;
        }
        if (!PermissionHelper.hasMicPermission(appContext)) {
            notifyMessage("Permission mikrofon belum diberikan");
            return false;
        }
        if (!isEngineRunning()) {
            notifyMessage("Mula audio engine dahulu");
            return false;
        }
        String error = mic.start(micBuffer);
        if (error != null) {
            notifyMessage(error);
            return false;
        }
        engine.setMicEnabled(true);
        notifyChanged();
        return true;
    }

    // ---------- Muzik ----------

    /** Ambil queue dan kedudukan semasa daripada MusicPlayerManager, dan jeda MediaPlayer. */
    private void syncMusicQueueFromPlayer() {
        if (player == null) {
            return;
        }
        if (player.isLocallyPlaying()) {
            player.pauseLocal();
        }
        musicQueue.clear();
        musicQueue.addAll(player.getQueue());
        musicIndex = Math.max(0, player.getLocalIndex());
    }

    public void toggleMusic() {
        if (musicPlaying) {
            pauseMusic();
        } else {
            playMusic();
        }
    }

    public void playMusic() {
        if (!isEngineRunning()) {
            notifyMessage("Mula audio engine dahulu");
            return;
        }
        pausedByFocus = false;
        if (!trackLoaded) {
            // Tiada lagu dimuatkan: ambil giliran terkini daripada Library/Playlist
            // (sebelum ini hanya diambil sekali sahaja, jadi pilihan baharu tidak masuk).
            syncMusicQueueFromPlayer();
        }
        if (musicQueue.isEmpty()) {
            notifyMessage("Tiada lagu. Pilih lagu dari Library atau Playlist dahulu");
            return;
        }
        if (player != null && player.isLocallyPlaying()) {
            player.pauseLocal();
        }
        if (music != null && trackLoaded) {
            music.setPaused(false);
            musicPlaying = true;
        } else {
            startTrack(musicIndex);
        }
        notifyChanged();
    }

    public void pauseMusic() {
        pausedByFocus = false;
        musicPlaying = false;
        if (music != null && trackLoaded) {
            music.setPaused(true);
        }
        notifyChanged();
    }

    public void nextMusic() {
        if (autoSource != null) {
            nextAutoDj();
            notifyChanged();
            return;
        }
        if (musicIndex + 1 < musicQueue.size()) {
            startTrack(musicIndex + 1);
        } else if (repeatAll && !musicQueue.isEmpty()) {
            startTrack(0);
        } else {
            stopMusic();
            musicIndex = 0;
        }
        notifyChanged();
    }

    public void previousMusic() {
        if (trackLoaded && getMusicPositionMs() > 3000L) {
            startTrack(musicIndex); // ulang lagu semasa dari awal
        } else if (musicIndex > 0) {
            startTrack(musicIndex - 1);
        } else if (trackLoaded) {
            startTrack(musicIndex);
        }
        notifyChanged();
    }

    public void stopMusic() {
        if (music != null) {
            music.stop();
        }
        trackLoaded = false;
        musicPlaying = false;
        notifyChanged();
    }

    private void startTrack(int index) {
        if (index < 0 || index >= musicQueue.size()) {
            stopMusic();
            return;
        }
        if (music == null) {
            music = new PcmMusicSource(appContext, musicBuffer, sourceListener);
        }
        musicIndex = index;
        AudioTrack track = musicQueue.get(index);
        music.setCrossfade(autoSource != null ? autoCrossfadeMs : 0, crossfadeHost);
        music.start(Uri.parse(track.uri));
        trackLoaded = true;
        musicPlaying = true;
    }

    // ---------- AutoDJ (siaran berterusan 24 jam) ----------

    public boolean isAutoDjActive() {
        return autoSource != null;
    }

    /**
     * Mulakan AutoDJ daripada satu sumber. Apabila giliran habis, ia dirancang semula (dikocok semula jika
     * dipilih, tiada lagu sama berturutan pada sambungan) dan senarai sumber dibaca semula. Enjin mixer mesti
     * sudah berjalan. Niat AutoDJ disimpan supaya boleh disambung semula selepas telefon dihidupkan semula.
     *
     * @return jumlah item dalam giliran pertama; 0 jika sumber tiada lagu (AutoDJ tidak dimulakan).
     */
    public int startAutoDj(AutoDjSource source, AutoDjPlanner.Options options) {
        return startAutoDj(source, options, 0);
    }

    /** @param crossfadeMs tempoh crossfade antara lagu dalam ms; 0 = mati. */
    public int startAutoDj(AutoDjSource source, AutoDjPlanner.Options options, int crossfadeMs) {
        autoSource = source;
        requests.clear();
        autoOptions = options;
        autoCrossfadeMs = Math.max(0, crossfadeMs);
        autoBad.clear();
        consecutiveErrors = 0;
        int n = replanAutoDj(null);
        if (n == 0) {
            autoSource = null;
        } else {
            AutoDjRunState.runningInProcess = true;
            AutoDjRunState.get(appContext).save(source, options, autoCrossfadeMs);
        }
        notifyChanged();
        return n;
    }

    /** Tukar tempoh crossfade semasa AutoDJ berjalan; berkuat kuasa pada lagu seterusnya. */
    public void setAutoDjCrossfadeMs(int ms) {
        autoCrossfadeMs = Math.max(0, ms);
        AutoDjRunState.get(appContext).saveCrossfade(autoCrossfadeMs);
    }

    /** Henti AutoDJ dan muzik (tindakan pengguna: tidak akan disambung semula sendiri). */
    public void stopAutoDj() {
        endAutoDj();
        stopMusic();
    }

    /** Tamatkan sesi AutoDJ dan padam niat yang disimpan. */
    private void endAutoDj() {
        autoSource = null;
        requests.clear();
        AutoDjRunState.runningInProcess = false;
        AutoDjRunState.get(appContext).clear();
    }

    /** Indeks lagu seterusnya dalam giliran AutoDJ (melangkau lagu rosak), atau -1 jika perlu rancang semula. */
    private int nextAutoIndex() {
        int i = musicIndex + 1;
        while (i < musicQueue.size() && autoBad.contains(musicQueue.get(i).uri)) {
            i++;
        }
        return i < musicQueue.size() ? i : -1;
    }

    private void nextAutoDj() {
        AudioTrack requested = requests.poll(autoBad);
        if (requested != null) {
            playRequested(requested);
            return;
        }
        int i = nextAutoIndex();
        if (i >= 0) {
            startTrack(i);
            return;
        }
        if (replanAutoDj(getCurrentMusicTrack()) == 0) {
            endAutoDj();
            stopMusic();
            musicIndex = 0;
            notifyMessage("AutoDJ berhenti: tiada lagu tersedia dalam sumber");
        }
    }

    /** Bina giliran baharu daripada sumber dan mainkan dari awal. @return bilangan item, 0 jika tiada lagu. */
    private int replanAutoDj(AudioTrack previous) {
        if (autoSource == null) {
            return 0;
        }
        List<AudioTrack> songs = withoutBad(autoSource.songs(appContext));
        if (songs.isEmpty()) {
            return 0;
        }
        List<AudioTrack> jingles = withoutBad(autoSource.jingles(appContext));
        List<AudioTrack> plan = AutoDjPlanner.plan(songs, jingles, autoOptions, autoRandom, previous);
        replanning = true;
        try {
            if (player != null) {
                player.setQueue(plan, 0); // menyelaraskan giliran pemain dengan mixer, kemudian memanggil setQueueAndPlay
            } else {
                setQueueAndPlay(plan, 0);
            }
        } finally {
            replanning = false;
        }
        return plan.size();
    }

    private List<AudioTrack> withoutBad(List<AudioTrack> in) {
        if (autoBad.isEmpty()) {
            return in;
        }
        List<AudioTrack> out = new ArrayList<>();
        for (AudioTrack t : in) {
            if (!autoBad.contains(t.uri)) {
                out.add(t);
            }
        }
        return out;
    }

    // ---------- Request pendengar (AutoDJ separa-automatik) ----------

    /** Sumber lagu AutoDJ semasa, atau null jika AutoDJ tidak berjalan. */
    public AutoDjSource getAutoDjSource() {
        return autoSource;
    }

    /** Bilangan request pendengar yang sedang menunggu giliran. */
    public int pendingRequestCount() {
        return requests.size();
    }

    /**
     * Terima request pendengar untuk AutoDJ. Pemanggil mesti memastikan lagu datang daripada senarai
     * AutoDJ semasa. Mesti dipanggil pada thread utama.
     *
     * @param immediate true = tukar serta-merta (hanya jika muzik sedang main), false = selepas lagu semasa
     */
    public AutoDjRequestQueue.Result submitRequest(AudioTrack track, boolean immediate) {
        if (autoSource == null) {
            return AutoDjRequestQueue.Result.NOT_AUTODJ;
        }
        if (autoBad.contains(track.uri)) {
            return AutoDjRequestQueue.Result.UNPLAYABLE;
        }
        AudioTrack current = getCurrentMusicTrack();
        AutoDjRequestQueue.Result check = requests.check(track, current);
        if (check != AutoDjRequestQueue.Result.QUEUED) {
            return check;
        }
        if (immediate && musicPlaying) {
            playRequested(track);
            notifyChanged();
            return AutoDjRequestQueue.Result.PLAYING_NOW;
        }
        AutoDjRequestQueue.Result r = requests.offer(track, current);
        if (r == AutoDjRequestQueue.Result.QUEUED) {
            notifyChanged();
        }
        return r;
    }

    /** Sisip lagu tepat selepas lagu semasa pada giliran mixer DAN giliran pemain (kedua-duanya sentiasa sepadan). */
    private void insertAfterCurrent(AudioTrack track) {
        int next = musicIndex + 1;
        boolean alreadyNext = next < musicQueue.size() && musicQueue.get(next).uri.equals(track.uri);
        if (alreadyNext) {
            return; // lagu yang sama memang giliran seterusnya dalam pelan: jangan dimainkan dua kali
        }
        if (player != null) {
            player.insertNext(track); // menyisip pada giliran pemain, kemudian pada mixer melalui delegasi
        } else {
            insertNext(track);
        }
    }

    /** Mainkan lagu request sekarang (menggantikan lagu semasa); pelan AutoDJ diteruskan selepasnya. */
    private void playRequested(AudioTrack track) {
        insertAfterCurrent(track);
        startTrack(musicIndex + 1);
    }

    public boolean isMusicPlaying() {
        return musicPlaying;
    }

    public boolean isRepeatAll() {
        return repeatAll;
    }

    public void setRepeatAll(boolean value) {
        repeatAll = value;
        notifyChanged();
    }

    public void setIgnoreFocusLoss(boolean value) {
        ignoreFocusLoss = value;
    }

    /** true jika ada lagu untuk dimainkan (giliran mixer atau giliran pemain). */
    public boolean hasMusicQueue() {
        return !musicQueue.isEmpty() || (player != null && player.getQueueSize() > 0);
    }

    public AudioTrack getCurrentMusicTrack() {
        return musicIndex >= 0 && musicIndex < musicQueue.size() ? musicQueue.get(musicIndex) : null;
    }

    public long getMusicPositionMs() {
        return music == null ? 0L : music.getPositionMs();
    }

    // ---------- Delegasi siaran (MusicPlayerManager.BroadcastDelegate) ----------

    @Override
    public boolean isActive() {
        return isEngineRunning();
    }

    @Override
    public void setQueueAndPlay(java.util.List<AudioTrack> tracks, int startIndex) {
        if (autoSource != null && !replanning) {
            endAutoDj(); // pengguna menukar giliran secara manual
            notifyMessage("AutoDJ dihentikan kerana giliran ditukar secara manual");
        }
        musicQueue.clear();
        musicQueue.addAll(tracks);
        consecutiveErrors = 0;
        pausedByFocus = false;
        if (musicQueue.isEmpty()) {
            stopMusic();
            return;
        }
        startTrack(Math.max(0, Math.min(startIndex, musicQueue.size() - 1)));
        notifyChanged();
    }

    @Override
    public void play() {
        playMusic();
    }

    @Override
    public void pause() {
        pauseMusic();
    }

    @Override
    public void next() {
        nextMusic();
    }

    @Override
    public void previous() {
        previousMusic();
    }

    @Override
    public void stop() {
        stopMusic();
    }

    @Override
    public void insertNext(AudioTrack track) {
        if (musicQueue.isEmpty()) {
            musicQueue.add(track);
            musicIndex = 0;
        } else {
            musicQueue.add(Math.min(musicQueue.size(), musicIndex + 1), track);
        }
        notifyChanged();
    }

    /** true jika ada lagu dimuatkan (sedang main atau dijeda). */
    public boolean isMusicLoaded() {
        return trackLoaded;
    }

    @Override
    public MusicPlayerManager.PlayerState state() {
        return musicPlaying ? MusicPlayerManager.PlayerState.PLAYING
                : trackLoaded ? MusicPlayerManager.PlayerState.PAUSED
                : MusicPlayerManager.PlayerState.STOPPED;
    }

    @Override
    public int index() {
        return musicIndex;
    }

    @Override
    public int positionMs() {
        return (int) getMusicPositionMs();
    }

    // ---------- Fokus audio ----------

    private void requestFocus() {
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setOnAudioFocusChangeListener(change -> main.post(() -> handleFocusChange(change)))
                    .build();
        }
        audioManager.requestAudioFocus(focusRequest);
    }

    /**
     * Kehilangan fokus sementara menjeda muzik dan menyambungnya apabila fokus kembali. Semasa siaran sibuk,
     * kehilangan fokus diabaikan supaya siaran tidak terhenti apabila aplikasi lain dibuka.
     */
    private void handleFocusChange(int change) {
        if (change == AudioManager.AUDIOFOCUS_GAIN) {
            if (pausedByFocus) {
                pausedByFocus = false;
                if (!musicPlaying && music != null && trackLoaded) {
                    music.setPaused(false);
                    musicPlaying = true;
                    notifyChanged();
                }
            }
            return;
        }
        if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            if (ignoreFocusLoss || !musicPlaying) {
                return;
            }
            boolean transientLoss = change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;
            pauseMusic();
            pausedByFocus = transientLoss;
        }
    }

    private void abandonFocus() {
        if (focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
        }
    }

    public void release() {
        releasing = true;
        AutoDjRunState.runningInProcess = false;
        stopEngine();
        mic.stop();
        listeners.clear();
    }
}
