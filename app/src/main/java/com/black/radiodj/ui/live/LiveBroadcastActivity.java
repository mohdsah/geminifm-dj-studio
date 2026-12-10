package com.black.radiodj.ui.live;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.black.radiodj.utils.NotificationAccess;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.activity.result.ActivityResultLauncher;
import android.os.Build;
import android.Manifest;
import com.black.radiodj.utils.SystemBars;

import com.black.radiodj.R;
import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.service.LiveSessionStarter;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.streaming.LiveSnapshot;
import com.black.radiodj.streaming.ServerConfig;
import com.black.radiodj.streaming.ServerManager;
import com.black.radiodj.streaming.StreamingEngine;
import com.black.radiodj.streaming.StreamingStatistics;
import com.black.radiodj.streaming.StreamingStatus;
import com.black.radiodj.ui.library.LibraryActivity;
import com.black.radiodj.utils.TimeFormat;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

/**
 * Halaman LIVE. Semua status dibaca daripada StreamingEngine sebenar.
 * LIVE hanya dipaparkan apabila enjin melaporkan status LIVE (selepas audio dihantar).
 */
public class LiveBroadcastActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ServerManager manager;
    private PlayerConnection connection;
    private StreamingEngine streaming;
    private AudioMixerController mixer;
    /** Pelayan aktif dimuat sekali dalam onStart (dekripsi Keystore tidak dibuat setiap saat). */
    private ServerConfig activeServer;

    private TextView liveStatus;
    private TextView serverInfo;
    private TextView encoderInfo;
    private TextView statusMessage;
    private TextView noServer;
    private TextView uploadRate;
    private TextView dataSent;
    private TextView liveDuration;
    private TextView reconnectCount;
    private TextView bufferInfo;
    private TextView droppedInfo;
    private TextView listenersInfo;
    private TextView liveTrackTitle;
    private MaterialButton btnMusicToggle;
    private MaterialButton btnMusicNext;
    private MaterialButton btnConfigure;
    private MaterialButton btnStart;
    private MaterialButton btnStop;
    private MaterialButton btnReconnect;
    private MaterialButton btnDisconnect;

    private final StreamingEngine.Listener streamListener = this::render;

    private final AudioMixerController.Listener mixerListener = new AudioMixerController.Listener() {
        @Override
        public void onMixerChanged() {
            render();
        }

        @Override
        public void onMixerMessage(String message) {
            Toast.makeText(LiveBroadcastActivity.this, message, Toast.LENGTH_SHORT).show();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            render();
            handler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live_broadcast);
        SystemBars.apply(this);
        manager = new ServerManager(this);
        bindViews();

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager player) {
                streaming = connection.streaming();
                if (streaming != null) {
                    streaming.addListener(streamListener);
                }
                mixer = connection.mixer();
                if (mixer != null) {
                    mixer.addListener(mixerListener);
                }
                render();
            }

            @Override
            public void onPlayerDisconnected() {
                if (streaming != null) {
                    streaming.removeListener(streamListener);
                }
                if (mixer != null) {
                    mixer.removeListener(mixerListener);
                }
                streaming = null;
                mixer = null;
                render();
            }
        });

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        btnConfigure.setOnClickListener(v ->
                startActivity(new android.content.Intent(this, com.black.radiodj.ui.server.ServerConfigActivity.class)));
        btnStart.setOnClickListener(v -> startLive());
        btnStop.setOnClickListener(v -> {
            if (streaming != null) {
                streaming.stopStreaming();
            }
        });
        btnReconnect.setOnClickListener(v -> {
            if (streaming != null) {
                streaming.reconnect();
            }
        });
        btnDisconnect.setOnClickListener(v -> {
            if (streaming != null) {
                streaming.disconnect();
            }
        });
        btnMusicToggle.setOnClickListener(v -> toggleMusic());
        btnMusicNext.setOnClickListener(v -> {
            if (mixer != null && mixer.isEngineRunning()) {
                mixer.nextMusic();
            }
        });
        render();
    }

    @Override
    protected void onStart() {
        super.onStart();
        activeServer = manager.getActive();
        connection.bind();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(ticker);
        if (streaming != null) {
            streaming.removeListener(streamListener);
        }
        if (mixer != null) {
            mixer.removeListener(mixerListener);
        }
        connection.unbind();
        streaming = null;
        mixer = null;
    }

    private boolean notificationAsked;
    private final ActivityResultLauncher<String> notificationLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    /** Minta izin notifikasi (Android 13+) sekali sahaja semasa memulakan siaran; tidak menyekat siaran. */
    private void askNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationAsked
                && !NotificationAccess.isGranted(this)) {
            notificationAsked = true;
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void bindViews() {
        liveStatus = findViewById(R.id.live_status);
        serverInfo = findViewById(R.id.server_info);
        encoderInfo = findViewById(R.id.encoder_info);
        statusMessage = findViewById(R.id.status_message);
        noServer = findViewById(R.id.live_no_server);
        uploadRate = findViewById(R.id.upload_rate);
        dataSent = findViewById(R.id.data_sent);
        liveDuration = findViewById(R.id.live_duration);
        reconnectCount = findViewById(R.id.reconnect_count);
        bufferInfo = findViewById(R.id.buffer_info);
        droppedInfo = findViewById(R.id.dropped_info);
        btnConfigure = findViewById(R.id.btn_configure);
        btnStart = findViewById(R.id.btn_live_start);
        btnStop = findViewById(R.id.btn_live_stop);
        btnReconnect = findViewById(R.id.btn_live_reconnect);
        btnDisconnect = findViewById(R.id.btn_live_disconnect);
        listenersInfo = findViewById(R.id.listeners_info);
        liveTrackTitle = findViewById(R.id.live_track_title);
        btnMusicToggle = findViewById(R.id.live_music_toggle);
        btnMusicNext = findViewById(R.id.live_music_next);
        findViewById(R.id.live_pick_songs).setOnClickListener(
                v -> startActivity(new Intent(this, LibraryActivity.class)));
    }

    /** Mula siaran dengan pelayan aktif. Mixer dan muzik dimulakan supaya strim tidak senyap. */
    private void startLive() {
        askNotificationsIfNeeded();
        String error = LiveSessionStarter.start(this, mixer, streaming, true);
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        }
    }

    private void toggleMusic() {
        if (mixer == null) {
            return;
        }
        if (!mixer.isEngineRunning() && !mixer.startEngine()) {
            return;
        }
        mixer.toggleMusic();
    }

    private void render() {
        ServerConfig server = activeServer;
        boolean hasServer = server != null;
        noServer.setVisibility(hasServer ? View.GONE : View.VISIBLE);
        btnConfigure.setVisibility(hasServer ? View.GONE : View.VISIBLE);
        if (hasServer) {
            serverInfo.setText(server.getName() + "  •  " + server.getType().name() + "\n"
                    + server.getHost() + ":" + server.getPort() + "  " + (server.getType() == ServerConfig.Type.SHOUTCAST ? "stream " + server.getStreamId() : server.getMount())
                    + (server.isTls() ? "  •  TLS" : ""));
            encoderInfo.setText(getString(R.string.encoder_format, 44100,
                    getString(server.getChannels() == 1 ? R.string.channel_mono : R.string.channel_stereo),
                    server.getBitrateKbps()));
        } else {
            serverInfo.setText("");
            encoderInfo.setText("");
        }

        LiveSnapshot snap = streaming == null ? LiveSnapshot.offline() : streaming.snapshot();
        StreamingStatus status = snap.status;
        liveStatus.setText(status.getLabel());
        boolean onAir = status == StreamingStatus.LIVE;
        liveStatus.setBackgroundResource(onAir ? R.drawable.bg_badge_live
                : status == StreamingStatus.ERROR ? R.drawable.bg_badge_error : R.drawable.bg_badge_offline);
        liveStatus.setTextColor(getColor(onAir ? R.color.red_live
                : status == StreamingStatus.ERROR ? R.color.warning : R.color.text_muted));
        renderMusic();
        statusMessage.setText(streaming == null ? getString(R.string.state_disconnected) : snap.message);

        // busy = menyambung atau sesi berjalan: STOP boleh membatalkan sambungan yang sedang dibuat.
        boolean busy = snap.busy;
        btnStart.setEnabled(hasServer && streaming != null && !busy);
        btnStop.setEnabled(busy);
        btnReconnect.setEnabled(streaming != null && snap.canReconnect);
        btnDisconnect.setEnabled(streaming != null);
        updateStats(snap);
    }

    private void renderMusic() {
        AudioTrack track = mixer == null ? null : mixer.getCurrentMusicTrack();
        boolean playing = mixer != null && mixer.isMusicPlaying();
        liveTrackTitle.setText(track == null ? getString(R.string.live_music_none)
                : track.title + (track.artist == null || track.artist.isEmpty() ? "" : "  •  " + track.artist));
        btnMusicToggle.setText(playing ? R.string.btn_pause : R.string.btn_play);
        boolean usable = mixer != null;
        btnMusicToggle.setEnabled(usable);
        btnMusicNext.setEnabled(usable && mixer.isEngineRunning());
    }

    private void updateStats(LiveSnapshot snap) {
        if (streaming == null) {
            uploadRate.setText(getString(R.string.value_unknown));
            dataSent.setText(getString(R.string.value_unknown));
            liveDuration.setText("00:00:00");
            reconnectCount.setText("0");
            bufferInfo.setText(getString(R.string.value_unknown));
            droppedInfo.setText(getString(R.string.value_unknown));
            listenersInfo.setText(getString(R.string.value_unknown));
            return;
        }
        StreamingStatistics st = streaming.getStatistics();
        // Semua nilai daripada enjin: kadar upload ialah purata 5 saat daripada byte sebenar yang ditulis.
        uploadRate.setText(String.format(Locale.US, "%.1f kbps", snap.busy ? snap.uploadKbps : 0.0));
        dataSent.setText(getString(R.string.size_mb_format, st.bytesSent / 1048576.0));
        liveDuration.setText(TimeFormat.formatDuration(snap.broadcastMs / 1000L));
        reconnectCount.setText(String.valueOf(st.reconnectCount));
        listenersInfo.setText(snap.busy && snap.listeners >= 0
                ? getString(R.string.listeners_format, snap.listeners) : getString(R.string.value_unknown));
        bufferInfo.setText(getString(R.string.buffer_format,
                st.bufferQueuePackets, st.bufferCapacityPackets, st.bufferUnderruns));
        droppedInfo.setText(getString(R.string.dropped_format, st.droppedPackets, st.droppedPcmSamples));
    }
}
