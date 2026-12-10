package com.black.radiodj.request;

import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjRequestQueue;

import java.util.Map;

/**
 * Keputusan tulen (tiada Android) untuk satu request pendengar: terima, tolak atau turunkan taraf.
 * Mixer sebenar dihubungkan melalui {@link Target}.
 */
public final class RequestDispatcher {

    /** Apa yang diperlukan daripada AutoDJ/mixer. Dipanggil pada thread utama. */
    public interface Target {
        boolean isAutoDjActive();

        /** Masukkan ke giliran: dimainkan selepas lagu semasa. */
        AutoDjRequestQueue.Result queueNext(AudioTrack track);

        /** Tukar serta-merta kepada lagu ini. */
        AutoDjRequestQueue.Result playNow(AudioTrack track);
    }

    public static final class Outcome {
        /** true = diterima (dimainkan atau menunggu giliran); false = ditolak. */
        public final boolean accepted;
        /** Kod ringkas (dihantar ke Worker): queued, now, downgraded, atau sebab penolakan. */
        public final String reason;

        Outcome(boolean accepted, String reason) {
            this.accepted = accepted;
            this.reason = reason;
        }
    }

    private long lastImmediateAt = Long.MIN_VALUE / 2;

    /**
     * @param songsById lagu dalam senarai AutoDJ SEMASA (ID -> lagu); lagu di luar senarai ditolak
     * @param allowNow  DJ membenarkan pendengar menukar lagu serta-merta
     * @param minGapMs  jarak minimum antara dua pertukaran serta-merta
     */
    public Outcome handle(RemoteRequest request, Map<String, AudioTrack> songsById, Target target,
                          boolean allowNow, long minGapMs, long nowMs) {
        if (!target.isAutoDjActive()) {
            return new Outcome(false, "autodj_off");
        }
        AudioTrack track = songsById.get(request.songId);
        if (track == null) {
            return new Outcome(false, "not_in_list");
        }

        boolean immediate = request.wantsNow() && allowNow && nowMs - lastImmediateAt >= minGapMs;
        AutoDjRequestQueue.Result r = immediate ? target.playNow(track) : target.queueNext(track);

        switch (r) {
            case PLAYING_NOW:
                lastImmediateAt = nowMs;
                return new Outcome(true, "now");
            case QUEUED:
                if (immediate) {
                    // Diminta serta-merta tetapi mixer hanya dapat menyimpannya (contoh muzik dijeda).
                    return new Outcome(true, "downgraded");
                }
                return new Outcome(true, request.wantsNow() ? "downgraded" : "queued");
            case ALREADY_PLAYING:
                return new Outcome(false, "already_playing");
            case DUPLICATE:
                return new Outcome(false, "duplicate");
            case FULL:
                return new Outcome(false, "full");
            case UNPLAYABLE:
                return new Outcome(false, "unplayable");
            default:
                return new Outcome(false, "autodj_off");
        }
    }
}
