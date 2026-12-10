package com.black.radiodj.service;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

import androidx.core.content.ContextCompat;

import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Pengikat antara Activity dan PlayerService.
 * Activity memanggil bind() dalam onStart dan unbind() dalam onStop.
 * Muzik terus berjalan kerana service dimulakan (bukan sekadar diikat).
 */
public final class PlayerConnection implements ServiceConnection {

    public interface Callback {
        void onPlayerConnected(MusicPlayerManager player);
        void onPlayerDisconnected();
    }

    private final Context context;
    private final Callback callback;
    private PlayerService service;
    private boolean bound;
    private List<AudioTrack> pendingQueue;
    private int pendingIndex;

    public PlayerConnection(Context context, Callback callback) {
        this.context = context.getApplicationContext();
        this.callback = callback;
    }

    public void bind() {
        if (!bound) {
            bound = context.bindService(new Intent(context, PlayerService.class), this, Context.BIND_AUTO_CREATE);
        }
    }

    public void unbind() {
        if (bound) {
            bound = false;
            try {
                context.unbindService(this);
            } catch (IllegalArgumentException ignored) {
                // Sudah diputuskan oleh sistem.
            }
            service = null;
            callback.onPlayerDisconnected();
        }
    }

    public MusicPlayerManager player() {
        return service == null ? null : service.getPlayer();
    }

    /** Mainkan senarai lagu. Jika service belum bersambung, lagu dimainkan sebaik sambungan siap. */
    public void playQueue(List<AudioTrack> queue, int index) {
        startServiceForeground(context);
        pendingQueue = new ArrayList<>(queue);
        pendingIndex = index;
        if (service != null) {
            applyPending();
        } else {
            bind();
        }
    }

    public void togglePlayPause() {
        MusicPlayerManager p = player();
        if (p == null) return;
        if (!p.isPlaying()) {
            startServiceForeground(context);
        }
        p.togglePlayPause();
    }

    public void next() {
        MusicPlayerManager p = player();
        if (p == null) return;
        startServiceForeground(context);
        p.next();
    }

    public AudioMixerController mixer() {
        return service == null ? null : service.getMixer();
    }

    public com.black.radiodj.streaming.StreamingEngine streaming() {
        return service == null ? null : service.getStreaming();
    }

    /** Mulakan service sebagai foreground. Hanya dipanggil hasil tindakan pengguna. */
    public static void startServiceForeground(Context context) {
        Intent intent = new Intent(context, PlayerService.class).setAction(PlayerService.ACTION_START);
        ContextCompat.startForegroundService(context, intent);
    }

    private void applyPending() {
        if (pendingQueue != null && service != null) {
            service.getPlayer().setQueue(pendingQueue, pendingIndex);
            pendingQueue = null;
        }
    }

    @Override
    public void onServiceConnected(ComponentName name, IBinder binder) {
        service = ((PlayerService.LocalBinder) binder).getService();
        applyPending();
        callback.onPlayerConnected(service.getPlayer());
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        service = null;
        callback.onPlayerDisconnected();
    }
}
