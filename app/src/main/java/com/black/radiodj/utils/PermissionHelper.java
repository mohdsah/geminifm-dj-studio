package com.black.radiodj.utils;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import androidx.core.content.ContextCompat;

/** Semakan permission mikrofon. Permintaan dibuat oleh Activity menggunakan ActivityResult API. */
public final class PermissionHelper {

    public static final String MIC_PERMISSION = Manifest.permission.RECORD_AUDIO;

    private PermissionHelper() {
    }

    public static boolean hasMicPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, MIC_PERMISSION)
                == PackageManager.PERMISSION_GRANTED;
    }
}
