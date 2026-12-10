package com.black.radiodj.ui.request;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.black.radiodj.R;
import com.black.radiodj.request.RequestApi;
import com.black.radiodj.request.RequestBridge;
import com.black.radiodj.request.RequestSettings;
import com.black.radiodj.utils.SystemBars;

import java.io.IOException;

/**
 * Tetapan request pendengar: URL Worker, token DJ, dan sama ada pendengar boleh menukar lagu serta-merta.
 * Token disimpan disulitkan dan tidak dipaparkan semula.
 */
public class ListenerRequestActivity extends AppCompatActivity {

    private RequestSettings settings;
    private CheckBox enabled;
    private CheckBox allowNow;
    private EditText url;
    private EditText token;
    private EditText gap;
    private EditText blocked;
    private EditText daily;
    private TextView status;
    private TextView djStatus;
    private EditText djEmail;
    private EditText djPass;
    private com.google.android.material.button.MaterialButton djBtn;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Runnable refreshStatus = new Runnable() {
        @Override
        public void run() {
            status.setText(RequestBridge.statusLine);
            ui.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_listener_request);
        SystemBars.apply(this);

        settings = RequestSettings.get(this);
        enabled = findViewById(R.id.req_enabled);
        allowNow = findViewById(R.id.req_allow_now);
        url = findViewById(R.id.req_url);
        token = findViewById(R.id.req_token);
        gap = findViewById(R.id.req_gap);
        blocked = findViewById(R.id.req_blocked);
        daily = findViewById(R.id.req_daily);
        status = findViewById(R.id.req_status);

        enabled.setChecked(settings.isEnabled());
        allowNow.setChecked(settings.allowNow());
        url.setText(settings.baseUrl());
        gap.setText(String.valueOf(settings.nowGapSec()));
        blocked.setText(settings.blockedWords());
        daily.setText(String.valueOf(settings.dailyLimit()));
        findViewById(R.id.req_token_note).setVisibility(settings.hasToken() ? View.VISIBLE : View.GONE);

        djStatus = findViewById(R.id.req_dj_status);
        djEmail = findViewById(R.id.req_dj_email);
        djPass = findViewById(R.id.req_dj_pass);
        djBtn = findViewById(R.id.req_dj_btn);
        djBtn.setOnClickListener(v -> djAction());
        refreshDj();

        findViewById(R.id.req_btn_save).setOnClickListener(v -> save());
        findViewById(R.id.req_btn_test).setOnClickListener(v -> test());
        findViewById(R.id.req_btn_history).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, RequestHistoryActivity.class)));
    }

    @Override
    protected void onStart() {
        super.onStart();
        ui.post(refreshStatus);
    }

    @Override
    protected void onStop() {
        ui.removeCallbacks(refreshStatus);
        super.onStop();
    }

    private boolean djLoggedIn() {
        return !settings.djSession().isEmpty();
    }

    private void refreshDj() {
        boolean in = djLoggedIn();
        djStatus.setText(in ? getString(R.string.req_dj_in, settings.djName()) : getString(R.string.req_dj_none));
        djEmail.setVisibility(in ? View.GONE : View.VISIBLE);
        djPass.setVisibility(in ? View.GONE : View.VISIBLE);
        djBtn.setText(in ? R.string.req_dj_logout : R.string.req_dj_login);
    }

    private void djAction() {
        if (djLoggedIn()) {
            settings.clearDjSession();
            refreshDj();
            return;
        }
        final String base = RequestApi.normalizeBaseUrl(url.getText().toString());
        final String email = djEmail.getText().toString().trim();
        final String pass = djPass.getText().toString();
        if (base.isEmpty() || email.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, R.string.req_dj_need, Toast.LENGTH_LONG).show();
            return;
        }
        djBtn.setEnabled(false);
        new Thread(() -> {
            String error = null;
            try {
                String[] r = new RequestApi(base, "").login(email, pass);
                if (!settings.saveDjSession(r[0], r[1])) {
                    error = "Sesi tidak dapat disimpan dengan selamat pada peranti ini";
                }
            } catch (IOException e) {
                error = e.getMessage() == null ? "Log masuk gagal" : e.getMessage();
            }
            final String err = error;
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                djBtn.setEnabled(true);
                if (err != null) {
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                } else {
                    djPass.setText("");
                    refreshDj();
                }
            });
        }).start();
    }

    private int gapValue() {
        try {
            return Integer.parseInt(gap.getText().toString().trim());
        } catch (NumberFormatException e) {
            return RequestSettings.DEFAULT_NOW_GAP_SEC;
        }
    }

    private void save() {
        String error = settings.save(enabled.isChecked(), url.getText().toString(),
                token.getText().toString(), allowNow.isChecked(), gapValue());
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            return;
        }
        int d;
        try {
            d = Integer.parseInt(daily.getText().toString().trim());
        } catch (NumberFormatException e) {
            d = 0;
        }
        settings.saveLimits(blocked.getText().toString(), d);
        daily.setText(String.valueOf(settings.dailyLimit()));
        blocked.setText(settings.blockedWords());
        token.setText("");
        findViewById(R.id.req_token_note).setVisibility(settings.hasToken() ? View.VISIBLE : View.GONE);
        gap.setText(String.valueOf(settings.nowGapSec()));
        url.setText(settings.baseUrl());
        Toast.makeText(this, R.string.req_saved, Toast.LENGTH_SHORT).show();
    }

    /** Uji URL dan token yang ditaip (atau yang tersimpan jika medan token kosong). */
    private void test() {
        final String base = RequestApi.normalizeBaseUrl(url.getText().toString());
        String typed = token.getText().toString().trim();
        final String tok = typed.isEmpty() ? settings.token() : typed;
        if (base.isEmpty() || tok.isEmpty()) {
            Toast.makeText(this, R.string.req_test_need_fields, Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, R.string.req_testing, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String message;
            try {
                new RequestApi(base, tok).ping();
                message = getString(R.string.req_test_ok);
            } catch (IOException e) {
                message = e.getMessage() == null ? "Sambungan gagal" : e.getMessage();
            }
            final String m = message;
            runOnUiThread(() -> {
                if (!isFinishing()) {
                    Toast.makeText(this, m, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }
}
