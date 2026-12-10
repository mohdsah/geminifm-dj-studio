package com.black.radiodj.service;

import android.content.Context;

import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.music.AutoDjRunState;
import com.black.radiodj.streaming.StreamingEngine;

/**
 * Sambung semula AutoDJ daripada niat yang disimpan (selepas telefon dihidupkan semula atau servis dimatikan).
 * Mesti dipanggil pada thread utama di dalam PlayerService.
 */
public final class AutoDjResumer {

    private AutoDjResumer() {
    }

    /**
     * @return mesej ralat untuk dipaparkan, atau null jika tiada apa perlu dilakukan atau AutoDJ bermula.
     */
    public static String resume(Context context, AudioMixerController mixer, StreamingEngine streaming) {
        AutoDjRunState state = AutoDjRunState.get(context);
        AutoDjRunState.Config cfg = state.load();
        if (cfg == null || mixer.isAutoDjActive()) {
            return null;
        }
        if (cfg.source.songs(context).isEmpty()) {
            state.clear();
            return "AutoDJ tidak disambung semula: tiada lagu dalam sumber";
        }
        if (!mixer.isEngineRunning() && !mixer.startEngine()) {
            return "AutoDJ tidak dapat disambung semula: audio engine gagal";
        }
        if (state.isLive()) {
            // Jika gagal (contoh tiada rangkaian atau DJ sedang siaran), AutoDJ tetap bermula secara setempat dan
            // pemantau servis mencuba semula siaran.
            LiveSessionStarter.start(context, mixer, streaming, false);
        }
        int planned = mixer.startAutoDj(cfg.source, cfg.options, cfg.crossfadeMs);
        return planned == 0 ? "AutoDJ tidak disambung semula: tiada lagu dalam sumber" : null;
    }
}
