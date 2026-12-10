package com.black.radiodj.service;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.black.radiodj.music.AutoDjPolicy;
import com.black.radiodj.music.AutoDjRunState;

/**
 * Selepas telefon dihidupkan semula (atau app dikemas kini) sambung semula AutoDJ jika ia sedang berjalan sebelum itu
 * dan pengguna tidak menghentikannya. Jika Android tidak membenarkan servis dimulakan dari sini, notifikasi
 * "ketuk untuk sambung" dipaparkan.
 */
public final class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        if (!boot && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        if (!AutoDjRunState.get(context).isActive()) {
            return;
        }
        if (AutoDjPolicy.canStartForegroundFromReceiver(Build.VERSION.SDK_INT, boot)) {
            try {
                ContextCompat.startForegroundService(context,
                        new Intent(context, PlayerService.class).setAction(PlayerService.ACTION_RESUME_AUTODJ));
                return;
            } catch (RuntimeException e) {
                // Sistem enggan (contoh ForegroundServiceStartNotAllowedException): guna notifikasi.
            }
        }
        AutoDjResumeNotifier.show(context);
    }
}
