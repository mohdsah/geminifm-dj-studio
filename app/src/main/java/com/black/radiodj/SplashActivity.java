package com.black.radiodj;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.pm.PackageInfoCompat;

import com.black.radiodj.music.AutoDjRunState;
import com.black.radiodj.service.PlayerService;
import com.black.radiodj.utils.SystemBars;
import com.black.radiodj.utils.VersionChecker;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Skrin pembuka dengan penunjuk memuatkan. Menyemak versi baharu (jika URL ditetapkan dalam string
 * version_check_url) dan kemudian membuka skrin utama. Semakan yang gagal tidak pernah menyekat app.
 */
public class SplashActivity extends AppCompatActivity {

    private static final long MIN_SPLASH_MS = 1200L;
    private static final int CHECK_TIMEOUT_MS = 4000;
    private static final String PREFS = "splash";
    private static final String KEY_DISMISSED_CODE = "dismissed_version_code";

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private boolean proceeded;
    private static final int RESUME_COUNTDOWN_S = 5;
    private int resumeLeft;
    private final Runnable resumeTick = new Runnable() {
        @Override
        public void run() {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            resumeLeft--;
            if (resumeLeft <= 0) {
                ContextCompat.startForegroundService(SplashActivity.this,
                        new Intent(SplashActivity.this, PlayerService.class)
                                .setAction(PlayerService.ACTION_RESUME_AUTODJ));
                openMain();
            } else {
                showResumeCountdown();
                main.postDelayed(this, 1000L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        SystemBars.apply(this);

        final String versionName = currentVersionName();
        final long versionCode = currentVersionCode();
        ((TextView) findViewById(R.id.splash_version)).setText(getString(R.string.splash_version, versionName));
        final TextView status = findViewById(R.id.splash_status);

        final String url = getString(R.string.version_check_url).trim();
        final boolean check = VersionChecker.isHttps(url);
        status.setText(check ? R.string.splash_checking : R.string.splash_loading);

        final long started = System.currentTimeMillis();
        executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            final VersionChecker.Info info = check ? VersionChecker.fetch(url, CHECK_TIMEOUT_MS) : null;
            long wait = MIN_SPLASH_MS - (System.currentTimeMillis() - started);
            if (wait > 0) {
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
            main.post(() -> onChecked(info, versionCode, versionName, status));
        });
    }

    private void onChecked(VersionChecker.Info info, long versionCode, String versionName, TextView status) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (!VersionChecker.isNewer(versionCode, info)) {
            proceed();
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!info.force && prefs.getLong(KEY_DISMISSED_CODE, -1L) == info.versionCode) {
            proceed(); // pengguna sudah memilih "Kemudian" untuk versi ini
            return;
        }
        status.setText(R.string.splash_loading);
        showUpdateDialog(info, versionName, prefs);
    }

    private void showUpdateDialog(VersionChecker.Info info, String currentName, SharedPreferences prefs) {
        String message = getString(R.string.splash_update_message, info.versionName, currentName);
        if (info.force) {
            message += "\n\n" + getString(R.string.splash_update_required);
        }
        if (!info.message.isEmpty()) {
            message += "\n\n" + info.message;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.splash_update_title)
                .setMessage(message)
                .setCancelable(false);
        if (info.url != null) {
            b.setPositiveButton(R.string.splash_update_now, (d, w) -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(info.url)));
                } catch (ActivityNotFoundException ignored) {
                    // Tiada pelayar: tiada apa dilakukan.
                }
                if (info.force) {
                    finishAffinity();
                } else {
                    proceed();
                }
            });
        }
        if (!info.force) {
            b.setNegativeButton(R.string.splash_update_later, (d, w) -> {
                prefs.edit().putLong(KEY_DISMISSED_CODE, info.versionCode).apply();
                proceed();
            });
        } else if (info.url == null) {
            // Wajib kemas kini tetapi tiada pautan sah: jangan kunci pengguna selama-lamanya.
            b.setNegativeButton(R.string.splash_update_later, (d, w) -> proceed());
        }
        b.show();
    }

    /**
     * Jika AutoDJ sepatutnya berjalan tetapi proses ini baru bermula (telefon dihidupkan semula atau app dimatikan
     * sistem), kira detik dan sambungkannya semula; pengguna boleh membatalkan.
     */
    private void proceed() {
        if (proceeded) {
            return;
        }
        boolean needsResume = AutoDjRunState.get(this).isActive() && !AutoDjRunState.runningInProcess;
        if (!needsResume || resumeLeft > 0) {
            openMain();
            return;
        }
        resumeLeft = RESUME_COUNTDOWN_S;
        showResumeCountdown();
        View cancel = findViewById(R.id.splash_cancel_resume);
        cancel.setVisibility(View.VISIBLE);
        cancel.setOnClickListener(v -> {
            main.removeCallbacks(resumeTick);
            AutoDjRunState.get(this).clear(); // pengguna membatalkan: AutoDJ tidak disambung semula
            openMain();
        });
        main.postDelayed(resumeTick, 1000L);
    }

    private void showResumeCountdown() {
        ((TextView) findViewById(R.id.splash_status)).setText(getString(R.string.splash_resume_countdown, resumeLeft));
    }

    private void openMain() {
        if (proceeded) {
            return;
        }
        proceeded = true;
        main.removeCallbacks(resumeTick);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private PackageInfo packageInfo() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String currentVersionName() {
        PackageInfo p = packageInfo();
        return p == null || p.versionName == null ? "" : p.versionName;
    }

    private long currentVersionCode() {
        PackageInfo p = packageInfo();
        return p == null ? 0L : PackageInfoCompat.getLongVersionCode(p);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        if (executor != null) {
            executor.shutdownNow();
        }
    }
}
