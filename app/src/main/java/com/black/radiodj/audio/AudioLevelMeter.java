package com.black.radiodj.audio;

/** Meter aras berdasarkan puncak audio sebenar, dengan susutan (decay) perlahan. */
public final class AudioLevelMeter {

    private static final float DECAY = 0.85f;
    private volatile float level;

    /** @param peak01 puncak chunk semasa dalam julat 0.0 hingga 1.0. */
    public void update(float peak01) {
        float decayed = level * DECAY;
        level = Math.max(decayed, Math.max(0f, Math.min(1f, peak01)));
    }

    public float getLevel() {
        return level;
    }

    public void reset() {
        level = 0f;
    }
}
