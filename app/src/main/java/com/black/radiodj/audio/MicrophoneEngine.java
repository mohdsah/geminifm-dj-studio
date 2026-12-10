package com.black.radiodj.audio;

import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.NoiseSuppressor;
import android.media.MediaRecorder;

/**
 * Menangkap mikrofon menggunakan AudioRecord pada thread khusus.
 * Sampel mono 16-bit dihantar ke AudioBuffer. Kegagalan dilaporkan sebagai mesej, bukan crash.
 */
public final class MicrophoneEngine {

    public static final int SAMPLE_RATE = AudioMixerEngine.SAMPLE_RATE;
    private static final int CHUNK = 512;

    private AudioRecord record;
    private NoiseSuppressor noiseSuppressor;
    private AcousticEchoCanceler echoCanceler;
    private Thread thread;
    private volatile boolean running;
    private AudioBuffer output;

    /**
     * Mula rakaman.
     * @return null jika berjaya, atau mesej ralat dalam Bahasa Melayu.
     */
    public synchronized String start(AudioBuffer out) {
        if (running) {
            return null;
        }
        int minBuffer = AudioRecord.getMinBufferSize(SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (minBuffer <= 0) {
            return "Konfigurasi mikrofon tidak disokong";
        }
        try {
            record = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    Math.max(minBuffer, CHUNK * 2 * 4));
        } catch (IllegalArgumentException | SecurityException e) {
            record = null;
            return "Mikrofon tidak dapat dibuka";
        }
        if (record.getState() != AudioRecord.STATE_INITIALIZED) {
            record.release();
            record = null;
            return "Mikrofon tidak dapat dimulakan";
        }
        try {
            record.startRecording();
        } catch (IllegalStateException | SecurityException e) {
            record.release();
            record = null;
            return "Mikrofon tidak dapat dimulakan";
        }
        attachEffects(record.getAudioSessionId());
        output = out;
        running = true;
        thread = new Thread(this::captureLoop, "dj-mic-capture");
        thread.start();
        return null;
    }

    private void captureLoop() {
        short[] buf = new short[CHUNK];
        while (running) {
            int n = record.read(buf, 0, CHUNK);
            if (n > 0) {
                output.writeDropOldest(buf, 0, n);
            } else if (n < 0) {
                running = false;
            }
        }
    }

    public synchronized void stop() {
        running = false;
        if (record != null) {
            try {
                record.stop();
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
        releaseEffects();
        if (record != null) {
            record.release();
            record = null;
        }
    }

    /**
     * Peredam bising dan pembatal gema perkakasan jika peranti menyediakannya. Kegagalan diabaikan: ini hanya
     * penambahbaikan, rakaman tetap berfungsi tanpanya (pemprosesan perisian dalam mixer sentiasa digunakan).
     */
    private void attachEffects(int sessionId) {
        try {
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = NoiseSuppressor.create(sessionId);
                if (noiseSuppressor != null) {
                    noiseSuppressor.setEnabled(true);
                }
            }
        } catch (RuntimeException ignored) {
            noiseSuppressor = null;
        }
        try {
            if (AcousticEchoCanceler.isAvailable()) {
                echoCanceler = AcousticEchoCanceler.create(sessionId);
                if (echoCanceler != null) {
                    echoCanceler.setEnabled(true);
                }
            }
        } catch (RuntimeException ignored) {
            echoCanceler = null;
        }
    }

    private void releaseEffects() {
        if (noiseSuppressor != null) {
            try {
                noiseSuppressor.release();
            } catch (RuntimeException ignored) {
                // sudah dilepaskan
            }
            noiseSuppressor = null;
        }
        if (echoCanceler != null) {
            try {
                echoCanceler.release();
            } catch (RuntimeException ignored) {
                // sudah dilepaskan
            }
            echoCanceler = null;
        }
    }

    public boolean isRunning() {
        return running;
    }
}
