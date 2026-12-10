package com.black.radiodj.service;

import android.content.Context;

import com.black.radiodj.R;
import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AutoDjRunState;
import com.black.radiodj.streaming.ServerConfig;
import com.black.radiodj.streaming.ServerManager;
import com.black.radiodj.streaming.StreamingEngine;

/**
 * Memulakan siaran LIVE daripada pelayan aktif menggunakan Master PCM mixer. Digunakan oleh skrin Live
 * dan skrin DJ Mixer supaya kelakuannya sama. Mesti dipanggil pada thread utama.
 */
public final class LiveSessionStarter {

    private LiveSessionStarter() {
    }

    /**
     * @param autoPlayMusic jika true dan ada giliran lagu, muzik dimulakan supaya strim tidak senyap.
     * @return mesej ralat untuk dipaparkan, atau null jika siaran dimulakan (atau sudah berjalan).
     */
    public static String start(Context context, AudioMixerController mixer, StreamingEngine streaming,
                               boolean autoPlayMusic) {
        if (mixer == null || streaming == null) {
            return context.getString(R.string.state_disconnected);
        }
        if (streaming.isBusy()) {
            return null;
        }
        ServerConfig server = new ServerManager(context).getActive();
        if (server == null) {
            return context.getString(R.string.live_no_server);
        }
        String error = server.validate();
        if (error != null) {
            return error;
        }
        PlayerConnection.startServiceForeground(context);
        if (!mixer.isEngineRunning() && !mixer.startEngine()) {
            return context.getString(R.string.engine_start_failed);
        }
        String configError = streaming.setConfig(server.toStreamingConfig());
        if (configError != null) {
            return configError;
        }
        if (autoPlayMusic && !mixer.isMusicPlaying() && mixer.hasMusicQueue()) {
            mixer.playMusic();
        }
        // Ingat bahawa siaran dikehendaki: AutoDJ yang disambung semula akan menyiarkan ke pelayan dan pemantau
        // servis mencuba semula jika sambungan gagal. Dipadam apabila pengguna menghentikan siaran.
        AutoDjRunState.get(context).setLive(true);
        streaming.startStreaming(mixer.getEngine());
        return null;
    }
}
