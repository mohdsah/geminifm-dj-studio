package com.black.radiodj.ui.server;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.black.radiodj.ui.nav.BottomNav;
import com.black.radiodj.utils.SystemBars;

import com.black.radiodj.R;
import com.black.radiodj.streaming.ServerConfig;
import com.black.radiodj.streaming.ServerConnectionTester;
import com.black.radiodj.streaming.ServerManager;
import com.black.radiodj.streaming.StreamingConfig;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Senarai pelayan tersimpan. Klik = jadikan aktif. Tekan lama = edit, uji, atau padam. */
public class ServerConfigActivity extends AppCompatActivity {

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<ServerConfig> servers = new ArrayList<>();
    private ServerManager manager;
    private ArrayAdapter<String> adapter;
    private ListView list;
    private TextView emptyMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_server_config);
        SystemBars.apply(this);
        BottomNav.attach(this, BottomNav.Tab.SERVER);
        manager = new ServerManager(this);
        list = findViewById(R.id.list_servers);
        emptyMessage = findViewById(R.id.server_empty);
        adapter = new ArrayAdapter<>(this, R.layout.item_saved_server, R.id.server_line, new ArrayList<>());
        list.setAdapter(adapter);

        list.setOnItemClickListener((parent, view, position, id) -> {
            manager.setActiveId(servers.get(position).getId());
            Toast.makeText(this, R.string.server_set_active, Toast.LENGTH_SHORT).show();
            refresh();
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            showActions(servers.get(position));
            return true;
        });
        findViewById(R.id.btn_add_server).setOnClickListener(v ->
                startActivity(new Intent(this, ServerEditActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        servers.clear();
        servers.addAll(manager.list());
        String active = manager.getActiveId();
        List<String> lines = new ArrayList<>();
        for (ServerConfig c : servers) {
            String prefix = c.getId().equals(active) ? "[AKTIF] " : "";
            lines.add(prefix + c.getName() + "\n" + c.getType().name() + "  " + c.getHost() + ":" + c.getPort()
                    + "  " + (c.getType() == ServerConfig.Type.SHOUTCAST ? "stream " + c.getStreamId() : c.getMount()));
        }
        adapter.clear();
        adapter.addAll(lines);
        emptyMessage.setVisibility(servers.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showActions(ServerConfig c) {
        String[] items = {
                getString(R.string.action_edit),
                getString(R.string.action_test_connection),
                getString(R.string.action_test_source),
                getString(R.string.action_delete)
        };
        new AlertDialog.Builder(this)
                .setTitle(c.getName())
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        Intent i = new Intent(this, ServerEditActivity.class);
                        i.putExtra(ServerEditActivity.EXTRA_SERVER_ID, c.getId());
                        startActivity(i);
                    } else if (which == 1) {
                        runTest(c.toStreamingConfig(), false);
                    } else if (which == 2) {
                        confirmTestSource(c);
                    } else {
                        confirmDelete(c);
                    }
                })
                .show();
    }

    private void confirmTestSource(ServerConfig c) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.test_title_source)
                .setMessage(R.string.test_source_warning)
                .setPositiveButton(R.string.btn_continue, (d, w) -> runTest(c.toStreamingConfig(), true))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void confirmDelete(ServerConfig c) {
        new AlertDialog.Builder(this)
                .setTitle(c.getName())
                .setMessage(R.string.confirm_delete)
                .setPositiveButton(R.string.btn_delete, (d, w) -> {
                    try {
                        manager.delete(c.getId());
                        if (c.getId().equals(manager.getActiveId())) {
                            manager.setActiveId("");
                        }
                        Toast.makeText(this, R.string.server_deleted, Toast.LENGTH_SHORT).show();
                        refresh();
                    } catch (IOException e) {
                        Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    /** Ujian rangkaian dan source dijalankan pada thread latar, bukan UI thread. */
    private void runTest(StreamingConfig config, boolean sourceTest) {
        new Thread(() -> {
            ServerConnectionTester.Result result = sourceTest
                    ? ServerConnectionTester.testSourceHandshake(config, true)
                    : ServerConnectionTester.testReachability(config);
            main.post(() -> showResult(sourceTest
                    ? getString(R.string.test_title_source)
                    : getString(R.string.test_title_reachability), result));
        }, "server-test").start();
    }

    private void showResult(String title, ServerConnectionTester.Result result) {
        if (isFinishing()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (ServerConnectionTester.Step s : result.steps) {
            sb.append(s.name).append(": ").append((!s.tested ? "BELUM DIUJI" : s.ok ? "OK" : "GAGAL"))
                    .append("\n").append(s.detail).append("\n\n");
        }
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(sb.toString().trim())
                .setPositiveButton(R.string.btn_ok, null)
                .show();
    }
}
