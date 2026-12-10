package com.black.radiodj;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.LibraryModel;
import com.black.radiodj.music.LibraryStore;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.music.PlaylistManager;
import com.black.radiodj.service.LiveSessionStarter;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.streaming.LiveSnapshot;
import com.black.radiodj.streaming.ServerManager;
import com.black.radiodj.streaming.StreamingEngine;
import com.black.radiodj.streaming.StreamingStatus;
import com.black.radiodj.ui.PlayerText;
import com.black.radiodj.ui.live.LiveBroadcastActivity;
import com.black.radiodj.ui.nav.BottomNav;
import com.black.radiodj.ui.player.PlayerActivity;
import com.black.radiodj.utils.NotificationAccess;
import com.black.radiodj.utils.SystemBars;
import com.black.radiodj.utils.TimeFormat;
import com.google.android.material.button.MaterialButton;

/**
 * Beranda: ringkasan siaran (status, tempoh, kadar upload), pemain mini dan butang mula/henti siaran.
 * Kawalan terperinci ada pada halaman masing-masing (Mixer, Library, Playlist, Pelayan) melalui bar tab bawah.
 */
public class MainActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PlayerConnection connection;
    private MusicPlayerManager player;
    private StreamingEngine streaming;
    private ServerManager serverManager;
    /** Ringkasan pelayan aktif (tanpa password). Dimuat semula dalam onResume, bukan setiap tik. */
    private ServerManager.Summary activeServer;
    private boolean notificationAsked;

    private TextView liveBadge;
    private TextView statusValue;
    private TextView durationValue;
    private TextView bitrateValue;
    private TextView dataSentValue;
    private TextView listenersValue;
    private TextView serverValue;
    private TextView stationValue;
    private TextView libraryCount;
    private TextView playlistCount;
    private TextView nowTitle;
    private TextView nowArtist;
    private TextView nowTime;
    private ProgressBar nowProgress;
    private View notifBanner;
    private MaterialButton btnEnableNotifications;
    private MaterialButton btnStartLive;
    private MaterialButton btnPlay;
    private MaterialButton btnNext;

    private final ActivityResultLauncher<String> notificationLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> renderNotificationBanner());

    private final StreamingEngine.Listener streamingListener = this::renderStats;

    private final MusicPlayerManager.Listener playerListener = new MusicPlayerManager.Listener() {
        @Override
        public void onPlayerChanged() {
            renderPlayer();
        }

        @Override
        public void onTrackFailed(AudioTrack track) {
            Toast.makeText(MainActivity.this,
                    getString(R.string.track_failed, track.title), Toast.LENGTH_SHORT).show();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            renderProgress();
            renderStats();
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        SystemBars.apply(this);
        BottomNav.attach(this, BottomNav.Tab.HOME);

        bindViews();
        serverManager = new ServerManager(this);
        setupListeners();
        android.widget.Button upd = findViewById(R.id.btn_check_update);
        String ver = "?";
        try { ver = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception ignored) { }
        upd.setText(getString(R.string.check_update, ver));
        upd.setOnClickListener(v -> new UpdateChecker(this).check(true));
        findViewById(R.id.btn_exit).setOnClickListener(v -> new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.exit_title)
                .setMessage(R.string.exit_msg)
                .setPositiveButton(R.string.exit_yes, (d, w) -> {
                    stopService(new android.content.Intent(this, com.black.radiodj.service.PlayerService.class));
                    finishAffinity();
                })
                .setNegativeButton(R.string.exit_no, null)
                .show());

        // Semak kemas kini daripada GitHub sekali bila app dibuka (senyap jika tiada versi baharu).
        if (savedInstanceState == null) new UpdateChecker(this).checkOnStartup(null);

        // Pelancaran pertama: minta izin notifikasi supaya kawalan siaran muncul semasa skrin dikunci.
        if (savedInstanceState == null && !NotificationAccess.isGranted(this)) {
            requestNotifications();
        }

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager p) {
                player = p;
                p.addListener(playerListener);
                streaming = connection.streaming();
                if (streaming != null) {
                    streaming.addListener(streamingListener);
                }
                renderPlayer();
                renderStats();
            }

            @Override
            public void onPlayerDisconnected() {
                if (streaming != null) {
                    streaming.removeListener(streamingListener);
                }
                streaming = null;
                player = null;
                renderPlayer();
                renderStats();
            }
        });

        renderPlayer();
        renderStats();
    }

    @Override
    protected void onStart() {
        super.onStart();
        connection.bind();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeServer = serverManager.getActiveSummary();
        renderStats();
        renderNotificationBanner();
        renderTiles();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(ticker);
        if (player != null) {
            player.removeListener(playerListener);
        }
        if (streaming != null) {
            streaming.removeListener(streamingListener);
        }
        connection.unbind();
        player = null;
        streaming = null;
    }

    private void bindViews() {
        liveBadge = findViewById(R.id.live_badge);
        statusValue = findViewById(R.id.status_value);
        durationValue = findViewById(R.id.duration_value);
        bitrateValue = findViewById(R.id.bitrate_value);
        dataSentValue = findViewById(R.id.data_sent_value);
        listenersValue = findViewById(R.id.listeners_value);
        serverValue = findViewById(R.id.server_value);
        stationValue = findViewById(R.id.station_value);
        libraryCount = findViewById(R.id.dash_library_count);
        playlistCount = findViewById(R.id.playlist_count_value);
        nowTitle = findViewById(R.id.now_title);
        nowArtist = findViewById(R.id.now_artist);
        nowTime = findViewById(R.id.now_time);
        nowProgress = findViewById(R.id.now_progress);
        notifBanner = findViewById(R.id.notif_banner);
        btnEnableNotifications = findViewById(R.id.btn_enable_notifications);
        btnStartLive = findViewById(R.id.btn_start_live);
        btnPlay = findViewById(R.id.btn_dash_play);
        btnNext = findViewById(R.id.btn_dash_next);
    }

    private void setupListeners() {
        btnStartLive.setOnClickListener(v -> onLiveButton());
        findViewById(R.id.btn_live_details).setOnClickListener(v ->
                startActivity(new Intent(this, LiveBroadcastActivity.class)));
        findViewById(R.id.btn_open_player).setOnClickListener(v ->
                startActivity(new Intent(this, PlayerActivity.class)));
        btnPlay.setOnClickListener(v -> connection.togglePlayPause());
        btnNext.setOnClickListener(v -> connection.next());
        btnEnableNotifications.setOnClickListener(v -> requestNotifications());
        // Jubin ringkasan juga pintasan ke tab berkaitan.
        findViewById(R.id.tile_server).setOnClickListener(v -> BottomNav.open(this, BottomNav.Tab.HOME, BottomNav.Tab.SERVER));
        findViewById(R.id.tile_station).setOnClickListener(v -> BottomNav.open(this, BottomNav.Tab.HOME, BottomNav.Tab.SERVER));
        findViewById(R.id.tile_library).setOnClickListener(v -> BottomNav.open(this, BottomNav.Tab.HOME, BottomNav.Tab.LIBRARY));
        findViewById(R.id.tile_playlist).setOnClickListener(v -> BottomNav.open(this, BottomNav.Tab.HOME, BottomNav.Tab.PLAYLIST));
    }

    /** START LIVE memulakan siaran terus (mixer dan muzik dimulakan); semasa siaran sibuk, butang menghentikannya. */
    private void onLiveButton() {
        if (streaming == null) {
            Toast.makeText(this, R.string.state_disconnected, Toast.LENGTH_SHORT).show();
            return;
        }
        if (streaming.isBusy()) {
            streaming.stopStreaming();
            return;
        }
        requestNotificationsOnce();
        AudioMixerController mixer = connection.mixer();
        boolean hadQueue = mixer != null && mixer.hasMusicQueue();
        String error = LiveSessionStarter.start(this, mixer, streaming, true);
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        } else if (!hadQueue) {
            Toast.makeText(this, R.string.live_without_music, Toast.LENGTH_LONG).show();
        }
    }

    // ---------- Paparan ----------

    private void renderPlayer() {
        AudioTrack track = player == null ? null : player.getCurrentTrack();
        boolean has = track != null;
        nowTitle.setText(has ? track.title : getString(R.string.no_track));
        nowArtist.setText(has ? PlayerText.artistOf(this, track) : "");
        boolean playing = player != null && player.isPlaying();
        btnPlay.setText(playing ? R.string.btn_pause : R.string.btn_play);
        btnPlay.setEnabled(has);
        btnNext.setEnabled(has);
        renderProgress();
    }

    private void renderProgress() {
        if (player == null || player.getCurrentTrack() == null) {
            nowProgress.setProgress(0);
            nowTime.setText(R.string.time_empty);
            return;
        }
        int position = player.getPositionMs();
        int duration = player.getDurationMs();
        nowProgress.setProgress(duration > 0 ? (int) ((long) position * 1000L / duration) : 0);
        nowTime.setText(TimeFormat.formatClock(position) + " / " + TimeFormat.formatClock(duration));
    }

    /** Semua nilai dibaca daripada StreamingEngine (melalui LiveSnapshot). Tiada nilai rekaan. */
    private void renderStats() {
        String unknown = getString(R.string.value_unknown);
        LiveSnapshot snap = streaming == null ? LiveSnapshot.offline() : streaming.snapshot();
        boolean live = snap.isLive();
        boolean failed = snap.status == StreamingStatus.ERROR;
        String label = snap.status.getLabel();

        statusValue.setText(label);
        liveBadge.setText(label);
        liveBadge.setBackgroundResource(live ? R.drawable.bg_badge_live
                : failed ? R.drawable.bg_badge_error : R.drawable.bg_badge_offline);
        liveBadge.setTextColor(getColor(live ? R.color.red_live
                : failed ? R.color.warning : R.color.text_muted));

        if (snap.busy) {
            bitrateValue.setText(String.format(java.util.Locale.US, "%.1f kbps", snap.uploadKbps));
            dataSentValue.setText(getString(R.string.size_mb_format, snap.bytesSent / 1048576.0));
            listenersValue.setText(snap.listeners >= 0 ? getString(R.string.home_listeners_format, snap.listeners) : unknown);
        } else {
            bitrateValue.setText(unknown);
            dataSentValue.setText(unknown);
            listenersValue.setText(unknown);
        }
        durationValue.setText(TimeFormat.formatDuration(snap.broadcastMs / 1000L));

        btnStartLive.setText(snap.busy ? R.string.home_cta_stop : R.string.home_cta_start);
        btnStartLive.setEnabled(streaming != null);

        if (snap.status == StreamingStatus.TEST_FILE) {
            serverValue.setText(R.string.test_file_not_radio);
        } else if (activeServer != null) {
            serverValue.setText(activeServer.name + "\n" + activeServer.type);
        } else {
            serverValue.setText(R.string.no_active_server);
        }
        String station = !snap.stationName.isEmpty() ? snap.stationName
                : (activeServer != null && !activeServer.stationName.isEmpty() ? activeServer.stationName : "");
        stationValue.setText(station.isEmpty() ? unknown : station);
    }

    private void renderTiles() {
        libraryCount.setText(String.valueOf(LibraryStore.getInstance(this).count(LibraryModel.FOLDER_ALL)));
        playlistCount.setText(String.valueOf(PlaylistManager.getInstance(this).getTracks().size()));
    }

    private void renderNotificationBanner() {
        notifBanner.setVisibility(NotificationAccess.isGranted(this) ? View.GONE : View.VISIBLE);
    }

    // ---------- Izin notifikasi ----------

    private void requestNotificationsOnce() {
        if (!NotificationAccess.isGranted(this) && !notificationAsked
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationAsked = true;
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    /** Minta izin notifikasi (Android 13+). Jika dialog sudah ditolak, buka tetapan notifikasi aplikasi. */
    private void requestNotifications() {
        if (NotificationAccess.isGranted(this)) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationAsked) {
            notificationAsked = true;
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            startActivity(NotificationAccess.settingsIntent(this));
        }
    }
}
