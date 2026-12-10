package com.black.radiodj.audio;

/**
 * Soft clipper untuk campuran akhir. Di bawah lutut (knee) isyarat tidak diubah; di atasnya dimampatkan secara
 * lancar menuju skala penuh. Tidak seperti limiter yang menurunkan gain keseluruhan campuran, ia tidak merendahkan
 * lagu apabila mikrofon menambah puncak: hanya puncak yang melebihi lutut dilembutkan.
 */
public final class SoftClipper {

    public static final float FULL_SCALE = 32767f;
    static final float KNEE = 0.80f * FULL_SCALE;

    private SoftClipper() {
    }

    public static float clip(float x) {
        float a = Math.abs(x);
        if (a <= KNEE) {
            return x;
        }
        float range = FULL_SCALE - KNEE;
        float u = (a - KNEE) / range;
        float y = KNEE + range * (u / (1f + u));
        return x < 0 ? -y : y;
    }
}
