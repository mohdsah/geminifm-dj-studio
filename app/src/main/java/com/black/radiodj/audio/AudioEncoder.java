package com.black.radiodj.audio;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Encoder AAC-LC menggunakan MediaCodec. Output dibungkus dengan header ADTS supaya setiap paket
 * ialah satu frame ADTS yang boleh didekod sendiri.
 */
public final class AudioEncoder {

    public static final String MIME_AAC = "audio/mp4a-latm";

    public interface Output {
        void onEncodedPacket(byte[] packet);
        void onEncoderError(String message);
    }

    private static final int CHUNK_FRAMES = AudioMixerEngine.CHUNK_FRAMES;
    private static final long TIMEOUT_US = 10_000L;
    private static final int MAX_EOS_ATTEMPTS = 200;
    private static final int[] SAMPLE_RATES = {
            96000, 88200, 64000, 48000, 44100, 32000, 24000, 22050, 16000, 12000, 11025, 8000
    };

    private final int sampleRate;
    private final int channels;
    private final int bitrateBps;
    private final AudioBuffer input;
    private final Output output;

    private MediaCodec codec;
    private Thread thread;
    private volatile boolean running;
    private long framesSubmitted;

    public AudioEncoder(int sampleRate, int channels, int bitrateBps, AudioBuffer input, Output output) {
        this.sampleRate = sampleRate;
        this.channels = channels;
        this.bitrateBps = bitrateBps;
        this.input = input;
        this.output = output;
    }

    public synchronized String start() {
        if (running) {
            return null;
        }
        if (channels != 1 && channels != 2) {
            return "Saluran mesti 1 (mono) atau 2 (stereo)";
        }
        if (frequencyIndex(sampleRate) < 0) {
            return "Kadar sampel tidak disokong untuk ADTS";
        }
        try {
            MediaFormat format = MediaFormat.createAudioFormat(MIME_AAC, sampleRate, channels);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(16384, CHUNK_FRAMES * channels * 4));
            codec = MediaCodec.createEncoderByType(MIME_AAC);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            releaseCodec();
            return "Encoder AAC tidak tersedia pada peranti ini";
        }
        framesSubmitted = 0L;
        running = true;
        thread = new Thread(this::runLoop, "dj-aac-encoder");
        thread.start();
        return null;
    }

    public void stop() {
        Thread targetThread;
        synchronized (this) {
            running = false;
            targetThread = thread;
            thread = null;
        }
        if (targetThread != null) {
            try {
                targetThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        synchronized (this) {
            releaseCodec();
        }
    }

    public boolean isRunning() {
        return running;
    }

    private void runLoop() {
        short[] acc = new short[CHUNK_FRAMES * 2 * 4];
        int accLen = 0;
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (running) {
                int read = input.read(acc, accLen, acc.length - accLen);
                int n = Math.max(0, read);
                accLen += n;
                if (accLen < CHUNK_FRAMES * 2) {
                    if (n == 0) {
                        sleepQuietly(5);
                    }
                    continue;
                }
                int consumed = 0;
                while (running && accLen - consumed >= CHUNK_FRAMES * 2) {
                    submitChunk(acc, consumed, info);
                    consumed += CHUNK_FRAMES * 2;
                }
                if (consumed > 0 && accLen - consumed > 0) {
                    System.arraycopy(acc, consumed, acc, 0, accLen - consumed);
                }
                accLen -= consumed;
                drain(info, false);
            }
            if (codec != null) {
                sendEndOfStream(info);
            }
        } catch (IllegalStateException e) {
            running = false;
            if (output != null) {
                output.onEncoderError("Encoder gagal: " + (e.getMessage() != null ? e.getMessage() : "ralat tidak diketahui"));
            }
        }
    }

    private void submitChunk(short[] src, int off, MediaCodec.BufferInfo info) {
        while (running) {
            int index = codec.dequeueInputBuffer(TIMEOUT_US);
            if (index >= 0) {
                short[] pcm = channels == 2
                        ? Arrays.copyOfRange(src, off, off + CHUNK_FRAMES * 2)
                        : downmix(src, off);
                ByteBuffer buf = codec.getInputBuffer(index);
                if (buf == null) {
                    throw new IllegalStateException("Buffer input encoder tidak tersedia");
                }
                int byteCount = pcm.length * 2;
                buf.clear();
                buf.order(ByteOrder.nativeOrder());
                buf.asShortBuffer().put(pcm);
                buf.position(0);
                buf.limit(Math.min(byteCount, buf.capacity()));

                long pts = framesSubmitted * 1_000_000L / sampleRate;
                codec.queueInputBuffer(index, 0, buf.limit(), pts, 0);
                framesSubmitted += CHUNK_FRAMES;
                return;
            }
            drain(info, false);
        }
    }

    private static short[] downmix(short[] src, int off) {
        short[] mono = new short[CHUNK_FRAMES];
        for (int f = 0; f < CHUNK_FRAMES; f++) {
            int mixed = (src[off + 2 * f] + src[off + 2 * f + 1]) / 2;
            mono[f] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, mixed));
        }
        return mono;
    }

    private void sendEndOfStream(MediaCodec.BufferInfo info) {
        for (int attempt = 0; attempt < MAX_EOS_ATTEMPTS; attempt++) {
            int index = codec.dequeueInputBuffer(TIMEOUT_US);
            if (index >= 0) {
                long pts = framesSubmitted * 1_000_000L / sampleRate;
                codec.queueInputBuffer(index, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                drain(info, true);
                return;
            }
            drain(info, false);
        }
    }

    private void drain(MediaCodec.BufferInfo info, boolean endOfStream) {
        while (true) {
            int index = codec.dequeueOutputBuffer(info, endOfStream ? TIMEOUT_US : 0);
            if (index == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) {
                    return;
                }
                continue;
            }
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                continue;
            }
            if (index < 0) {
                return;
            }
            ByteBuffer out = codec.getOutputBuffer(index);
            if (out != null && info.size > 0
                    && (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                    && output != null) {
                out.position(info.offset);
                out.limit(info.offset + info.size);
                byte[] aac = new byte[info.size];
                out.get(aac);
                byte[] header = buildAdtsHeader(aac.length, sampleRate, channels);
                byte[] packet = new byte[header.length + aac.length];
                System.arraycopy(header, 0, packet, 0, header.length);
                System.arraycopy(aac, 0, packet, header.length, aac.length);
                output.onEncodedPacket(packet);
            }
            codec.releaseOutputBuffer(index, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                return;
            }
        }
    }

    private void releaseCodec() {
        if (codec != null) {
            try {
                codec.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                codec.release();
            } catch (RuntimeException ignored) {
            }
            codec = null;
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static int frequencyIndex(int sampleRate) {
        for (int i = 0; i < SAMPLE_RATES.length; i++) {
            if (SAMPLE_RATES[i] == sampleRate) {
                return i;
            }
        }
        return -1;
    }

    public static byte[] buildAdtsHeader(int payloadLen, int sampleRate, int channels) {
        int freq = frequencyIndex(sampleRate);
        if (freq < 0) {
            throw new IllegalArgumentException("Kadar sampel tidak disokong: " + sampleRate);
        }
        if (channels != 1 && channels != 2) {
            throw new IllegalArgumentException("Saluran tidak disokong: " + channels);
        }
        int frameLength = payloadLen + 7;
        int profile = 2 - 1;
        byte[] h = new byte[7];
        h[0] = (byte) 0xFF;
        h[1] = (byte) 0xF1;
        h[2] = (byte) ((profile << 6) | (freq << 2) | ((channels >> 2) & 0x01));
        h[3] = (byte) (((channels & 0x03) << 6) | ((frameLength >> 11) & 0x03));
        h[4] = (byte) ((frameLength >> 3) & 0xFF);
        h[5] = (byte) (((frameLength & 0x07) << 5) | 0x1F);
        h[6] = (byte) 0xFC;
        return h;
    }
}
