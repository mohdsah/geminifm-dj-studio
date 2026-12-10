package com.black.radiodj.request;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.app.PendingIntent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.black.radiodj.R;
import com.black.radiodj.ui.request.RequestHistoryActivity;

/** Notifikasi ringkas apabila request pendengar diterima atau ditolak. Senyap jika kebenaran tiada. */
public final class RequestNotifier {

    private static final String CHANNEL_ID = "listener_requests_v2";

    private RequestNotifier() {
    }

    /** Teks Melayu bagi kod keputusan. */
    public static String reasonText(String reason) {
        if (reason == null) {
            return "";
        }
        switch (reason) {
            case "queued": return "dalam giliran";
            case "now": return "dimainkan serta-merta";
            case "downgraded": return "dalam giliran (tidak boleh serta-merta)";
            case "autodj_off": return "AutoDJ tidak aktif";
            case "not_in_list": return "tiada dalam senarai AutoDJ";
            case "already_playing": return "sedang dimainkan";
            case "duplicate": return "sudah dalam giliran";
            case "full": return "giliran penuh";
            case "unplayable": return "lagu tidak boleh dimainkan";
            default: return reason;
        }
    }

    public static void notifyRequest(Context context, RemoteRequest r, RequestDispatcher.Outcome o) {
        try {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                    Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                        context.getString(R.string.req_notif_new_channel), NotificationManager.IMPORTANCE_HIGH);
                ch.enableVibration(true);
                ch.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,
                        new android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                nm.createNotificationChannel(ch);
            }
            String name = r.artist.isEmpty() ? r.title : r.title + " - " + r.artist;
            String title = context.getString(o.accepted ? R.string.req_notif_ok : R.string.req_notif_no);
            PendingIntent pi = PendingIntent.getActivity(context, 0,
                    new Intent(context, RequestHistoryActivity.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            nm.notify((int) (r.id % 100000) + 7000, new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.mipmap.ic_launcher)
                    .setContentTitle(title)
                    .setContentText(name + " (" + reasonText(o.reason) + ")")
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setDefaults(NotificationCompat.DEFAULT_ALL)
                    .build());
        } catch (RuntimeException ignored) {
            // Notifikasi hanyalah tambahan; jangan ganggu pemprosesan request.
        }
    }
}
