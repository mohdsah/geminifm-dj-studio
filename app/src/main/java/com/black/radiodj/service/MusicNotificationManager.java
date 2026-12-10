package com.black.radiodj.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.streaming.LiveSnapshot;
import com.black.radiodj.streaming.StreamingStatus;
import com.black.radiodj.ui.live.LiveBroadcastActivity;
import com.black.radiodj.ui.player.PlayerActivity;

/**
 * Notifikasi kawalan muzik (Play/Pause, Next, Stop) dan notifikasi siaran LIVE.
 * Semua butang ialah PendingIntent ke PlayerService yang memanggil enjin sebenar.
 */
public final class MusicNotificationManager {

    public static final int NOTIFICATION_ID = 1001;
    /** Notifikasi amaran berasingan (heads-up) apabila siaran gagal. */
    public static final int ALERT_ID = 1002;
    private static final String ALERT_CHANNEL_ID = "black_radio_alerts";
    private static final String CHANNEL_ID = "black_radio_playback";
    private static final String LIVE_CHANNEL_ID = "black_radio_live";

    // Request code unik bagi setiap PendingIntent (digabungkan dengan action yang berbeza).
    static final int RC_OPEN_PLAYER = 0;
    static final int RC_PLAY_PAUSE = 1;
    static final int RC_NEXT = 2;
    static final int RC_STOP = 3;
    static final int RC_STOP_LIVE = 4;
    static final int RC_DISCONNECT = 5;
    static final int RC_RECONNECT = 6;
    static final int RC_MUSIC_TOGGLE = 7;
    static final int RC_OPEN_LIVE = 8;

    private final Context context;

    public MusicNotificationManager(Context context) {
        this.context = context.getApplicationContext();
        createChannels();
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm == null) {
                return;
            }
            NotificationChannel playback = new NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            playback.setShowBadge(false);
            nm.createNotificationChannel(playback);

            NotificationChannel live = new NotificationChannel(
                    LIVE_CHANNEL_ID,
                    context.getString(R.string.notif_live_channel_name),
                    NotificationManager.IMPORTANCE_LOW);
            live.setShowBadge(false);
            nm.createNotificationChannel(live);

            NotificationChannel alerts = new NotificationChannel(
                    ALERT_CHANNEL_ID,
                    context.getString(R.string.notif_alert_channel_name),
                    NotificationManager.IMPORTANCE_HIGH);
            alerts.setShowBadge(true);
            nm.createNotificationChannel(alerts);
        }
    }

    public Notification build(MusicPlayerManager player) {
        return build(player, null);
    }

    /** @param streamLabel teks status siaran (contoh "Strim: LIVE"), atau null jika tiada strim. */
    public Notification build(MusicPlayerManager player, String streamLabel) {
        AudioTrack track = player.getCurrentTrack();
        String title = track == null
                ? context.getString(R.string.notif_idle_title)
                : track.title;
        String artist = track == null || track.artist.isEmpty()
                ? context.getString(R.string.unknown_artist)
                : track.artist;
        boolean playing = player.isPlaying();

        Intent openIntent = new Intent(context, PlayerActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, RC_OPEN_PLAYER, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(title)
                .setContentText(artist)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .addAction(playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        context.getString(playing ? R.string.btn_pause : R.string.btn_play),
                        PlayerService.pendingAction(context, PlayerService.ACTION_PLAY_PAUSE, RC_PLAY_PAUSE))
                .addAction(android.R.drawable.ic_media_next,
                        context.getString(R.string.btn_next),
                        PlayerService.pendingAction(context, PlayerService.ACTION_NEXT, RC_NEXT))
                .addAction(R.drawable.ic_notif_stop,
                        context.getString(R.string.btn_stop),
                        PlayerService.pendingAction(context, PlayerService.ACTION_STOP, RC_STOP));
        if (streamLabel != null) {
            b.setSubText(streamLabel);
        }
        return b.build();
    }

    /**
     * Amaran heads-up apabila siaran gagal. Boleh ditutup dengan sentuhan; membuka skrin Live.
     * Butang RECONNECT dipaparkan jika sesi boleh disambung semula.
     */
    public Notification buildAlert(LiveSnapshot s) {
        String station = s.stationName.isEmpty()
                ? context.getString(R.string.notif_live_default_station) : s.stationName;
        String text = s.message.isEmpty() ? s.status.getLabel() : s.message;
        Intent openIntent = new Intent(context, LiveBroadcastActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, RC_OPEN_LIVE, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle(context.getString(R.string.notif_alert_title) + " • " + station)
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setCategory(NotificationCompat.CATEGORY_ERROR)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        if (s.canReconnect) {
            b.addAction(android.R.drawable.ic_popup_sync,
                    context.getString(R.string.btn_reconnect),
                    PlayerService.pendingAction(context, PlayerService.ACTION_RECONNECT, RC_RECONNECT));
        }
        return b.build();
    }

    /**
     * Notifikasi siaran LIVE. Android memaparkan maksimum 3 butang, jadi: STOP LIVE dan DISCONNECT
     * sentiasa ada semasa sibuk; butang ketiga ialah RECONNECT (jika sesuai) atau JEDA/SAMBUNG muzik.
     * Ketika ERROR (tidak sibuk) hanya RECONNECT dipaparkan dan notifikasi boleh ditutup.
     *
     * @param mixerRunning     enjin mixer berjalan (kawalan muzik mixer tersedia)
     * @param musicPlaying     muzik dalam mixer sedang dimainkan
     */
    public Notification buildLive(LiveSnapshot s, boolean mixerRunning, boolean musicPlaying) {
        String station = s.stationName.isEmpty()
                ? context.getString(R.string.notif_live_default_station) : s.stationName;
        StringBuilder text = new StringBuilder(s.status.getLabel());
        boolean showDetail = s.status == StreamingStatus.ERROR
                || s.status == StreamingStatus.RECONNECTING
                || s.status == StreamingStatus.AUTHENTICATING
                || s.status == StreamingStatus.CONNECTING;
        if (showDetail && !s.message.isEmpty()) {
            text.append(" • ").append(s.message);
        }

        Intent openIntent = new Intent(context, LiveBroadcastActivity.class);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, RC_OPEN_LIVE, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(context, LIVE_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentTitle(station)
                .setContentText(text.toString())
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text.toString()))
                .setContentIntent(contentIntent)
                .setOngoing(s.busy)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC);
        if (!s.serverName.isEmpty()) {
            b.setSubText(s.serverName);
        }
        if (s.isLive() && s.broadcastMs > 0L) {
            // Tempoh siaran sebenar: kronometer sistem dikira dari masa audio pertama dihantar.
            b.setShowWhen(true)
                    .setUsesChronometer(true)
                    .setWhen(System.currentTimeMillis() - s.broadcastMs);
        } else {
            b.setShowWhen(false);
        }

        if (s.busy) {
            b.addAction(R.drawable.ic_notif_stop,
                    context.getString(R.string.btn_stop_live),
                    PlayerService.pendingAction(context, PlayerService.ACTION_STOP_LIVE, RC_STOP_LIVE));
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel,
                    context.getString(R.string.btn_disconnect),
                    PlayerService.pendingAction(context, PlayerService.ACTION_DISCONNECT, RC_DISCONNECT));
        }
        if (s.showReconnect()) {
            b.addAction(android.R.drawable.ic_popup_sync,
                    context.getString(R.string.btn_reconnect),
                    PlayerService.pendingAction(context, PlayerService.ACTION_RECONNECT, RC_RECONNECT));
        } else if (s.busy && mixerRunning) {
            b.addAction(musicPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                    context.getString(musicPlaying ? R.string.btn_pause_music : R.string.btn_resume_music),
                    PlayerService.pendingAction(context, PlayerService.ACTION_MUSIC_TOGGLE, RC_MUSIC_TOGGLE));
        }
        return b.build();
    }
}
