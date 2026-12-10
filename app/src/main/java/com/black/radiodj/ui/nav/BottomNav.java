package com.black.radiodj.ui.nav;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

import com.black.radiodj.MainActivity;
import com.black.radiodj.R;
import com.black.radiodj.ui.library.LibraryActivity;
import com.black.radiodj.ui.mixer.DjMixerActivity;
import com.black.radiodj.ui.playlist.PlaylistActivity;
import com.black.radiodj.ui.server.ServerConfigActivity;

/**
 * Bar tab bawah dikongsi oleh lima halaman utama (Beranda, Mixer, Library, Playlist, Pelayan). Setiap tab ialah
 * halaman sendiri dengan kandungan sendiri. Beranda sentiasa kekal sebagai akar susunan skrin: menekan Back dari tab lain
 * kembali ke Beranda, dan menukar antara tab menggantikan tab semasa (susunan tidak bertimbun).
 */
public final class BottomNav {

    public enum Tab {
        HOME(R.id.tab_home, MainActivity.class),
        MIXER(R.id.tab_mixer, DjMixerActivity.class),
        LIBRARY(R.id.tab_library, LibraryActivity.class),
        PLAYLIST(R.id.tab_playlist, PlaylistActivity.class),
        SERVER(R.id.tab_server, ServerConfigActivity.class);

        final int viewId;
        final Class<? extends Activity> target;

        Tab(int viewId, Class<? extends Activity> target) {
            this.viewId = viewId;
            this.target = target;
        }
    }

    private BottomNav() {
    }

    /** Panggil selepas setContentView pada halaman yang menyertakan view_bottom_nav. */
    public static void attach(Activity activity, Tab selected) {
        for (Tab tab : Tab.values()) {
            View item = activity.findViewById(tab.viewId);
            item.setSelected(tab == selected);
            item.setOnClickListener(v -> open(activity, selected, tab));
        }
    }

    /** Buka tab lain dari halaman semasa (contoh: jubin pintasan di Beranda), dengan peraturan susunan yang sama. */
    public static void open(Activity from, Tab current, Tab to) {
        if (to == current) {
            return;
        }
        Intent intent = new Intent(from, to.target);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if (to == Tab.HOME) {
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        }
        from.startActivity(intent);
        if (current != Tab.HOME) {
            from.finish();
        }
        from.overridePendingTransition(0, 0);
    }
}
