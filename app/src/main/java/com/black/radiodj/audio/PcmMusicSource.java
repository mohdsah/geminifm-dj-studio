package com.black.radiodj.audio;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;
import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Mendekod fail audio (MP3 dan format lain yang disokong Android) kepada PCM stereo 16-bit
 * pada 44100 Hz menggunakan MediaExtractor dan MediaCodec. Berjalan pada thread khusus.
 * Tiada seek: sumber hanya boleh dimainkan dari awal hingga akhir.
 *
 * Crossfade (pilihan, untuk AutoDJ): bila {@link #setCrossfade} ditetapkan, penghujung setiap lagu (sepanjang
 * tempoh crossfade) ditahan dalam {@link CrossfadeTail}. Apabila lagu tamat, lagu seterusnya dibuka pada thread
 * yang sama dan dicampur dengan penghujung lagu lama (kuasa sama), tanpa memulakan semula sumber, jadi tiada
 * jeda senyap. Lagu yang lebih pendek daripada tempoh crossfade disambung tanpa jeda tetapi tanpa pertindihan.
 * Jika lagu seterusnya tidak dapat dibuka, kembali kepada kelakuan biasa (onTrackEnded).
 */
public final class PcmMusicSource {

    public interface Listener {
        void onTrackEnded();
        void onTrackError(String message);
    }

    /** Hos crossfade (pengawal mixer). Kedua-dua kaedah dipanggil pada thread utama. */
    public interface CrossfadeHost {
        /** Trek seterusnya tanpa mengubah keadaan, atau null jika tiada (contoh AutoDJ perlu merancang semula). */
        Uri peekNext();

        /** Umumkan peralihan ke trek yang dipeek tadi. @return false jika keadaan sudah berubah. */
        boolean commitAdvance(Uri expected);
    }

    private static final long TIMEOUT_US = 10_000L;
    private static final long MAIN_CALL_TIMEOUT_MS = 2000L;
    private static final short[] STOPPED = new short[0];

    private final Context context;
    private final AudioBuffer output;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Thread thread;
    private volatile boolean running;
    private volatile boolean paused;
    private volatile long positionMs;
    private volatile int crossfadeMs;
    private volatile CrossfadeHost crossfadeHost;

    public PcmMusicSource(Context context, AudioBuffer output, Listener listener) {
        this.context = context.getApplicationContext();
        this.output = output;
        this.listener = listener;
    }

    /** Tetapkan crossfade untuk lagu yang akan dimulakan. ms <= 0 atau host null = mati. */
    public void setCrossfade(int ms, CrossfadeHost host) {
        crossfadeMs = Math.max(0, ms);
        crossfadeHost = host;
    }

    public synchronized void start(Uri uri) {
        stop();
        output.reopen();
        output.clear();
        positionMs = 0L;
        paused = false;
        running = true;
        thread = new Thread(() -> decodeLoop(uri), "dj-music-decoder");
        thread.start();
    }

    public void setPaused(boolean value) {
        paused = value;
    }

    public synchronized void stop() {
        running = false;
        output.close();
        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
        output.reopen();
        output.clear();
    }

    public long getPositionMs() {
        return positionMs;
    }

    // ---------- Gelung utama ----------

    private void decodeLoop(Uri uri) {
        Decoder cur = null;
        try {
            final int fadeMs = crossfadeMs;
            final CrossfadeHost host = crossfadeHost;
            final boolean crossfade = fadeMs > 0 && host != null;
            final int fadeFrames = crossfade ? (int) ((long) fadeMs * AudioMixerEngine.SAMPLE_RATE / 1000L) : 0;
            final CrossfadeTail tail = new CrossfadeTail(fadeFrames * 2);

            cur = new Decoder(uri);
            while (running) {
                if (!pump(cur, tail)) {
                    return; // dihentikan
                }
                if (!crossfade) {
                    finishTrack(tail);
                    return;
                }
                // Lagu tamat: sediakan lagu seterusnya tanpa jeda.
                final Uri next = callOnMain(host::peekNext);
                if (next == null) {
                    finishTrack(tail);
                    return;
                }
                Decoder nxt;
                try {
                    nxt = new Decoder(next);
                } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException e) {
                    finishTrack(tail); // pengawal akan mencuba lagu itu secara biasa dan melaporkan ralat sebenar
                    return;
                }
                final Boolean advanced = callOnMain(() -> host.commitAdvance(next));
                if (advanced == null || !advanced) {
                    nxt.close();
                    finishTrack(tail);
                    return;
                }
                cur.close();
                cur = nxt;
                boolean shortNext = nxt.durationUs > 0 && nxt.durationUs < 2L * fadeMs * 1000L;
                int overlapFrames = tail.isFull() && !shortNext ? tail.size() / 2 : 0;
                if (overlapFrames == 0) {
                    short[] rest = tail.drain();
                    if (rest.length > 0 && !output.writeBlocking(rest, 0, rest.length)) {
                        return;
                    }
                } else if (!crossfadeInto(tail, nxt, overlapFrames)) {
                    return;
                }
            }
        } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException e) {
            fail(e.getMessage() != null ? e.getMessage() : "Fail audio tidak dapat didekod");
        } finally {
            if (cur != null) {
                cur.close();
            }
        }
    }

    /** Dekod lagu semasa ke output melalui garis lengah. @return true jika tamat, false jika dihentikan. */
    private boolean pump(Decoder cur, CrossfadeTail tail) throws IOException {
        while (true) {
            short[] chunk = nextChunk(cur);
            if (chunk == STOPPED) {
                return false;
            }
            if (chunk == null) {
                return true;
            }
            short[] out = tail.push(chunk);
            if (out.length > 0 && !output.writeBlocking(out, 0, out.length)) {
                return false;
            }
            positionMs = cur.positionMs;
        }
    }

    /** Campur penghujung lagu lama (dalam tail) dengan permulaan lagu baharu. @return false jika dihentikan. */
    private boolean crossfadeInto(CrossfadeTail tail, Decoder nxt, int overlapFrames) throws IOException {
        int done = 0;
        short[] leftover = null;
        boolean nextEnded = false;
        while (done < overlapFrames) {
            short[] chunk = nextChunk(nxt);
            if (chunk == STOPPED) {
                return false;
            }
            if (chunk == null) {
                nextEnded = true;
                break;
            }
            int frames = chunk.length / 2;
            int take = Math.min(frames, overlapFrames - done);
            short[] mixed = tail.mixIn(chunk, take, done, overlapFrames);
            if (!output.writeBlocking(mixed, 0, mixed.length)) {
                return false;
            }
            done += take;
            positionMs = nxt.positionMs;
            if (take < frames) {
                leftover = Arrays.copyOfRange(chunk, take * 2, chunk.length);
            }
        }
        if (nextEnded && done < overlapFrames) {
            short[] rest = tail.fadeOutFrom(done, overlapFrames);
            if (rest.length > 0 && !output.writeBlocking(rest, 0, rest.length)) {
                return false;
            }
        }
        tail.clear();
        if (leftover != null) {
            short[] out = tail.push(leftover);
            if (out.length > 0 && !output.writeBlocking(out, 0, out.length)) {
                return false;
            }
        }
        return true;
    }

    /** Tulis sisa garis lengah dan laporkan lagu tamat (kelakuan biasa tanpa crossfade). */
    private void finishTrack(CrossfadeTail tail) {
        short[] rest = tail.drain();
        if (rest.length > 0 && !output.writeBlocking(rest, 0, rest.length)) {
            return;
        }
        if (running) {
            running = false;
            listener.onTrackEnded();
        }
    }

    /** Menunggu semasa dijeda. @return STOPPED jika dihentikan, null jika tamat, selain itu data PCM. */
    private short[] nextChunk(Decoder d) throws IOException {
        while (running && paused) {
            sleepQuietly(20);
        }
        if (!running) {
            return STOPPED;
        }
        return d.next();
    }

    /** Jalankan tugas pada thread utama dan tunggu hasilnya; null jika tamat masa atau sumber dihentikan. */
    private <T> T callOnMain(Callable<T> task) {
        final AtomicReference<T> result = new AtomicReference<>();
        final AtomicBoolean cancelled = new AtomicBoolean();
        final CountDownLatch done = new CountDownLatch(1);
        mainHandler.post(() -> {
            if (!cancelled.get()) {
                try {
                    result.set(task.call());
                } catch (Exception ignored) {
                    // hasil null = tiada crossfade
                }
            }
            done.countDown();
        });
        long deadline = System.nanoTime() + MAIN_CALL_TIMEOUT_MS * 1_000_000L;
        try {
            // Jangan menyekat stop() yang menunggu thread ini daripada thread utama: periksa running kerap.
            while (!done.await(50, TimeUnit.MILLISECONDS)) {
                if (!running || System.nanoTime() > deadline) {
                    cancelled.set(true);
                    return null;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            cancelled.set(true);
            return null;
        }
        return result.get();
    }

    private void fail(String message) {
        if (running) {
            running = false;
            listener.onTrackError(message);
        }
    }

    // ---------- Pendekod satu fail ----------

    private final class Decoder {
        private final MediaExtractor extractor = new MediaExtractor();
        private MediaCodec codec;
        private int sampleRate;
        private int channels;
        private int encoding = AudioFormat.ENCODING_PCM_16BIT;
        private Resampler resampler;
        private boolean inputDone;
        private boolean outputDone;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        volatile long positionMs;
        /** Tempoh dalam mikrosaat, atau -1 jika tidak diketahui. */
        long durationUs = -1L;

        Decoder(Uri uri) throws IOException {
            try {
                extractor.setDataSource(context, uri, null);
                int trackIndex = findAudioTrack(extractor);
                if (trackIndex < 0) {
                    throw new IOException("Fail tidak mempunyai trek audio");
                }
                extractor.selectTrack(trackIndex);
                MediaFormat format = extractor.getTrackFormat(trackIndex);
                if (format.containsKey(MediaFormat.KEY_DURATION)) {
                    durationUs = format.getLong(MediaFormat.KEY_DURATION);
                }
                sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                resampler = new Resampler(sampleRate);
                codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
                codec.configure(format, null, null, 0);
                codec.start();
            } catch (IOException | RuntimeException e) {
                close();
                throw e;
            }
        }

        /** @return sampel PCM stereo 44.1 kHz, null jika tamat, STOPPED jika sumber dihentikan. */
        short[] next() throws IOException {
            while (running && !outputDone) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIndex >= 0) {
                        ByteBuffer in = codec.getInputBuffer(inIndex);
                        if (in == null) {
                            throw new IOException("Buffer input decoder tidak tersedia");
                        }
                        int size = extractor.readSampleData(in, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            codec.queueInputBuffer(inIndex, 0, size, extractor.getSampleTime(), 0);
                            extractor.advance();
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat f = codec.getOutputFormat();
                    sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    encoding = f.containsKey(MediaFormat.KEY_PCM_ENCODING)
                            ? f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            : AudioFormat.ENCODING_PCM_16BIT;
                    resampler = new Resampler(sampleRate);
                } else if (outIndex >= 0) {
                    short[] result = null;
                    if (info.size > 0) {
                        ByteBuffer out = codec.getOutputBuffer(outIndex);
                        if (out == null) {
                            codec.releaseOutputBuffer(outIndex, false);
                            throw new IOException("Buffer output decoder tidak tersedia");
                        }
                        out.position(info.offset);
                        out.limit(info.offset + info.size);
                        short[] stereo = toStereo(toShortPcm(out, encoding), channels);
                        result = resampler.process(stereo);
                        positionMs = info.presentationTimeUs / 1000L;
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                    if (result != null && result.length > 0) {
                        return result;
                    }
                }
            }
            return outputDone ? null : STOPPED;
        }

        void close() {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (IllegalStateException ignored) {
                    // Belum sempat bermula.
                }
                codec.release();
                codec = null;
            }
            extractor.release();
        }
    }

    private static int findAudioTrack(MediaExtractor extractor) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            String mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith("audio/")) {
                return i;
            }
        }
        return -1;
    }

    private static short[] toShortPcm(ByteBuffer buf, int encoding) throws IOException {
        buf.order(ByteOrder.nativeOrder());
        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            FloatBuffer fb = buf.asFloatBuffer();
            short[] s = new short[fb.remaining()];
            for (int i = 0; i < s.length; i++) {
                float v = fb.get(i) * 32767f;
                s[i] = (short) Math.round(Math.max(-32768f, Math.min(32767f, v)));
            }
            return s;
        }
        if (encoding == AudioFormat.ENCODING_PCM_16BIT) {
            ShortBuffer sb = buf.asShortBuffer();
            short[] s = new short[sb.remaining()];
            sb.get(s);
            return s;
        }
        throw new IOException("Format PCM tidak disokong");
    }

    /** Tukar kepada stereo: mono digandakan, lebih dua saluran diambil dua pertama. */
    private static short[] toStereo(short[] pcm, int channels) {
        if (channels <= 0) {
            return new short[0];
        }
        int frames = pcm.length / channels;
        short[] out = new short[frames * 2];
        for (int f = 0; f < frames; f++) {
            int base = f * channels;
            short left = pcm[base];
            short right = channels > 1 ? pcm[base + 1] : left;
            out[2 * f] = left;
            out[2 * f + 1] = right;
        }
        return out;
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Resampling linear stereo secara penstriman ke AudioMixerEngine.SAMPLE_RATE. */
    private static final class Resampler {
        private final double step;
        private short[] window = new short[0];
        private int frames;
        private double t;

        Resampler(int inputRate) {
            this.step = (double) inputRate / AudioMixerEngine.SAMPLE_RATE;
        }

        short[] process(short[] in) {
            int inFrames = in.length / 2;
            short[] merged = new short[(frames + inFrames) * 2];
            System.arraycopy(window, 0, merged, 0, frames * 2);
            System.arraycopy(in, 0, merged, frames * 2, inFrames * 2);
            window = merged;
            frames += inFrames;

            short[] out = new short[((int) (frames / step) + 2) * 2];
            int o = 0;
            while (t + 1 < frames) {
                int i = (int) t;
                double f = t - i;
                out[o++] = lerp(window[2 * i], window[2 * i + 2], f);
                out[o++] = lerp(window[2 * i + 1], window[2 * i + 3], f);
                t += step;
            }
            int drop = (int) t;
            if (drop > 0) {
                int keep = Math.max(0, frames - drop);
                short[] rest = new short[keep * 2];
                System.arraycopy(window, drop * 2, rest, 0, keep * 2);
                window = rest;
                frames = keep;
                t -= drop;
            }
            return Arrays.copyOf(out, o);
        }

        private static short lerp(short a, short b, double f) {
            return (short) Math.round(a + (b - a) * f);
        }
    }
}
