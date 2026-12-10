package com.black.radiodj.ui;

import android.content.Context;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;

/** Penukaran keadaan player kepada teks yang dipaparkan. */
public final class PlayerText {

    private PlayerText() {
    }

    public static int stateLabelRes(MusicPlayerManager.PlayerState state) {
        if (state == null) return R.string.state_idle;
        switch (state) {
            case PREPARING: return R.string.state_preparing;
            case PLAYING: return R.string.state_playing;
            case PAUSED: return R.string.state_paused;
            case STOPPED: return R.string.state_stopped;
            default: return R.string.state_idle;
        }
    }

    public static int repeatLabelRes(MusicPlayerManager.RepeatMode mode) {
        switch (mode) {
            case ONE: return R.string.repeat_one;
            case ALL: return R.string.repeat_all;
            default: return R.string.repeat_off;
        }
    }

    public static String artistOf(Context context, AudioTrack track) {
        return track.artist.isEmpty() ? context.getString(R.string.unknown_artist) : track.artist;
    }
}
