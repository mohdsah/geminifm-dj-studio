package com.black.radiodj.music;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Pemain muzik berasaskan MediaPlayer. Semua panggilan mesti dibuat pada thread utama.
 * Dimiliki oleh PlayerService supaya muzik kekal berjalan apabila UI ditutup.
 */
public final class MusicPlayerManager
        implements MediaPlayer.OnPreparedListener,
        MediaPlayer.OnCompletionListener,
        MediaPlayer.OnErrorListener {

    public enum RepeatMode { OFF, ONE, ALL }

    public enum PlayerState { IDLE, PREPARING, PLAYING, PAUSED, STOPPED }

    public interface Listener {
        void onPlayerChanged();
        void onTrackFailed(AudioTrack track);
    }

    /**
     * Apabila aktif (enjin mixer berjalan), semua kawalan dan keadaan pemain dialihkan kepada mixer supaya
     * lagu dari Library, Playlist, Player, dashboard dan notifikasi turut disiarkan ke pelayan.
     */
    public interface BroadcastDelegate {
        boolean isActive();
        void setQueueAndPlay(List<AudioTrack> tracks, int startIndex);
        void play();
        void pause();
        void next();
        void previous();
        void stop();
        PlayerState state();
        int index();
        int positionMs();
        /** Sisipkan lagu selepas lagu semasa dalam giliran mixer. */
        void insertNext(AudioTrack track);
    }

    private volatile BroadcastDelegate delegate;

    private static final int PREVIOUS_RESTART_THRESHOLD_MS = 3000;

    private final Context appContext;
    private final AudioManager audioManager;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final List<AudioTrack> queue = new ArrayList<>();
    private final Deque<Integer> history = new ArrayDeque<>();
    private final Set<Integer> played = new HashSet<>();
    private final Random random = new Random();

    private MediaPlayer player;
    private AudioFocusRequest focusRequest;
    private int index = -1;
    private PlayerState state = PlayerState.IDLE;
    private boolean playWhenReady;
    private boolean prepared;
    private boolean resumeAfterFocusGain;
    private int consecutiveFailures;
    private RepeatMode repeatMode = RepeatMode.OFF;
    private boolean shuffle;

    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> {
        if (active() != null) {
            return; // mixer menguruskan fokus audio sendiri semasa mod siaran
        }
        if (change == AudioManager.AUDIOFOCUS_LOSS) {
            resumeAfterFocusGain = false;
            pause();
        } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
            resumeAfterFocusGain = (state == PlayerState.PLAYING);
            pause();
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            if (resumeAfterFocusGain) {
                resumeAfterFocusGain = false;
                play();
            }
        }
    };

    public MusicPlayerManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.audioManager = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    public void removeListener(Listener listener) {
        listeners.remove(listener);
    }

    public void setBroadcastDelegate(BroadcastDelegate d) {
        delegate = d;
    }

    private BroadcastDelegate active() {
        BroadcastDelegate d = delegate;
        return d != null && d.isActive() ? d : null;
    }

    /** Dipanggil oleh mixer apabila keadaan berubah, supaya UI pemain dikemas kini. */
    public void notifyDelegateChanged() {
        notifyListeners();
    }

    /**
     * Sisipkan lagu tepat selepas lagu semasa (untuk permintaan pendengar). Dalam mod siaran, mixer turut
     * menyisipkannya pada kedudukan yang sama kerana kedua-dua giliran sentiasa sepadan.
     */
    public void insertNext(AudioTrack track) {
        int at = Math.min(queue.size(), Math.max(0, getIndex() + 1));
        BroadcastDelegate d = active();
        queue.add(at, track);
        if (d != null) {
            d.insertNext(track);
        } else {
            // Mod tempatan: indeks yang disimpan untuk shuffle/sebelumnya tidak lagi sepadan; mulakan semula.
            history.clear();
            played.clear();
        }
        notifyListeners();
    }

    /** true jika MediaPlayer tempatan sedang memainkan lagu (bukan mixer). */
    public boolean isLocallyPlaying() {
        return state == PlayerState.PLAYING;
    }

    /** Indeks giliran pemain sendiri (bukan indeks mixer). */
    public int getLocalIndex() {
        return index;
    }

    /** Jeda MediaPlayer tempatan sahaja; tidak dialihkan kepada mixer. */
    public void pauseLocal() {
        playWhenReady = false;
        if (player != null && prepared && state == PlayerState.PLAYING) {
            player.pause();
            abandonFocus();
            setState(PlayerState.PAUSED);
        }
    }

    /** Gantikan queue dan mula memainkan lagu pada startIndex. */
    public void setQueue(List<AudioTrack> tracks, int startIndex) {
        releasePlayer();
        abandonFocus();
        queue.clear();
        queue.addAll(tracks);
        history.clear();
        played.clear();
        consecutiveFailures = 0;
        BroadcastDelegate d = active();
        if (d != null) {
            // Mod siaran: mixer memainkan giliran ini dan menghantarnya ke pelayan.
            index = queue.isEmpty() ? -1 : Math.max(0, Math.min(startIndex, queue.size() - 1));
            state = PlayerState.STOPPED;
            if (!queue.isEmpty()) {
                d.setQueueAndPlay(new ArrayList<>(queue), index);
            }
            notifyListeners();
            return;
        }
        if (queue.isEmpty()) {
            index = -1;
            setState(PlayerState.IDLE);
            return;
        }
        playWhenReady = true;
        loadIndex(Math.max(0, Math.min(startIndex, queue.size() - 1)));
    }

    public void play() {
        BroadcastDelegate d = active();
        if (d != null) {
            d.play();
            return;
        }
        if (index < 0) return;
        playWhenReady = true;
        if (player == null) {
            loadIndex(index);
        } else if (prepared) {
            startPlayback();
        } else {
            setState(PlayerState.PREPARING);
        }
    }

    public void pause() {
        BroadcastDelegate d = active();
        if (d != null) {
            d.pause();
            return;
        }
        pauseLocal();
    }

    public void togglePlayPause() {
        if (getState() == PlayerState.PLAYING) {
            pause();
        } else {
            play();
        }
    }

    public void stop() {
        BroadcastDelegate d = active();
        if (d != null) {
            d.stop();
            return;
        }
        stopInternal();
    }

    public void next() {
        BroadcastDelegate d = active();
        if (d != null) {
            d.next();
            return;
        }
        if (queue.isEmpty()) return;
        playWhenReady = true;
        if (!advance()) {
            stopInternal();
        }
    }

    public void previous() {
        BroadcastDelegate d = active();
        if (d != null) {
            d.previous();
            return;
        }
        if (index < 0) return;
        if (getPositionMs() > PREVIOUS_RESTART_THRESHOLD_MS) {
            seekTo(0);
            return;
        }
        playWhenReady = true;
        if (!history.isEmpty()) {
            loadIndex(history.pop());
        } else if (index > 0) {
            loadIndex(index - 1);
        } else {
            seekTo(0);
        }
    }

    public void seekTo(int positionMs) {
        if (active() != null) {
            return; // mixer tidak menyokong seek; abaikan semasa mod siaran
        }
        if (player == null || !prepared) return;
        int duration = player.getDuration();
        int target = Math.max(0, duration > 0 ? Math.min(positionMs, duration) : positionMs);
        player.seekTo(target);
    }

    public void cycleRepeatMode() {
        switch (repeatMode) {
            case OFF: repeatMode = RepeatMode.ONE; break;
            case ONE: repeatMode = RepeatMode.ALL; break;
            default: repeatMode = RepeatMode.OFF; break;
        }
        notifyListeners();
    }

    public void toggleShuffle() {
        shuffle = !shuffle;
        played.clear();
        if (index >= 0) played.add(index);
        notifyListeners();
    }

    public void release() {
        releasePlayer();
        abandonFocus();
        listeners.clear();
        queue.clear();
        history.clear();
        played.clear();
        index = -1;
        state = PlayerState.IDLE;
    }

    /** Salinan queue semasa untuk digunakan oleh mixer. */
    public List<AudioTrack> getQueue() {
        return new ArrayList<>(queue);
    }

    public AudioTrack getCurrentTrack() {
        int i = getIndex();
        return i >= 0 && i < queue.size() ? queue.get(i) : null;
    }

    public int getIndex() {
        BroadcastDelegate d = active();
        return d != null ? d.index() : index;
    }

    public int getQueueSize() { return queue.size(); }

    public PlayerState getState() {
        BroadcastDelegate d = active();
        return d != null ? d.state() : state;
    }

    public RepeatMode getRepeatMode() { return repeatMode; }

    public boolean isShuffle() { return shuffle; }

    public boolean isPlaying() { return getState() == PlayerState.PLAYING; }

    public int getPositionMs() {
        BroadcastDelegate d = active();
        if (d != null) {
            return d.positionMs();
        }
        if (player != null && prepared) {
            return player.getCurrentPosition();
        }
        return 0;
    }

    public int getDurationMs() {
        int i = getIndex();
        if (i < 0 || i >= queue.size()) return 0;
        if (active() == null && player != null && prepared) {
            int d = player.getDuration();
            if (d > 0) return d;
        }
        return (int) queue.get(i).durationMs;
    }

    private void loadIndex(int target) {
        releasePlayer();
        index = target;
        played.add(target);
        AudioTrack track = queue.get(target);
        prepared = false;
        setState(PlayerState.PREPARING);

        player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        player.setOnPreparedListener(this);
        player.setOnCompletionListener(this);
        player.setOnErrorListener(this);
        try {
            player.setDataSource(appContext, Uri.parse(track.uri));
            player.prepareAsync();
        } catch (IOException | IllegalArgumentException | SecurityException | IllegalStateException e) {
            onTrackFailed(track);
        }
    }

    private boolean advance() {
        int nextIndex = pickNextIndex();
        if (nextIndex < 0) return false;
        if (index >= 0) history.push(index);
        loadIndex(nextIndex);
        return true;
    }

    private int pickNextIndex() {
        int n = queue.size();
        if (n == 0) return -1;
        if (shuffle) {
            List<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (!played.contains(i)) candidates.add(i);
            }
            if (candidates.isEmpty()) {
                if (repeatMode != RepeatMode.ALL) return -1;
                played.clear();
                for (int i = 0; i < n; i++) candidates.add(i);
            }
            return candidates.get(random.nextInt(candidates.size()));
        }
        if (index + 1 < n) return index + 1;
        return repeatMode == RepeatMode.ALL ? 0 : -1;
    }

    private void onTrackFailed(AudioTrack track) {
        releasePlayer();
        consecutiveFailures++;
        for (Listener l : listeners) {
            l.onTrackFailed(track);
        }
        if (consecutiveFailures < queue.size() && advance()) {
            return;
        }
        consecutiveFailures = 0;
        stopInternal();
    }

    private void startPlayback() {
        if (requestFocus()) {
            player.start();
            setState(PlayerState.PLAYING);
        } else {
            playWhenReady = false;
            setState(PlayerState.PAUSED);
        }
    }

    private void stopInternal() {
        releasePlayer();
        playWhenReady = false;
        abandonFocus();
        setState(PlayerState.STOPPED);
    }

    private void releasePlayer() {
        prepared = false;
        if (player != null) {
            player.setOnPreparedListener(null);
            player.setOnCompletionListener(null);
            player.setOnErrorListener(null);
            player.release();
            player = null;
        }
    }

    private boolean requestFocus() {
        if (focusRequest == null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setOnAudioFocusChangeListener(focusListener)
                    .build();
        }
        return audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    private void abandonFocus() {
        if (focusRequest != null) {
            audioManager.abandonAudioFocusRequest(focusRequest);
        }
    }

    private void setState(PlayerState newState) {
        if (state != newState) {
            state = newState;
            notifyListeners();
        }
    }

    private void notifyListeners() {
        for (Listener l : listeners) {
            l.onPlayerChanged();
        }
    }

    @Override
    public void onPrepared(MediaPlayer mp) {
        prepared = true;
        consecutiveFailures = 0;
        if (playWhenReady) {
            startPlayback();
        } else {
            setState(PlayerState.PAUSED);
        }
    }

    @Override
    public void onCompletion(MediaPlayer mp) {
        if (repeatMode == RepeatMode.ONE) {
            mp.seekTo(0);
            mp.start();
            return;
        }
        playWhenReady = true;
        if (!advance()) {
            stopInternal();
        }
    }

    @Override
    public boolean onError(MediaPlayer mp, int what, int extra) {
        if (index >= 0) {
            onTrackFailed(queue.get(index));
        }
        return true;
    }
}
