package com.black.radiodj.audio;

/**
 * Pemprosesan mikrofon per-sampel: penapis high-pass (membuang gemuruh dan bunyi bilik rendah) dan noise gate
 * dengan histeresis, tahan (hold) dan serangan/lepasan yang lancar (tiada klik). Skala sampel ialah PCM 16-bit.
 * Hanya diakses oleh satu thread (thread mixer).
 */
public final class MicProcessor {

    /** Gate terbuka apabila tahap melebihi nilai ini (kira-kira -41 dBFS). */
    static final float OPEN_THRESHOLD = 350f;
    /** Gate mula menutup apabila tahap jatuh di bawah nilai ini (kira-kira -45 dBFS). */
    static final float CLOSE_THRESHOLD = 180f;
    private static final float HPF_CUTOFF_HZ = 80f;
    private static final float HOLD_SECONDS = 0.12f;
    private static final float ATTACK_SECONDS = 0.003f;
    private static final float RELEASE_SECONDS = 0.12f;
    private static final float ENVELOPE_DECAY_SECONDS = 0.03f;

    private final float hpfCoef;
    private final int holdSamples;
    private final float attackCoef;
    private final float releaseCoef;
    private final float envDecay;

    private float prevIn;
    private float prevOut;
    private float envelope;
    private float gateGain;
    private int holdLeft;
    private boolean open;
    private boolean gateEnabled = true;

    public MicProcessor(int sampleRate) {
        float dt = 1f / sampleRate;
        float rc = 1f / (2f * (float) Math.PI * HPF_CUTOFF_HZ);
        hpfCoef = rc / (rc + dt);
        holdSamples = Math.round(HOLD_SECONDS * sampleRate);
        attackCoef = 1f - (float) Math.exp(-1.0 / (ATTACK_SECONDS * sampleRate));
        releaseCoef = 1f - (float) Math.exp(-1.0 / (RELEASE_SECONDS * sampleRate));
        envDecay = (float) Math.exp(-1.0 / (ENVELOPE_DECAY_SECONDS * sampleRate));
        reset();
    }

    public void setGateEnabled(boolean enabled) {
        gateEnabled = enabled;
    }

    public boolean isGateOpen() {
        return !gateEnabled || open;
    }

    public void reset() {
        prevIn = 0f;
        prevOut = 0f;
        envelope = 0f;
        gateGain = 0f;
        holdLeft = 0;
        open = false;
    }

    /** @return sampel yang diproses (float, skala PCM 16-bit). */
    public float process(float x) {
        float y = hpfCoef * (prevOut + x - prevIn);
        prevIn = x;
        prevOut = y;
        if (!gateEnabled) {
            return y;
        }
        float a = Math.abs(y);
        envelope = Math.max(a, envelope * envDecay);
        if (envelope > OPEN_THRESHOLD) {
            open = true;
            holdLeft = holdSamples;
        } else if (envelope < CLOSE_THRESHOLD) {
            if (holdLeft > 0) {
                holdLeft--;
            } else {
                open = false;
            }
        }
        float target = open ? 1f : 0f;
        gateGain += (target - gateGain) * (target > gateGain ? attackCoef : releaseCoef);
        return y * gateGain;
    }
}
