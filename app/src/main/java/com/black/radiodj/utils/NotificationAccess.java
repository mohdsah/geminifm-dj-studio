package com.black.radiodj.utils;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

/** Pembantu izin notifikasi (diperlukan pada Android 13 ke atas). */
public final class NotificationAccess {

    private NotificationAccess() {
    }

    public static boolean isGranted(Context context) {
        return AudioPermissionHelper.hasNotificationPermission(context);
    }

    /** Skrin tetapan notifikasi aplikasi, digunakan apabila sistem tidak lagi menunjukkan dialog izin. */
    public static Intent settingsIntent(Context context) {
        Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return intent;
    }
}
