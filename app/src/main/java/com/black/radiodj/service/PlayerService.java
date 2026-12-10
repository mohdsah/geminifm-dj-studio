package com.black.radiodj.service;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.widget.Toast;

import androidx.core.app.ServiceCompat;

import com.black.radiodj.R;
import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjPolicy;
import com.black.radiodj.music.AutoDjRequestQueue;
import com.black.radiodj.music.AutoDjRunState;
import com.black.radiodj.music.AutoDjSource;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.request.RequestBridge;
import com.black.radiodj.streaming.ListenerStats;
import com.black.radiodj.streaming.ServerConfig;
import com.black.radiodj.streaming.ServerManager;
import com.black.radiodj.streaming.StreamingConfig;
import com.black.radiodj.streaming.LiveSnapshot;
import com.black.radiodj.streaming.StreamingEngine;
import com.black.radiodj.streaming.StreamingStatus;
import com.black.radiodj.utils.PermissionHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Foreground service untuk pemain muzik, DJ Mixer dan streaming.
 * Dimulakan hanya oleh tindakan pengguna dalam aplikasi atau butang notifikasi.
 *
 * Jenis foreground: mediaPlayback sentiasa. microphone ditambah hanya apabila mikrofon merakam.
 * Foreground dikekalkan selagi pemain, mixer atau strim aktif, jadi siaran tidak terhenti apabila
 * Activity ditutup, pengguna menekan Home, atau skrin dikunci. Semasa strim sibuk, PARTIAL_WAKE_LOCK
 * dipegang supaya CPU tidak tidur ketika skrin dikunci.
 */
public final class PlayerService extends Service {

    public static final String ACTION_START = "com.black.radiodj.action.START";
    public static final String ACTION_PLAY_PAUSE = "com.black.radiodj.action.PLAY_PAUSE";
    public static final String ACTION_NEXT = "com.black.radiodj.action.NEXT";
    public static final String ACTION_STOP = "com.black.radiodj.action.STOP";
    public static final String ACTION_STOP_LIVE = "com.black.radiodj.action.STOP_LIVE";
    public static final String ACTION_DISCONNECT = "com.black.radiodj.action.DISCONNECT";
    public static final String ACTION_RECONNECT = "com.black.radiodj.action.RECONNECT";
    public static final String ACTION_MUSIC_TOGGLE = "com.black.radiodj.action.MUSIC_TOGGLE";
    /** Sambung semula AutoDJ daripada niat yang disimpan (selepas boot, servis dimatikan atau ketukan pengguna). */
    public static final String ACTION_RESUME_AUTODJ = "com.black.radiodj.action.RESUME_AUTODJ";

    /** Selang pemantau AutoDJ: memastikan siaran disambung semula jika terputus/gagal. */
    private static final long AUTODJ_WATCHDOG_MS = 30_000L;

    private static final long WAKE_LOCK_TIMEOUT_MS = 12L * 60L * 60L * 1000L;
    /** Servis dihentikan selepas melahu selama ini (tiada muzik, mixer atau siaran). */
    private static final long IDLE_STOP_DELAY_MS = 45_000L;
    /** Selepas siaran gagal, servis dikekalkan lebih lama supaya butang RECONNECT pada notifikasi masih berfungsi. */
    private static final long ERROR_NOTICE_STOP_DELAY_MS = 10L * 60L * 1000L;

    public final class LocalBinder extends Binder {
        public PlayerService getService() {
            return PlayerService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private MusicPlayerManager player;
    private MusicNotificationManager notifications;
    private AudioMixerController mixer;
    private StreamingEngine streaming;
    private RequestBridge requestBridge;
    private PowerManager.WakeLock wakeLock;
    private WifiManager.WifiLock wifiLock;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean idleStopScheduled;
    private ConnectivityManager.NetworkCallback networkCallback;
    private Network lastNetwork;
    private final Runnable idleStop = new Runnable() {
        @Override
        public void run() {
            idleStopScheduled = false;
            if (isIdle()) {
                NotificationManager nm = getSystemService(NotificationManager.class);
                if (nm != null) {
                    nm.cancel(MusicNotificationManager.NOTIFICATION_ID);
                }
                stopSelf(); // jika UI masih terikat, servis dimusnahkan apabila ia melepaskan ikatan
            }
        }
    };
    private final java.util.concurrent.ExecutorService watchdogExecutor =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private boolean watchdogScheduled;
    private boolean watchdogChecking;
    private final Runnable autoDjWatchdog = new Runnable() {
        @Override
        public void run() {
            watchdogScheduled = false;
            AutoDjRunState state = AutoDjRunState.get(PlayerService.this);
            if (!state.isActive()) {
                return;
            }
            if (!mixer.isAutoDjActive()) {
                resumeAutoDj();
            } else if (state.isLive() && !streaming.isBusy()) {
                restartStreamIfFree(state);
            }
            scheduleAutoDjWatchdog();
        }
    };
    private boolean foreground;
    private boolean wasStreamBusy;
    private String lastNowPlayingKey = "";
    private StreamingStatus lastStreamStatus = StreamingStatus.OFFLINE;

    private final MusicPlayerManager.Listener listener = new MusicPlayerManager.Listener() {
        @Override
        public void onPlayerChanged() {
            updateForeground();
        }

        @Override
        public void onTrackFailed(AudioTrack track) {
            Toast.makeText(getApplicationContext(),
                    getString(R.string.track_failed, track.title),
                    Toast.LENGTH_SHORT).show();
        }
    };

    private final AudioMixerController.Listener mixerListener = new AudioMixerController.Listener() {
        @Override
        public void onMixerChanged() {
            player.notifyDelegateChanged();
            updateForeground();
        }

        @Override
        public void onMixerMessage(String message) {
            Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
        }
    };

    private final StreamingEngine.Listener streamListener = this::updateForeground;

    @Override
    public void onCreate() {
        super.onCreate();
        player = new MusicPlayerManager(this);
        player.addListener(listener);
        notifications = new MusicNotificationManager(this);
        mixer = new AudioMixerController(this, player);
        mixer.addListener(mixerListener);
        // Apabila mixer berjalan, semua kawalan pemain (Library, Player, dashboard, notifikasi) dialihkan kepada mixer
        // supaya lagu yang dimainkan turut disiarkan ke pelayan.
        player.setBroadcastDelegate(mixer);
        streaming = new StreamingEngine(this);
        streaming.addListener(streamListener);
        // AutoDJ mengalah kepada DJ yang mengambil alih sumber; tidak merebut semula selagi ada sumber lain.
        streaming.setYieldPolicy(() -> mixer.isAutoDjActive());
        // Pengguna menghentikan siaran dengan sengaja: AutoDJ tidak akan menyambungnya semula sendiri.
        streaming.setUserStopHook(() -> AutoDjRunState.get(getApplicationContext()).setLive(false));

        // Request pendengar (separa-automatik): AutoDJ memainkan hanya lagu dalam senarainya sendiri,
        // tetapi pendengar boleh meminta lagu atau menukar lagu melalui AI Assistant di app pendengar.
        requestBridge = new RequestBridge(this, new RequestBridge.Host() {
            @Override
            public boolean isAutoDjActive() {
                return mixer.isAutoDjActive();
            }

            @Override
            public boolean isOnAir() {
                return streaming.isBusy();
            }

            @Override
            public AudioTrack currentTrack() {
                return player.getCurrentTrack();
            }

            @Override
            public List<AudioTrack> autoDjSongs() {
                AutoDjSource source = mixer.getAutoDjSource();
                return source == null ? new ArrayList<>() : source.songs(PlayerService.this);
            }

            @Override
            public Map<String, String> categories() {
                return RequestBridge.categoriesFromLibrary(PlayerService.this);
            }

            @Override
            public AutoDjRequestQueue.Result queueNext(AudioTrack track) {
                return mixer.submitRequest(track, false);
            }

            @Override
            public AutoDjRequestQueue.Result playNow(AudioTrack track) {
                return mixer.submitRequest(track, true);
            }

            @Override
            public int pendingCount() {
                return mixer.pendingRequestCount();
            }
        });
        requestBridge.start();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    public MusicPlayerManager getPlayer() {
        return player;
    }

    public AudioMixerController getMixer() {
        return mixer;
    }

    public StreamingEngine getStreaming() {
        return streaming;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        if (action != null) {
            // PendingIntent notifikasi menggunakan getForegroundService: startForeground mesti dipanggil segera.
            ensureForeground();
        }
        if (action == null && AutoDjRunState.get(this).isActive()) {
            // Dimulakan semula oleh sistem selepas dimatikan (START_STICKY): sambung semula AutoDJ.
            ensureForeground();
            resumeAutoDj();
        }
        if (ACTION_START.equals(action)) {
            // Sudah ensureForeground di atas. Jangan updateForeground: belum ada apa-apa yang aktif lagi.
            return stickiness();
        } else if (ACTION_RESUME_AUTODJ.equals(action)) {
            resumeAutoDj();
        } else if (ACTION_PLAY_PAUSE.equals(action)) {
            player.togglePlayPause();
        } else if (ACTION_NEXT.equals(action)) {
            player.next();
        } else if (ACTION_STOP.equals(action)) {
            player.stop();
        } else if (ACTION_STOP_LIVE.equals(action)) {
            streaming.stopStreaming();
        } else if (ACTION_DISCONNECT.equals(action)) {
            // disconnect() menghentikan sesi (jika ada), menutup sambungan dan melumpuhkan reconnect automatik.
            streaming.disconnect();
        } else if (ACTION_RECONNECT.equals(action)) {
            streaming.reconnect();
        } else if (ACTION_MUSIC_TOGGLE.equals(action)) {
            if (mixer.isEngineRunning()) {
                mixer.toggleMusic();
            }
        }
        if (action != null) {
            updateForeground();
        }
        scheduleAutoDjWatchdog();
        return stickiness();
    }

    /** Selagi AutoDJ dikehendaki berjalan, sistem diminta memulakan semula servis jika ia dimatikan. */
    private int stickiness() {
        return AutoDjRunState.get(this).isActive() ? START_STICKY : START_NOT_STICKY;
    }

    private void resumeAutoDj() {
        String error = AutoDjResumer.resume(this, mixer, streaming);
        if (error != null) {
            Toast.makeText(getApplicationContext(), error, Toast.LENGTH_LONG).show();
        } else if (mixer.isAutoDjActive()) {
            AutoDjResumeNotifier.cancel(this);
        }
        updateForeground();
    }

    private void scheduleAutoDjWatchdog() {
        if (!watchdogScheduled && AutoDjRunState.get(this).isActive()) {
            watchdogScheduled = true;
            mainHandler.postDelayed(autoDjWatchdog, AUTODJ_WATCHDOG_MS);
        }
    }

    /**
     * AutoDJ mahu siaran tetapi tiada sesi aktif (contoh percubaan sambung semula telah habis, atau DJ sedang siaran
     * semasa AutoDJ bermula). Semak status pelayan; jika tiada sumber lain, mulakan semula siaran.
     */
    private void restartStreamIfFree(AutoDjRunState state) {
        if (watchdogChecking) {
            return;
        }
        ServerConfig server = new ServerManager(this).getActive();
        if (server == null || server.validate() != null) {
            return;
        }
        final StreamingConfig cfg = server.toStreamingConfig();
        watchdogChecking = true;
        watchdogExecutor.execute(() -> {
            int status = -1;
            try {
                status = ListenerStats.fetch(cfg).streamStatus;
            } catch (java.io.IOException | RuntimeException e) {
                // pelayan tidak dapat dicapai: cuba sahaja menyambung
            }
            final int streamStatus = status;
            mainHandler.post(() -> {
                watchdogChecking = false;
                if (AutoDjPolicy.shouldRestartStream(state.isLive(), mixer.isAutoDjActive(),
                        streaming.isBusy(), streamStatus)) {
                    LiveSessionStarter.start(this, mixer, streaming, false);
                }
            });
        });
    }

    /** Kekalkan foreground selagi pemain, mixer atau strim aktif. Dipanggil pada thread utama. */
    private void updateForeground() {
        scheduleAutoDjWatchdog();
        boolean streamBusy = streaming.isBusy();
        updateWakeLock(streamBusy);
        enforceMicSafety(streamBusy);
        mixer.setIgnoreFocusLoss(streamBusy);
        updateNetworkWatch(streamBusy);
        pushNowPlaying();
        updateStreamAlert();

        MusicPlayerManager.PlayerState s = player.getState();
        boolean playerActive = s == MusicPlayerManager.PlayerState.PREPARING
                || s == MusicPlayerManager.PlayerState.PLAYING
                || s == MusicPlayerManager.PlayerState.PAUSED;
        boolean mixerActive = mixer.isEngineRunning() || mixer.isMicCapturing();
        if (playerActive || mixerActive || streamBusy) {
            cancelIdleStop();
            ensureForeground();
            return;
        }
        LiveSnapshot snap = streaming.snapshot();
        if (snap.showReconnect()) {
            // Tiada apa-apa lagi yang aktif tetapi sesi gagal: kekalkan notifikasi (boleh ditutup) dengan RECONNECT.
            showDetachedNotice(snap);
            scheduleIdleStop(ERROR_NOTICE_STOP_DELAY_MS);
        } else {
            removeForeground();
            scheduleIdleStop(IDLE_STOP_DELAY_MS);
        }
    }

    private boolean isIdle() {
        MusicPlayerManager.PlayerState s = player.getState();
        boolean playerActive = s == MusicPlayerManager.PlayerState.PREPARING
                || s == MusicPlayerManager.PlayerState.PLAYING
                || s == MusicPlayerManager.PlayerState.PAUSED;
        return !playerActive && !mixer.isEngineRunning() && !mixer.isMicCapturing() && !streaming.isBusy();
    }

    private void scheduleIdleStop(long delayMs) {
        if (!idleStopScheduled) {
            idleStopScheduled = true;
            mainHandler.postDelayed(idleStop, delayMs);
        }
    }

    private void cancelIdleStop() {
        if (idleStopScheduled) {
            mainHandler.removeCallbacks(idleStop);
            idleStopScheduled = false;
        }
    }

    /**
     * Pantau rangkaian utama selagi siaran sibuk. Rangkaian hilang atau bertukar memberitahu enjin supaya reconnect
     * bermula serta-merta; rangkaian pulih mempercepat percubaan dan menyambung semula siaran yang gagal kerana putus.
     */
    private void updateNetworkWatch(boolean streamBusy) {
        if (streamBusy && networkCallback == null) {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            if (cm == null) {
                return;
            }
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    mainHandler.post(() -> {
                        boolean changed = lastNetwork != null && !lastNetwork.equals(network);
                        lastNetwork = network;
                        if (changed) {
                            streaming.onNetworkChanged();
                        }
                        streaming.onNetworkAvailable();
                    });
                }

                @Override
                public void onLost(Network network) {
                    mainHandler.post(() -> {
                        if (network.equals(lastNetwork)) {
                            lastNetwork = null;
                        }
                        streaming.onNetworkLost();
                    });
                }
            };
            try {
                cm.registerDefaultNetworkCallback(networkCallback);
            } catch (RuntimeException e) {
                networkCallback = null; // tiada kebenaran atau had pendaftaran: siaran tetap berfungsi tanpa pemantauan
            }
        } else if (!streamBusy && networkCallback != null) {
            releaseNetworkWatch();
        }
    }

    private void releaseNetworkWatch() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm != null && networkCallback != null) {
            try {
                cm.unregisterNetworkCallback(networkCallback);
            } catch (RuntimeException ignored) {
                // sudah dinyahdaftar
            }
        }
        networkCallback = null;
        lastNetwork = null;
    }

    /**
     * Mikrofon tidak dibiarkan terus merakam tanpa keadaan sah: dimatikan apabila siaran berhenti
     * (selepas sebelumnya sibuk) atau apabila izin RECORD_AUDIO ditarik balik.
     */
    private void enforceMicSafety(boolean streamBusy) {
        boolean streamJustEnded = wasStreamBusy && !streamBusy;
        wasStreamBusy = streamBusy;
        if (!mixer.isMicCapturing()) {
            return;
        }
        if (!PermissionHelper.hasMicPermission(this)) {
            mixer.setMicOn(false);
            Toast.makeText(getApplicationContext(), R.string.mic_off_permission_revoked,
                    Toast.LENGTH_LONG).show();
        } else if (streamJustEnded) {
            mixer.setMicOn(false);
            Toast.makeText(getApplicationContext(), R.string.mic_off_stream_stopped,
                    Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Amaran heads-up apabila siaran masuk status ERROR (contoh sambung semula gagal) dan dibatalkan
     * apabila status berubah. Hanya apabila status berubah, supaya tidak berulang pada setiap kemas kini.
     */
    private void updateStreamAlert() {
        StreamingStatus now = streaming.getStatus();
        StreamingStatus prev = lastStreamStatus;
        if (now == prev) {
            return;
        }
        lastStreamStatus = now;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        if (now == StreamingStatus.ERROR) {
            nm.notify(MusicNotificationManager.ALERT_ID, notifications.buildAlert(streaming.snapshot()));
        } else if (prev == StreamingStatus.ERROR) {
            nm.cancel(MusicNotificationManager.ALERT_ID);
        }
    }

    /** Hantar tajuk dan artis lagu mixer yang sedang dimainkan ke metadata strim apabila lagu bertukar. */
    private void pushNowPlaying() {
        AudioTrack t = mixer.getCurrentMusicTrack();
        if (t == null || !mixer.isMusicPlaying()) {
            return;
        }
        String key = t.uri == null ? t.title : t.uri;
        if (key == null || key.equals(lastNowPlayingKey)) {
            return;
        }
        lastNowPlayingKey = key;
        streaming.getMetadata().setCurrentSong(t.title, t.artist);
    }

    /**
     * WifiLock hanya berkesan pada Android 13 ke bawah (FULL_HIGH_PERF). Pada Android 14 ke atas mod itu tidak lagi
     * berfungsi dan mod latensi rendah hanya berkesan semasa skrin hidup, jadi tiada kunci diambil di sana.
     */
    @SuppressWarnings("deprecation")
    private void updateWifiLock(boolean streamBusy) {
        if (Build.VERSION.SDK_INT >= 34) {
            return;
        }
        if (streamBusy) {
            if (wifiLock == null) {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wm == null) {
                    return;
                }
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "GeminiFMDJ:wifi");
                wifiLock.setReferenceCounted(false);
            }
            if (!wifiLock.isHeld()) {
                wifiLock.acquire();
            }
        } else if (wifiLock != null && wifiLock.isHeld()) {
            wifiLock.release();
        }
    }

    private void updateWakeLock(boolean streamBusy) {
        updateWifiLock(streamBusy);
        if (streamBusy) {
            if (wakeLock == null) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm == null) {
                    return;
                }
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GeminiFMDJ:stream");
                wakeLock.setReferenceCounted(false);
            }
            if (!wakeLock.isHeld()) {
                wakeLock.acquire(WAKE_LOCK_TIMEOUT_MS);
            }
        } else {
            releaseWakeLock();
        }
    }

    private void releaseWakeLock() {
        if (wakeLock != null && wakeLock.isHeld()) {
            wakeLock.release();
        }
        if (wifiLock != null && wifiLock.isHeld()) {
            wifiLock.release();
        }
    }

    private Notification buildCurrentNotification() {
        LiveSnapshot snap = streaming.snapshot();
        if (snap.busy || snap.showReconnect()) {
            return notifications.buildLive(snap, mixer.isEngineRunning(), mixer.isMusicPlaying());
        }
        return notifications.build(player, null);
    }

    private void ensureForeground() {
        Notification notification = buildCurrentNotification();
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK;
        if (mixer.isMicCapturing() && PermissionHelper.hasMicPermission(this)) {
            type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        if (tryStartForeground(notification, type)) {
            return;
        }
        // Mikrofon ditolak (izin ditarik balik atau polisi latar belakang): teruskan dengan media sahaja.
        tryStartForeground(notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
    }

    private boolean tryStartForeground(Notification notification, int type) {
        try {
            ServiceCompat.startForeground(this, MusicNotificationManager.NOTIFICATION_ID, notification, type);
            foreground = true;
            return true;
        } catch (SecurityException | IllegalStateException e) {
            // SecurityException: jenis foreground tidak dibenarkan. IllegalStateException
            // (termasuk ForegroundServiceStartNotAllowedException): sistem enggan memulakan foreground.
            return false;
        }
    }

    private void showDetachedNotice(LiveSnapshot snap) {
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH);
            foreground = false;
        }
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.notify(MusicNotificationManager.NOTIFICATION_ID,
                    notifications.buildLive(snap, false, false));
        }
    }

    private void removeForeground() {
        if (foreground) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
            foreground = false;
        }
    }

    @Override
    public void onDestroy() {
        requestBridge.stop();
        streaming.removeListener(streamListener);
        streaming.release();
        player.setBroadcastDelegate(null);
        mixer.removeListener(mixerListener);
        mixer.release();
        player.removeListener(listener);
        player.release();
        releaseWakeLock();
        releaseNetworkWatch();
        cancelIdleStop();
        mainHandler.removeCallbacks(autoDjWatchdog);
        watchdogExecutor.shutdownNow();
        removeForeground();
        super.onDestroy();
    }

    /**
     * PendingIntent untuk butang notifikasi. getForegroundService digunakan supaya tindakan berfungsi
     * walaupun servis sedang berada di latar belakang; onStartCommand memanggil startForeground serta-merta.
     * Request code berbeza bagi setiap tindakan; FLAG_IMMUTABLE kerana tiada extra yang diubah sistem.
     */
    public static PendingIntent pendingAction(android.content.Context context, String action, int requestCode) {
        Intent intent = new Intent(context, PlayerService.class).setAction(action);
        return PendingIntent.getForegroundService(context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
