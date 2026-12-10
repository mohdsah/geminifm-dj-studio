package com.black.radiodj.ui.request;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.black.radiodj.R;
import com.black.radiodj.request.RequestApi;
import com.black.radiodj.request.RequestNotifier;
import com.black.radiodj.request.RequestSettings;
import com.black.radiodj.utils.SystemBars;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Sejarah request pendengar: lagu, bila, peranti (4 aksara) dan diterima atau ditolak. */
public class RequestHistoryActivity extends AppCompatActivity {

    private ListView list;
    private TextView empty;
    private final List<RequestApi.HistoryItem> items = new ArrayList<>();
    private ArrayAdapter<RequestApi.HistoryItem> adapter;
    private final SimpleDateFormat fmt = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
    private volatile boolean alive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_request_history);
        SystemBars.apply(this);
        list = findViewById(R.id.hist_list);
        empty = findViewById(R.id.hist_empty);
        adapter = new ArrayAdapter<RequestApi.HistoryItem>(this, 0, items) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                View v = convertView != null ? convertView
                        : LayoutInflater.from(getContext()).inflate(R.layout.item_request_history, parent, false);
                RequestApi.HistoryItem it = items.get(position);
                String name = it.artist.isEmpty() ? it.title : it.title + " - " + it.artist;
                ((TextView) v.findViewById(R.id.hist_song)).setText(name);
                String detail = fmt.format(new Date(it.atMs)) + " · " + getString(R.string.req_hist_who, it.who)
                        + ("now".equals(it.mode) ? " · " + getString(R.string.req_hist_now) : "");
                ((TextView) v.findViewById(R.id.hist_meta)).setText(detail);
                TextView st = v.findViewById(R.id.hist_status);
                st.setText(statusText(it));
                return v;
            }
        };
        list.setAdapter(adapter);
        findViewById(R.id.hist_refresh).setOnClickListener(v -> load());
    }

    private String statusText(RequestApi.HistoryItem it) {
        switch (it.status) {
            case "done": return "✔ " + getString(R.string.req_hist_done) + " · " + RequestNotifier.reasonText(it.reason);
            case "rejected": return "✖ " + getString(R.string.req_hist_rejected) + " · " + RequestNotifier.reasonText(it.reason);
            case "expired": return "⌛ " + getString(R.string.req_hist_expired);
            default: return "… " + getString(R.string.req_hist_pending);
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        alive = true;
        load();
    }

    @Override
    protected void onStop() {
        alive = false;
        super.onStop();
    }

    private void load() {
        RequestSettings s = RequestSettings.get(this);
        final String base = RequestApi.normalizeBaseUrl(s.baseUrl());
        final String tok = s.token();
        if (base.isEmpty() || tok.isEmpty()) {
            empty.setText(R.string.req_test_need_fields);
            empty.setVisibility(View.VISIBLE);
            return;
        }
        empty.setText(R.string.req_hist_loading);
        empty.setVisibility(View.VISIBLE);
        new Thread(() -> {
            List<RequestApi.HistoryItem> res = null;
            String error = null;
            try {
                res = new RequestApi(base, tok).history(60);
            } catch (IOException e) {
                error = e.getMessage() == null ? "Sambungan gagal" : e.getMessage();
            }
            final List<RequestApi.HistoryItem> fr = res;
            final String fe = error;
            runOnUiThread(() -> {
                if (!alive || isFinishing()) {
                    return;
                }
                if (fr != null) {
                    items.clear();
                    items.addAll(fr);
                    adapter.notifyDataSetChanged();
                    empty.setText(R.string.req_hist_empty);
                    empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
                } else {
                    empty.setText(fe);
                    empty.setVisibility(View.VISIBLE);
                }
            });
        }).start();
    }
}
