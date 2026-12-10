package com.black.radiodj.utils;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

/** Permission yang diperlukan mengikut versi Android. Tiada permission lain diminta. */
public final class AudioPermissionHelper {

    private AudioPermissionHelper() {
    }

    /** Android 13 ke atas: READ_MEDIA_AUDIO. Versi lebih lama: READ_EXTERNAL_STORAGE. */
    public static String requiredAudioPermission() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    public static boolean hasAudioPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, requiredAudioPermission())
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Diperlukan hanya pada Android 13 ke atas untuk memaparkan notifikasi. */
    public static boolean hasNotificationPermission(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true;
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }
}
