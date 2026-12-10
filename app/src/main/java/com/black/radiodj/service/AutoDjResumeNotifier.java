package com.black.radiodj.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.black.radiodj.R;
import com.black.radiodj.SplashActivity;

/**
 * Notifikasi "AutoDJ terhenti, ketuk untuk sambung". Digunakan apabila Android tidak membenarkan servis
 * dimulakan sendiri (contoh Android 15 selepas boot): ketukan pengguna membenarkan app bermula.
 */
final class AutoDjResumeNotifier {

    private static final String CHANNEL_ID = "gemini_autodj_resume";
    static final int NOTIFICATION_ID = 4107;

    private AutoDjResumeNotifier() {
    }

    static void show(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null) {
            return;
        }
        nm.createNotificationChannel(new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.autodj_resume_channel), NotificationManager.IMPORTANCE_HIGH));
        Intent open = new Intent(context, SplashActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pi = PendingIntent.getActivity(context, NOTIFICATION_ID, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(context.getString(R.string.autodj_resume_title))
                .setContentText(context.getString(R.string.autodj_resume_text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build();
        nm.notify(NOTIFICATION_ID, n);
    }

    static void cancel(Context context) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm != null) {
            nm.cancel(NOTIFICATION_ID);
        }
    }
}
