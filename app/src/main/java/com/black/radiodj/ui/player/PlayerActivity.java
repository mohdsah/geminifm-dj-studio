package com.black.radiodj.ui.player;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.black.radiodj.utils.SystemBars;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.music.PlaylistManager;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.ui.PlayerText;
import com.black.radiodj.utils.TimeFormat;
import com.google.android.material.button.MaterialButton;

/** Skrin player penuh: Play, Pause, Stop, Next, Previous, seek bar, repeat, shuffle. */
public class PlayerActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PlayerConnection connection;
    private MusicPlayerManager player;
    private boolean seeking;

    private TextView nowTitle;
    private TextView nowArtist;
    private TextView nowAlbum;
    private TextView statusText;
    private TextView timeCurrent;
    private TextView timeTotal;
    private TextView trackPosition;
    private TextView emptyMessage;
    private SeekBar seekBar;
    private MaterialButton btnPrev;
    private MaterialButton btnPlay;
    private MaterialButton btnNext;
    private MaterialButton btnStop;
    private MaterialButton btnRepeat;
    private MaterialButton btnShuffle;
    private MaterialButton btnPlaylistToggle;
    private MaterialButton btnBack;

    private final MusicPlayerManager.Listener listener = new MusicPlayerManager.Listener() {
        @Override
        public void onPlayerChanged() {
            renderAll();
        }

        @Override
        public void onTrackFailed(AudioTrack track) {
            Toast.makeText(PlayerActivity.this,
                    getString(R.string.track_failed, track.title), Toast.LENGTH_SHORT).show();
        }
    };

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            renderProgress();
            handler.postDelayed(this, 250);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_player);
        SystemBars.apply(this);
        bindViews();

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager p) {
                player = p;
                p.addListener(listener);
                handler.removeCallbacks(ticker);
                handler.post(ticker);
                renderAll();
            }

            @Override
            public void onPlayerDisconnected() {
                player = null;
                renderAll();
            }
        });

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    timeCurrent.setText(TimeFormat.formatClock(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                seeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                seeking = false;
                if (player != null) {
                    player.seekTo(bar.getProgress());
                }
            }
        });

        btnPlay.setOnClickListener(v -> connection.togglePlayPause());
        btnNext.setOnClickListener(v -> connection.next());
        btnPrev.setOnClickListener(v -> {
            if (player != null && player.getCurrentTrack() != null) {
                PlayerConnection.startServiceForeground(this);
                player.previous();
            }
        });
        btnStop.setOnClickListener(v -> {
            if (player != null) {
                player.stop();
            }
        });
        btnRepeat.setOnClickListener(v -> {
            if (player != null) {
                player.cycleRepeatMode();
            }
        });
        btnShuffle.setOnClickListener(v -> {
            if (player != null) {
                player.toggleShuffle();
            }
        });
        btnPlaylistToggle.setOnClickListener(v -> togglePlaylist());
        btnBack.setOnClickListener(v -> finish());

        renderAll();
    }

    @Override
    protected void onStart() {
        super.onStart();
        connection.bind();
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(ticker);
        if (player != null) {
            player.removeListener(listener);
        }
        connection.unbind();
        player = null;
    }

    private void bindViews() {
        nowTitle = findViewById(R.id.now_title);
        nowArtist = findViewById(R.id.now_artist);
        nowAlbum = findViewById(R.id.now_album);
        statusText = findViewById(R.id.status_text);
        timeCurrent = findViewById(R.id.time_current);
        timeTotal = findViewById(R.id.time_total);
        trackPosition = findViewById(R.id.track_position);
        emptyMessage = findViewById(R.id.empty_message);
        seekBar = findViewById(R.id.seek_bar);
        btnPrev = findViewById(R.id.btn_prev);
        btnPlay = findViewById(R.id.btn_play);
        btnNext = findViewById(R.id.btn_next);
        btnStop = findViewById(R.id.btn_stop);
        btnRepeat = findViewById(R.id.btn_repeat);
        btnShuffle = findViewById(R.id.btn_shuffle);
        btnPlaylistToggle = findViewById(R.id.btn_playlist_toggle);
        btnBack = findViewById(R.id.btn_back);
    }

    private void renderAll() {
        AudioTrack track = player == null ? null : player.getCurrentTrack();
        boolean has = track != null;

        nowTitle.setText(has ? track.title : getString(R.string.no_track));
        nowArtist.setText(has ? PlayerText.artistOf(this, track) : "");
        nowAlbum.setText(has && !track.album.isEmpty() ? track.album : "");
        trackPosition.setText(has
                ? getString(R.string.track_position_format, player.getIndex() + 1, player.getQueueSize())
                : "");
        statusText.setText(PlayerText.stateLabelRes(player == null ? null : player.getState()));

        boolean playing = player != null && player.isPlaying();
        btnPlay.setText(playing ? R.string.btn_pause : R.string.btn_play);
        btnPlay.setEnabled(has);
        btnPrev.setEnabled(has);
        btnNext.setEnabled(has);
        btnStop.setEnabled(has);
        seekBar.setEnabled(has);

        btnRepeat.setText(PlayerText.repeatLabelRes(
                player == null ? MusicPlayerManager.RepeatMode.OFF : player.getRepeatMode()));
        btnShuffle.setText(player != null && player.isShuffle() ? R.string.shuffle_on : R.string.shuffle_off);

        boolean inPlaylist = has && PlaylistManager.getInstance(this).contains(track.uri);
        btnPlaylistToggle.setText(inPlaylist ? R.string.playlist_remove : R.string.playlist_add);
        btnPlaylistToggle.setEnabled(has);

        emptyMessage.setVisibility(has ? View.GONE : View.VISIBLE);
        renderProgress();
    }

    private void renderProgress() {
        if (player == null || player.getCurrentTrack() == null) {
            seekBar.setProgress(0);
            timeCurrent.setText(R.string.time_zero);
            timeTotal.setText(R.string.time_zero);
            return;
        }
        int duration = player.getDurationMs();
        int position = player.getPositionMs();
        seekBar.setMax(Math.max(1, duration));
        if (!seeking) {
            seekBar.setProgress(Math.min(position, seekBar.getMax()));
        }
        timeCurrent.setText(TimeFormat.formatClock(position));
        timeTotal.setText(TimeFormat.formatClock(duration));
    }

    private void togglePlaylist() {
        AudioTrack track = player == null ? null : player.getCurrentTrack();
        if (track == null) return;
        PlaylistManager playlist = PlaylistManager.getInstance(this);
        if (playlist.contains(track.uri)) {
            playlist.removeTrack(track.uri);
            Toast.makeText(this, R.string.toast_removed, Toast.LENGTH_SHORT).show();
        } else {
            playlist.addTrack(track);
            Toast.makeText(this, R.string.toast_added, Toast.LENGTH_SHORT).show();
        }
        renderAll();
    }
}
