package com.black.radiodj.audio;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Process;

/**
 * Enjin mixing sebenar: menjumlahkan PCM muzik dan PCM mikrofon, menggunakan volume dan mute,
 * dan menulis hasilnya ke AudioTrack (monitor tempatan) serta ke tap output (untuk strim).
 *
 * Mikrofon: penapis high-pass dan noise gate (MicProcessor) serta penyuap anti-putus (MicFeed).
 * Campuran akhir menggunakan soft clipper (SoftClipper), bukan limiter yang menurunkan gain keseluruhan, supaya
 * lagu tidak menjadi perlahan apabila mikrofon menambah puncak.
 * Monitor tempatan boleh dimatikan (volume AudioTrack 0) tanpa menjejaskan strim atau pengawalan masa.
 */
public final class AudioMixerEngine {

    public static final int SAMPLE_RATE = 44100;
    public static final int CHANNELS = 2;
    public static final int CHUNK_FRAMES = 1024;

    private static final float FULL_SCALE = SoftClipper.FULL_SCALE;

    public enum State { STOPPED, RUNNING, ERROR }

    private volatile State state = State.STOPPED;
    private volatile boolean running;
    private Thread thread;
    private AudioTrack output;

    private volatile AudioBuffer musicInput;
    private volatile AudioBuffer micInput;

    private volatile float musicVolume = 0.8f;
    private volatile float micVolume = 0.8f;
    private volatile float masterVolume = 0.9f;
    private volatile boolean musicMuted;
    private volatile boolean micMuted;
    private volatile boolean masterMuted;
    private volatile boolean micEnabled;
    private volatile AudioBuffer outputTap;

    private final AudioLevelMeter musicMeter = new AudioLevelMeter();
    private final AudioLevelMeter micMeter = new AudioLevelMeter();
    private final AudioLevelMeter masterMeter = new AudioLevelMeter();

    /** Diakses hanya oleh thread mixer. */
    private final MicProcessor micProcessor = new MicProcessor(SAMPLE_RATE);
    private final MicFeed micFeed = new MicFeed(CHUNK_FRAMES);
    private boolean monitorApplied = true;

    private volatile boolean micGateEnabled = true;
    private volatile boolean monitorEnabled = true;
    private volatile boolean micResetRequested;

    public void setInputs(AudioBuffer music, AudioBuffer mic) {
        musicInput = music;
        micInput = mic;
    }

    public synchronized boolean start() {
        if (running) {
            return true;
        }
        int minBuffer = AudioTrack.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer <= 0) {
            state = State.ERROR;
            return false;
        }
        try {
            output = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuffer, CHUNK_FRAMES * CHANNELS * 2 * 4))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
        } catch (UnsupportedOperationException | IllegalArgumentException e) {
            output = null;
            state = State.ERROR;
            return false;
        }
        if (output.getState() != AudioTrack.STATE_INITIALIZED) {
            output.release();
            output = null;
            state = State.ERROR;
            return false;
        }
        micProcessor.reset();
        micFeed.reset();
        monitorApplied = monitorEnabled;
        output.setVolume(monitorEnabled ? 1f : 0f);
        running = true;
        state = State.RUNNING;
        thread = new Thread(this::runLoop, "dj-mixer");
        thread.start();
        return true;
    }

    public synchronized void stop() {
        running = false;
        if (output != null) {
            try {
                output.stop();
            } catch (IllegalStateException ignored) {
                // Sudah berhenti.
            }
        }
        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
        if (output != null) {
            output.release();
            output = null;
        }
        state = State.STOPPED;
        musicMeter.reset();
        micMeter.reset();
        masterMeter.reset();
    }

    private void runLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        short[] music = new short[CHUNK_FRAMES * CHANNELS];
        short[] mic = new short[CHUNK_FRAMES];
        short[] mix = new short[CHUNK_FRAMES * CHANNELS];
        output.play();
        while (running) {
            AudioBuffer m = musicInput;
            AudioBuffer c = micInput;
            int musicRead = m == null ? 0 : m.read(music, 0, music.length);
            for (int i = musicRead; i < music.length; i++) {
                music[i] = 0;
            }
            if (micResetRequested) {
                micResetRequested = false;
                micFeed.reset();
                micProcessor.reset();
            }
            // Penyuap anti-putus: sentiasa menggunakan data mikrofon supaya penimbal tidak bertambah.
            micFeed.fill(c, mic);
            boolean monitor = monitorEnabled;
            if (monitor != monitorApplied) {
                output.setVolume(monitor ? 1f : 0f);
                monitorApplied = monitor;
            }
            mixChunk(music, mic, mix);
            int written = output.write(mix, 0, mix.length, AudioTrack.WRITE_BLOCKING);
            AudioBuffer tap = outputTap;
            if (tap != null) {
                tap.writeDropOldest(mix, 0, mix.length);
            }
            if (written < 0) {
                running = false;
                state = State.ERROR;
            }
        }
    }

    /** Campur satu chunk: (muzik x gain muzik + mikrofon x gain mikrofon) x master, kemudian limiter. */
    private void mixChunk(short[] music, short[] mic, short[] mix) {
        float musicGain = musicMuted ? 0f : musicVolume;
        float micGain = (micEnabled && !micMuted) ? micVolume : 0f;
        float masterGain = masterMuted ? 0f : masterVolume;
        micProcessor.setGateEnabled(micGateEnabled);
        float musicPeak = 0f;
        float micPeak = 0f;
        float outPeak = 0f;

        for (int f = 0; f < CHUNK_FRAMES; f++) {
            float rawL = music[2 * f];
            float rawR = music[2 * f + 1];
            float rawM = mic[f];
            musicPeak = Math.max(musicPeak, Math.max(Math.abs(rawL), Math.abs(rawR)));
            micPeak = Math.max(micPeak, Math.abs(rawM));

            // Mikrofon: high-pass + noise gate (sentiasa diproses supaya keadaan penapis berterusan).
            float voice = micProcessor.process(rawM);

            float l = (rawL * musicGain + voice * micGain) * masterGain;
            float r = (rawR * musicGain + voice * micGain) * masterGain;

            // Soft clipper: lagu di bawah lutut tidak diubah, jadi tiada penurunan gain apabila mikrofon hidup.
            l = SoftClipper.clip(l);
            r = SoftClipper.clip(r);

            mix[2 * f] = toShort(l);
            mix[2 * f + 1] = toShort(r);
            outPeak = Math.max(outPeak, Math.max(Math.abs(l), Math.abs(r)));
        }
        musicMeter.update(musicPeak / FULL_SCALE);
        micMeter.update(micPeak / FULL_SCALE);
        masterMeter.update(outPeak / FULL_SCALE);
    }

    private static short toShort(float v) {
        return (short) Math.round(Math.max(-32768f, Math.min(FULL_SCALE, v)));
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    public void setMusicVolume(float v) { musicVolume = clamp01(v); }
    public void setMicVolume(float v) { micVolume = clamp01(v); }
    public void setMasterVolume(float v) { masterVolume = clamp01(v); }
    public void setMusicMuted(boolean muted) { musicMuted = muted; }
    public void setMicMuted(boolean muted) { micMuted = muted; }
    public void setMasterMuted(boolean muted) { masterMuted = muted; }
    public void setMicEnabled(boolean enabled) {
        if (enabled && !micEnabled) {
            micResetRequested = true; // mulakan penapis dan penyuap dari keadaan bersih
        }
        micEnabled = enabled;
    }

    public void setMicGateEnabled(boolean enabled) { micGateEnabled = enabled; }
    public boolean isMicGateEnabled() { return micGateEnabled; }
    /** true jika gate sedang membenarkan suara lalu (atau gate dimatikan). */
    /** Monitor tempatan (pembesar suara/fon telinga). Mematikannya tidak menjejaskan strim. */
    public void setMonitorEnabled(boolean enabled) { monitorEnabled = enabled; }
    public boolean isMonitorEnabled() { return monitorEnabled; }

    /** Titik capaian Master PCM Output untuk encoder. Null untuk menutup. Tidak menjejaskan mixing. */
    public void setOutputTap(AudioBuffer tap) { outputTap = tap; }

    public float getMusicVolume() { return musicVolume; }
    public float getMicVolume() { return micVolume; }
    public float getMasterVolume() { return masterVolume; }
    public boolean isMusicMuted() { return musicMuted; }
    public boolean isMicMuted() { return micMuted; }
    public boolean isMasterMuted() { return masterMuted; }
    public float getMusicLevel() { return musicMeter.getLevel(); }
    public float getMicLevel() { return micMeter.getLevel(); }
    public float getMasterLevel() { return masterMeter.getLevel(); }

    public State getState() { return state; }
    public boolean isRunning() { return running; }
}
