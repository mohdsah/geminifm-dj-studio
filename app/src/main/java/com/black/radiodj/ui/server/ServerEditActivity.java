package com.black.radiodj.ui.server;

import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.black.radiodj.utils.SystemBars;

import com.black.radiodj.R;
import com.black.radiodj.streaming.ServerConfig;
import com.black.radiodj.streaming.ServerManager;

import java.io.IOException;

/**
 * Borang pelayan. SHOUTcast dan Icecast mempunyai medan sendiri.
 * Medan jenis yang tidak dipilih disembunyikan dan dikosongkan semasa simpan,
 * supaya tetapan SHOUTcast dan Icecast tidak bercampur.
 */
public class ServerEditActivity extends AppCompatActivity {

    public static final String EXTRA_SERVER_ID = "server_id";

    private ServerManager manager;
    private ServerConfig editing;
    private EditText name;
    private EditText host;
    private EditText port;
    private EditText mount;
    private EditText streamId;
    private EditText username;
    private EditText password;
    private EditText adminPassword;
    private android.widget.CheckBox takeover;
    private EditText bitrate;
    private EditText station;
    private RadioGroup typeGroup;
    private CheckBox tls;
    private LinearLayout sectionShoutcast;
    private LinearLayout sectionIcecast;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_server_edit);
        SystemBars.apply(this);
        manager = new ServerManager(this);
        name = findViewById(R.id.edit_name);
        host = findViewById(R.id.edit_host);
        port = findViewById(R.id.edit_port);
        mount = findViewById(R.id.edit_mount);
        streamId = findViewById(R.id.edit_stream_id);
        username = findViewById(R.id.edit_username);
        password = findViewById(R.id.edit_password);
        adminPassword = findViewById(R.id.edit_admin_password);
        takeover = findViewById(R.id.edit_takeover);
        bitrate = findViewById(R.id.edit_bitrate);
        station = findViewById(R.id.edit_station);
        typeGroup = findViewById(R.id.edit_type_group);
        tls = findViewById(R.id.check_tls);
        sectionShoutcast = findViewById(R.id.section_shoutcast);
        sectionIcecast = findViewById(R.id.section_icecast);

        String id = getIntent().getStringExtra(EXTRA_SERVER_ID);
        editing = id == null ? null : manager.get(id);
        if (editing != null) {
            fill(editing);
        } else {
            // Profil baharu diisi awal untuk pelayan GEMINIFM (SHOUTcast v1). Hanya katasandi perlu dimasukkan.
            typeGroup.check(R.id.edit_type_shoutcast);
            name.setText(R.string.default_server_name);
            host.setText(R.string.default_server_host);
            port.setText(R.string.default_server_port);
            streamId.setText("0");
            bitrate.setText("128");
            station.setText("GEMINIFM");
        }

        typeGroup.setOnCheckedChangeListener((group, checkedId) -> applyType());
        applyType();

        findViewById(R.id.btn_cancel).setOnClickListener(v -> finish());
        findViewById(R.id.btn_save).setOnClickListener(v -> save());
    }

    private boolean isShoutcast() {
        return typeGroup.getCheckedRadioButtonId() == R.id.edit_type_shoutcast;
    }

    /** Tunjuk medan jenis yang dipilih sahaja. Isi lalai Icecast jika kosong. */
    private void applyType() {
        boolean shoutcast = isShoutcast();
        sectionShoutcast.setVisibility(shoutcast ? View.VISIBLE : View.GONE);
        sectionIcecast.setVisibility(shoutcast ? View.GONE : View.VISIBLE);
        if (!shoutcast) {
            if (mount.getText().toString().trim().isEmpty()) {
                mount.setText("/live");
            }
            if (username.getText().toString().trim().isEmpty()) {
                username.setText("source");
            }
        }
    }

    private void fill(ServerConfig c) {
        name.setText(c.getName());
        typeGroup.check(c.getType() == ServerConfig.Type.SHOUTCAST
                ? R.id.edit_type_shoutcast : R.id.edit_type_icecast);
        host.setText(c.getHost());
        port.setText(String.valueOf(c.getPort()));
        tls.setChecked(c.isTls());
        mount.setText(c.getMount());
        streamId.setText(String.valueOf(c.getStreamId()));
        username.setText(c.getUsername());
        password.setText(c.getPassword());
        adminPassword.setText(c.getAdminPassword());
        takeover.setChecked(c.isTakeover());
        bitrate.setText(String.valueOf(c.getBitrateKbps()));
        station.setText(c.getStationName());
    }

    private void save() {
        boolean shoutcast = isShoutcast();
        int portValue;
        int streamValue = 0;
        int bitrateValue;
        try {
            portValue = Integer.parseInt(port.getText().toString().trim());
            bitrateValue = Integer.parseInt(bitrate.getText().toString().trim());
            if (shoutcast) {
                streamValue = Integer.parseInt(streamId.getText().toString().trim());
            }
        } catch (NumberFormatException e) {
            Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show();
            return;
        }

        ServerConfig c = editing != null
                ? editing
                : ServerConfig.create("", shoutcast ? ServerConfig.Type.SHOUTCAST : ServerConfig.Type.ICECAST);
        c.setName(name.getText().toString());
        c.setType(shoutcast ? ServerConfig.Type.SHOUTCAST : ServerConfig.Type.ICECAST);
        c.setHost(host.getText().toString());
        c.setPort(portValue);
        c.setTls(tls.isChecked());
        c.setPassword(password.getText().toString());
        c.setAdminPassword(adminPassword.getText().toString());
        c.setTakeover(takeover.isChecked());
        c.setBitrateKbps(bitrateValue);
        c.setChannels(2);
        c.setStationName(station.getText().toString());

        // Kosongkan medan jenis lain supaya tiada campuran
        if (shoutcast) {
            c.setStreamId(streamValue);
            c.setMount("");
            c.setUsername("");
        } else {
            c.setStreamId(0);
            c.setMount(mount.getText().toString());
            c.setUsername(username.getText().toString());
        }

        String error = c.validate();
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
            return;
        }
        try {
            manager.save(c);
            if (manager.getActiveId().isEmpty()) {
                manager.setActiveId(c.getId());
            }
            Toast.makeText(this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
            finish();
        } catch (IOException e) {
            Toast.makeText(this, e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }
}
