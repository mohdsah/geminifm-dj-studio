package com.black.radiodj.ui.mixer;

import android.Manifest;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.black.radiodj.utils.NotificationAccess;
import android.os.Build;
import com.black.radiodj.utils.SystemBars;

import com.black.radiodj.R;
import com.black.radiodj.audio.AudioMixerController;
import com.black.radiodj.audio.AudioMixerEngine;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.AutoDjPlanner;
import com.black.radiodj.music.AutoDjSource;
import com.black.radiodj.music.PlaylistManager;
import com.black.radiodj.music.PlaylistModel;
import com.black.radiodj.music.LibraryModel;
import com.black.radiodj.music.LibraryStore;
import com.black.radiodj.music.MusicLibraryManager;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.service.LiveSessionStarter;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.streaming.LiveSnapshot;
import com.black.radiodj.streaming.StreamingEngine;
import com.black.radiodj.streaming.StreamingStatus;
import com.black.radiodj.ui.library.FolderChips;
import com.black.radiodj.ui.library.LibraryActivity;
import com.black.radiodj.ui.library.TrackAdapter;
import com.black.radiodj.ui.nav.BottomNav;
import com.black.radiodj.utils.TimeFormat;
import com.black.radiodj.utils.PermissionHelper;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * DJ Mixer: muzik (MP3 dari playlist) + mikrofon, dicampur dalam AudioMixerEngine.
 * Campuran ini juga ialah sumber siaran: butang GO LIVE menghantarnya ke pelayan aktif.
 */
public class DjMixerActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PlayerConnection connection;
    private AudioMixerController mixer;
    private StreamingEngine streaming;
    private int tickCount;
    private boolean updatingSeek;

    private TextView engineStatus;
    private TextView musicTitle;
    private TextView musicArtist;
    private TextView musicStatus;
    private TextView musicVolumeValue;
    private TextView micStatus;
    private TextView micVolumeValue;
    private TextView micNote;
    private TextView masterVolumeValue;
    private SeekBar musicVolumeSeek;
    private SeekBar micVolumeSeek;
    private SeekBar masterVolumeSeek;
    private ProgressBar musicMeter;
    private ProgressBar micMeter;
    private ProgressBar outputMeter;
    private MaterialButton engineToggle;
    private MaterialButton musicMute;
    private MaterialButton musicPrev;
    private MaterialButton musicPlay;
    private MaterialButton musicNext;
    private MaterialButton micToggle;
    private MaterialButton micMute;
    private MaterialButton masterMute;
    private MaterialButton micGateToggle;
    private MaterialButton monitorToggle;
    private TextView monitorNote;
    private View[] segments;
    private View[] sections;
    private LibraryStore libraryStore;
    private TrackAdapter pickerAdapter;
    private String pickerFolder = LibraryModel.FOLDER_ALL;
    private EditText pickerSearch;
    private ListView pickerList;
    private TextView pickerEmpty;
    private LinearLayout pickerChips;
    private static final int[] JINGLE_STEPS = {0, 3, 5, 8};
    private SharedPreferences autoPrefs;
    private MaterialButton btnAutoDj;
    private MaterialButton btnAutoShuffle;
    private MaterialButton btnAutoJingle;
    private MaterialButton btnAutoStop;
    private MaterialButton btnAutoCrossfade;
    private MaterialButton btnAutoBattery;
    private MaterialButton btnAutoRequests;
    private static final int[] CROSSFADE_STEPS_MS = {0, 2000, 4000, 6000};
    private MaterialButton btnMicGrant;
    private TextView mixLiveStatus;
    private TextView mixLiveMessage;
    private TextView mixLiveStats;
    private MaterialButton btnGoLive;
    private MaterialButton btnStopLive;
    private MaterialButton musicRepeat;

    private final StreamingEngine.Listener streamListener = this::renderLive;

    private final AudioMixerController.Listener mixerListener = new AudioMixerController.Listener() {
        @Override
        public void onMixerChanged() {
            render();
        }

        @Override
        public void onMixerMessage(String message) {
            Toast.makeText(DjMixerActivity.this, message, Toast.LENGTH_LONG).show();
        }
    };

    private final ActivityResultLauncher<String> micPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    enableMic();
                }
                render();
            });

    private final Runnable meterTicker = new Runnable() {
        @Override
        public void run() {
            updateMeters();
            if (++tickCount % 5 == 0) {
                renderLive();
            }
            handler.postDelayed(this, 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dj_mixer);
        SystemBars.apply(this);
        BottomNav.attach(this, BottomNav.Tab.MIXER);
        bindViews();

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager player) {
                mixer = connection.mixer();
                if (mixer != null) {
                    mixer.addListener(mixerListener);
                }
                streaming = connection.streaming();
                if (streaming != null) {
                    streaming.addListener(streamListener);
                }
                render();
            }

            @Override
            public void onPlayerDisconnected() {
                if (mixer != null) {
                    mixer.removeListener(mixerListener);
                }
                if (streaming != null) {
                    streaming.removeListener(streamListener);
                }
                mixer = null;
                streaming = null;
                render();
            }
        });

        setupListeners();
        render();
    }

    @Override
    protected void onStart() {
        super.onStart();
        refreshPicker();
        connection.bind();
        handler.removeCallbacks(meterTicker);
        handler.post(meterTicker);
    }

    @Override
    protected void onStop() {
        super.onStop();
        handler.removeCallbacks(meterTicker);
        // Mixer dan siaran kekal berjalan dalam PlayerService apabila skrin ditutup.
        if (mixer != null) {
            mixer.removeListener(mixerListener);
        }
        if (streaming != null) {
            streaming.removeListener(streamListener);
        }
        connection.unbind();
        mixer = null;
        streaming = null;
    }

    private boolean notificationAsked;
    private final ActivityResultLauncher<String> notificationLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    /** Minta izin notifikasi (Android 13+) sekali sahaja semasa memulakan siaran; tidak menyekat siaran. */
    private void askNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationAsked
                && !NotificationAccess.isGranted(this)) {
            notificationAsked = true;
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void bindViews() {
        engineStatus = findViewById(R.id.engine_status);
        engineToggle = findViewById(R.id.engine_toggle);
        masterVolumeSeek = findViewById(R.id.master_volume_seek);
        masterVolumeValue = findViewById(R.id.master_volume_value);
        masterMute = findViewById(R.id.master_mute);
        outputMeter = findViewById(R.id.output_meter);
        musicTitle = findViewById(R.id.music_title);
        musicArtist = findViewById(R.id.music_artist);
        musicStatus = findViewById(R.id.music_status);
        musicVolumeSeek = findViewById(R.id.music_volume_seek);
        musicVolumeValue = findViewById(R.id.music_volume_value);
        musicMute = findViewById(R.id.music_mute);
        musicPrev = findViewById(R.id.music_prev);
        musicPlay = findViewById(R.id.music_play);
        musicNext = findViewById(R.id.music_next);
        musicMeter = findViewById(R.id.music_meter);
        micStatus = findViewById(R.id.mic_status);
        micToggle = findViewById(R.id.mic_toggle);
        micVolumeSeek = findViewById(R.id.mic_volume_seek);
        micVolumeValue = findViewById(R.id.mic_volume_value);
        micMute = findViewById(R.id.mic_mute);
        micGateToggle = findViewById(R.id.mic_gate_toggle);
        monitorToggle = findViewById(R.id.monitor_toggle);
        monitorNote = findViewById(R.id.monitor_note);
        segments = new View[] {findViewById(R.id.seg_music), findViewById(R.id.seg_request),
                findViewById(R.id.seg_mic), findViewById(R.id.seg_master)};
        sections = new View[] {findViewById(R.id.section_music), findViewById(R.id.section_request),
                findViewById(R.id.section_mic), findViewById(R.id.section_master)};
        pickerSearch = findViewById(R.id.picker_search);
        pickerList = findViewById(R.id.picker_list);
        pickerEmpty = findViewById(R.id.picker_empty);
        pickerChips = findViewById(R.id.picker_chips);
        btnAutoDj = findViewById(R.id.btn_autodj);
        btnAutoShuffle = findViewById(R.id.btn_autodj_shuffle);
        btnAutoJingle = findViewById(R.id.btn_autodj_jingle);
        btnAutoStop = findViewById(R.id.btn_autodj_stop);
        btnAutoCrossfade = findViewById(R.id.btn_autodj_crossfade);
        btnAutoBattery = findViewById(R.id.btn_autodj_battery);
        btnAutoRequests = findViewById(R.id.btn_autodj_requests);
        micMeter = findViewById(R.id.mic_meter);
        micNote = findViewById(R.id.mic_note);
        btnMicGrant = findViewById(R.id.btn_mic_grant);
        mixLiveStatus = findViewById(R.id.mix_live_status);
        mixLiveMessage = findViewById(R.id.mix_live_message);
        mixLiveStats = findViewById(R.id.mix_live_stats);
        btnGoLive = findViewById(R.id.btn_mix_go_live);
        btnStopLive = findViewById(R.id.btn_mix_stop_live);
        musicRepeat = findViewById(R.id.music_repeat);
        findViewById(R.id.music_pick_songs).setOnClickListener(
                v -> startActivity(new Intent(this, LibraryActivity.class)));
    }

    private void setupListeners() {
        setupPicker();
        setupAutoDj();
        for (int i = 0; i < segments.length; i++) {
            final int index = i;
            segments[i].setOnClickListener(v -> showSection(index));
        }
        showSection(0);
        btnGoLive.setOnClickListener(v -> goLive());
        btnStopLive.setOnClickListener(v -> {
            if (streaming != null) {
                streaming.stopStreaming();
            }
        });
        micGateToggle.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.setMicGateOn(!mixer.isMicGateOn());
            }
        });
        monitorToggle.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.setMonitorOn(!mixer.isMonitorOn());
            }
        });
        musicRepeat.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.setRepeatAll(!mixer.isRepeatAll());
            }
        });

        engineToggle.setOnClickListener(v -> {
            if (mixer == null) {
                toastNotConnected();
                return;
            }
            if (mixer.isEngineRunning()) {
                mixer.stopEngine();
            } else {
                PlayerConnection.startServiceForeground(this);
                mixer.startEngine();
            }
        });

        musicPlay.setOnClickListener(v -> {
            if (mixer != null) mixer.toggleMusic();
        });
        musicPrev.setOnClickListener(v -> {
            if (mixer != null) mixer.previousMusic();
        });
        musicNext.setOnClickListener(v -> {
            if (mixer != null) mixer.nextMusic();
        });
        musicMute.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.getEngine().setMusicMuted(!mixer.getEngine().isMusicMuted());
                render();
            }
        });

        micToggle.setOnClickListener(v -> {
            if (mixer == null) {
                toastNotConnected();
                return;
            }
            if (mixer.isMicCapturing()) {
                mixer.setMicOn(false);
            } else {
                requestMic();
            }
        });
        micMute.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.getEngine().setMicMuted(!mixer.getEngine().isMicMuted());
                render();
            }
        });
        btnMicGrant.setOnClickListener(v -> requestMic());

        masterMute.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.getEngine().setMasterMuted(!mixer.getEngine().isMasterMuted());
                render();
            }
        });

        musicVolumeSeek.setOnSeekBarChangeListener(volumeListener(percent -> {
            if (mixer != null) mixer.getEngine().setMusicVolume(percent / 100f);
            musicVolumeValue.setText(getString(R.string.percent_format, percent));
        }));
        micVolumeSeek.setOnSeekBarChangeListener(volumeListener(percent -> {
            if (mixer != null) mixer.getEngine().setMicVolume(percent / 100f);
            micVolumeValue.setText(getString(R.string.percent_format, percent));
        }));
        masterVolumeSeek.setOnSeekBarChangeListener(volumeListener(percent -> {
            if (mixer != null) mixer.getEngine().setMasterVolume(percent / 100f);
            masterVolumeValue.setText(getString(R.string.percent_format, percent));
        }));
    }

    private interface PercentChanged {
        void onChanged(int percent);
    }

    private SeekBar.OnSeekBarChangeListener volumeListener(PercentChanged callback) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    callback.onChanged(progress);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                updatingSeek = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                updatingSeek = false;
            }
        };
    }

    /** Terangkan kegunaan mikrofon sebelum meminta permission. */
    private void requestMic() {
        if (PermissionHelper.hasMicPermission(this)) {
            enableMic();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.mic_rationale_title)
                .setMessage(R.string.mic_rationale_message)
                .setPositiveButton(R.string.btn_continue,
                        (dialog, which) -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO))
                .setNegativeButton(R.string.btn_cancel, null)
                .show();
    }

    private void enableMic() {
        if (mixer == null) {
            toastNotConnected();
            return;
        }
        if (!mixer.isEngineRunning()) {
            Toast.makeText(this, R.string.mixer_engine_needed, Toast.LENGTH_SHORT).show();
            return;
        }
        PlayerConnection.startServiceForeground(this);
        mixer.setMicOn(true);
    }

    /** Tab dalaman mixer: hanya satu bahagian dipaparkan pada satu masa supaya halaman tidak panjang. */
    private void showSection(int index) {
        for (int i = 0; i < sections.length; i++) {
            sections[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
            segments[i].setSelected(i == index);
        }
        if (index == 1) {
            refreshPicker();
        }
    }

    // ---------- Pemilih lagu (request pendengar) ----------

    private void setupPicker() {
        libraryStore = LibraryStore.getInstance(this);
        pickerAdapter = new TrackAdapter(this, R.string.lib_btn_next, this::queueNext);
        pickerList.setAdapter(pickerAdapter);
        pickerList.setOnItemClickListener((parent, view, position, id) -> playPicked(position));
        // Senarai dalam ScrollView: sentuhan pada senarai tidak boleh dirampas oleh skrol halaman.
        pickerList.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN || event.getAction() == MotionEvent.ACTION_MOVE) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
            }
            return false;
        });
        pickerSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyPickerFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        refreshPicker();
    }

    private void refreshPicker() {
        if (libraryStore == null) {
            return;
        }
        boolean realFolder = !LibraryModel.FOLDER_ALL.equals(pickerFolder)
                && !LibraryModel.FOLDER_NONE.equals(pickerFolder);
        if (realFolder && libraryStore.folder(pickerFolder) == null) {
            pickerFolder = LibraryModel.FOLDER_ALL; // folder telah dipadam
        }
        FolderChips.bind(this, pickerChips, libraryStore, pickerFolder, false, new FolderChips.Listener() {
            @Override
            public void onSelect(String folderId) {
                pickerFolder = folderId;
                refreshPicker();
            }

            @Override
            public void onNewFolder() {
            }
        });
        applyPickerFilter();
        renderAutoDj();
    }

    private void applyPickerFilter() {
        String query = pickerSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<AudioTrack> filtered = new ArrayList<>();
        for (AudioTrack t : libraryStore.tracksIn(pickerFolder)) {
            if (query.isEmpty() || t.title.toLowerCase(Locale.ROOT).contains(query)
                    || t.artist.toLowerCase(Locale.ROOT).contains(query)) {
                filtered.add(t);
            }
        }
        MusicLibraryManager.sortByTitle(filtered, true);
        pickerAdapter.setItems(filtered);
        pickerEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    // ---------- AutoDJ ----------

    private void setupAutoDj() {
        autoPrefs = getSharedPreferences("black_radio_autodj", MODE_PRIVATE);
        btnAutoDj.setOnClickListener(v -> startAutoDj());
        btnAutoCrossfade.setOnClickListener(v -> {
            int idx = 0;
            for (int i = 0; i < CROSSFADE_STEPS_MS.length; i++) {
                if (CROSSFADE_STEPS_MS[i] == autoCrossfadeMs()) {
                    idx = i;
                }
            }
            int next = CROSSFADE_STEPS_MS[(idx + 1) % CROSSFADE_STEPS_MS.length];
            autoPrefs.edit().putInt("crossfade_ms", next).apply();
            if (mixer != null && mixer.isAutoDjActive()) {
                mixer.setAutoDjCrossfadeMs(next);
            }
            renderAutoDj();
        });
        btnAutoBattery.setOnClickListener(v -> openBatterySettings());
        btnAutoRequests.setOnClickListener(v -> startActivity(
                new android.content.Intent(this, com.black.radiodj.ui.request.ListenerRequestActivity.class)));
        btnAutoStop.setOnClickListener(v -> {
            if (mixer != null) {
                mixer.stopAutoDj();
            }
            renderAutoDj();
        });
        btnAutoShuffle.setOnClickListener(v -> {
            autoPrefs.edit().putBoolean("shuffle", !autoShuffle()).apply();
            renderAutoDj();
        });
        btnAutoJingle.setOnClickListener(v -> {
            int idx = 0;
            for (int i = 0; i < JINGLE_STEPS.length; i++) {
                if (JINGLE_STEPS[i] == autoJingleEvery()) {
                    idx = i;
                }
            }
            autoPrefs.edit().putInt("jingle", JINGLE_STEPS[(idx + 1) % JINGLE_STEPS.length]).apply();
            renderAutoDj();
        });
        renderAutoDj();
    }

    private int autoCrossfadeMs() {
        return autoPrefs.getInt("crossfade_ms", 0);
    }

    private boolean batteryUnrestricted() {
        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    /** Buka tetapan penjimatan bateri supaya Android tidak mematikan app semasa siaran 24 jam. */
    private void openBatterySettings() {
        try {
            startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        } catch (android.content.ActivityNotFoundException e) {
            startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS));
        }
    }

    private boolean autoShuffle() {
        return autoPrefs.getBoolean("shuffle", true);
    }

    private int autoJingleEvery() {
        return autoPrefs.getInt("jingle", 0);
    }

    private String pickerFolderName() {
        if (LibraryModel.FOLDER_ALL.equals(pickerFolder)) {
            return getString(R.string.lib_folder_all);
        }
        if (LibraryModel.FOLDER_NONE.equals(pickerFolder)) {
            return getString(R.string.lib_folder_none);
        }
        LibraryModel.Folder f = libraryStore.folder(pickerFolder);
        return f == null ? getString(R.string.lib_folder_all) : f.name;
    }

    /**
     * Sumber AutoDJ: playlist "AutoDJ" (tab Playlist) jika ada lagu di dalamnya, jika tidak folder yang dipilih
     * pada jubin folder di atas.
     */
    private AutoDjSource currentAutoSource() {
        if (PlaylistManager.getInstance(this).count(PlaylistModel.AUTODJ_ID) > 0) {
            return AutoDjSource.ofPlaylist(PlaylistModel.AUTODJ_ID);
        }
        return AutoDjSource.ofFolder(pickerFolder);
    }

    private String autoSourceLabel(AutoDjSource source) {
        if (source.playlist) {
            return getString(R.string.autodj_source_playlist, PlaylistManager.getInstance(this).count(source.id));
        }
        return pickerFolderName();
    }

    private void renderAutoDj() {
        if (autoPrefs == null || libraryStore == null) {
            return;
        }
        boolean active = mixer != null && mixer.isAutoDjActive();
        btnAutoDj.setText(active ? getString(R.string.autodj_running)
                : getString(R.string.autodj_start, autoSourceLabel(currentAutoSource())));
        btnAutoStop.setVisibility(active ? View.VISIBLE : View.GONE);
        int cf = autoCrossfadeMs();
        btnAutoCrossfade.setText(cf == 0 ? getString(R.string.autodj_crossfade_off)
                : getString(R.string.autodj_crossfade_on, cf / 1000));
        btnAutoBattery.setText(batteryUnrestricted() ? R.string.autodj_battery_ok : R.string.autodj_battery_restricted);
        btnAutoShuffle.setText(autoShuffle() ? R.string.autodj_shuffle_on : R.string.autodj_shuffle_off);
        btnAutoRequests.setText(com.black.radiodj.request.RequestSettings.get(this).isEnabled()
                ? R.string.autodj_requests_on : R.string.autodj_requests_off);
        int every = autoJingleEvery();
        btnAutoJingle.setText(every == 0 ? getString(R.string.autodj_jingle_off)
                : getString(R.string.autodj_jingle_every, every));
    }

    /** Mulakan AutoDJ berterusan daripada playlist AutoDJ (atau folder terpilih) dan siarkan melalui mixer. */
    private void startAutoDj() {
        AutoDjSource source = currentAutoSource();
        if (source.songs(this).isEmpty()) {
            Toast.makeText(this, R.string.autodj_no_songs, Toast.LENGTH_LONG).show();
            return;
        }
        boolean hasJingles = !source.jingles(this).isEmpty();
        AutoDjPlanner.Options options = new AutoDjPlanner.Options();
        options.shuffle = autoShuffle();
        options.jingleEvery = hasJingles ? autoJingleEvery() : 0;
        if (autoJingleEvery() > 0 && !hasJingles) {
            Toast.makeText(this, R.string.autodj_no_jingle_folder, Toast.LENGTH_LONG).show();
        }
        if (!ensureEngineForPicker()) {
            return;
        }
        askNotificationsIfNeeded();
        int planned = mixer.startAutoDj(source, options, autoCrossfadeMs());
        if (planned == 0) {
            Toast.makeText(this, R.string.autodj_no_songs, Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(this, getString(R.string.autodj_started, planned), Toast.LENGTH_SHORT).show();
        }
        renderAutoDj();
    }

    /** Pastikan enjin mixer berjalan supaya lagu yang dipilih disiarkan, bukan hanya dimain tempatan. */
    private boolean ensureEngineForPicker() {
        if (mixer == null) {
            toastNotConnected();
            return false;
        }
        return mixer.isEngineRunning() || mixer.startEngine();
    }

    /** Ketuk lagu: main sekarang. Giliran ialah senarai yang sedang dipaparkan, jadi Next kekal dalam folder itu. */
    private void playPicked(int position) {
        if (!ensureEngineForPicker()) {
            return;
        }
        askNotificationsIfNeeded();
        connection.playQueue(pickerAdapter.getItems(), position);
    }

    /** Butang Seterusnya: sisip selepas lagu semasa; jika tiada lagu dimainkan, main terus. */
    private void queueNext(AudioTrack track) {
        if (!ensureEngineForPicker()) {
            return;
        }
        MusicPlayerManager p = connection.player();
        if (p == null) {
            toastNotConnected();
            return;
        }
        if (!mixer.isMusicLoaded()) {
            List<AudioTrack> items = pickerAdapter.getItems();
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).uri.equals(track.uri)) {
                    connection.playQueue(items, i);
                    return;
                }
            }
        }
        p.insertNext(track);
        Toast.makeText(this, getString(R.string.lib_toast_next, track.title), Toast.LENGTH_SHORT).show();
    }

    /** Hantar campuran mixer (lagu + mikrofon) ke pelayan aktif. Muzik dimulakan jika ada giliran lagu. */
    private void goLive() {
        askNotificationsIfNeeded();
        if (mixer == null || streaming == null) {
            toastNotConnected();
            return;
        }
        boolean hadQueue = mixer.hasMusicQueue();
        String error = LiveSessionStarter.start(this, mixer, streaming, true);
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show();
        } else if (!hadQueue) {
            Toast.makeText(this, R.string.live_without_music, Toast.LENGTH_LONG).show();
        }
    }

    private void renderLive() {
        LiveSnapshot snap = streaming == null ? LiveSnapshot.offline() : streaming.snapshot();
        StreamingStatus status = snap.status;
        boolean onAir = status == StreamingStatus.LIVE;
        mixLiveStatus.setText(status.getLabel());
        mixLiveStatus.setBackgroundResource(onAir ? R.drawable.bg_badge_live
                : status == StreamingStatus.ERROR ? R.drawable.bg_badge_error : R.drawable.bg_badge_offline);
        mixLiveStatus.setTextColor(getColor(onAir ? R.color.red_live
                : status == StreamingStatus.ERROR ? R.color.warning : R.color.text_muted));
        mixLiveMessage.setText(streaming == null ? getString(R.string.state_disconnected) : snap.message);
        mixLiveStats.setText(snap.busy
                ? String.format(Locale.US, "%.1f kbps  •  %s", snap.uploadKbps,
                        TimeFormat.formatDuration(snap.broadcastMs / 1000L))
                : getString(R.string.value_unknown));
        btnGoLive.setEnabled(streaming != null && mixer != null && !snap.busy);
        btnStopLive.setEnabled(snap.busy);
        musicRepeat.setText(mixer != null && mixer.isRepeatAll() ? R.string.btn_repeat_on : R.string.btn_repeat_off);
    }

    private void toastNotConnected() {
        Toast.makeText(this, R.string.state_disconnected, Toast.LENGTH_SHORT).show();
    }

    private void render() {
        renderAutoDj();
        boolean connected = mixer != null;
        AudioMixerEngine engine = connected ? mixer.getEngine() : null;
        boolean running = connected && mixer.isEngineRunning();
        boolean micOn = connected && mixer.isMicCapturing();
        boolean micPermitted = PermissionHelper.hasMicPermission(this);

        if (!connected) {
            engineStatus.setText(R.string.state_disconnected);
        } else if (running) {
            engineStatus.setText(R.string.engine_running);
        } else {
            engineStatus.setText(R.string.engine_stopped);
        }
        engineToggle.setText(running ? R.string.btn_stop_engine : R.string.btn_start_engine);
        engineToggle.setEnabled(connected);
        renderLive();

        AudioTrack track = connected ? mixer.getCurrentMusicTrack() : null;
        musicTitle.setText(track == null ? getString(R.string.no_track) : track.title);
        musicArtist.setText(track == null ? "" : track.artist);
        boolean playing = connected && mixer.isMusicPlaying();
        musicStatus.setText(track == null ? R.string.state_idle
                : playing ? R.string.state_playing : R.string.state_paused);
        musicPlay.setText(playing ? R.string.btn_pause : R.string.btn_play);
        musicPlay.setEnabled(running);
        musicPrev.setEnabled(running);
        musicNext.setEnabled(running);
        musicMute.setText(engine != null && engine.isMusicMuted() ? R.string.btn_unmute : R.string.btn_mute);
        musicMute.setEnabled(running);

        micToggle.setText(micOn ? R.string.btn_mic_on : R.string.btn_mic_off);
        micToggle.setEnabled(connected && (running || micOn));
        micStatus.setText(micOn ? R.string.mic_status_on : R.string.mic_status_off);
        micMute.setText(engine != null && engine.isMicMuted() ? R.string.btn_unmute : R.string.btn_mute);
        micMute.setEnabled(micOn);
        micNote.setVisibility(micPermitted ? View.GONE : View.VISIBLE);
        btnMicGrant.setVisibility(micPermitted ? View.GONE : View.VISIBLE);

        micGateToggle.setText(mixer != null && mixer.isMicGateOn() ? R.string.btn_gate_on : R.string.btn_gate_off);
        micGateToggle.setEnabled(connected);
        monitorToggle.setText(connected && mixer.isMonitorOn() ? R.string.btn_monitor_on : R.string.btn_monitor_off);
        monitorToggle.setEnabled(connected);
        monitorNote.setVisibility(connected && mixer.isMonitorAutoMuted() ? View.VISIBLE : View.GONE);
        masterMute.setText(engine != null && engine.isMasterMuted() ? R.string.btn_unmute : R.string.btn_mute);
        masterMute.setEnabled(running);

        if (engine != null && !updatingSeek) {
            setSeek(musicVolumeSeek, musicVolumeValue, Math.round(engine.getMusicVolume() * 100));
            setSeek(micVolumeSeek, micVolumeValue, Math.round(engine.getMicVolume() * 100));
            setSeek(masterVolumeSeek, masterVolumeValue, Math.round(engine.getMasterVolume() * 100));
        }
        updateMeters();
    }

    private void setSeek(SeekBar bar, TextView value, int percent) {
        if (bar.getProgress() != percent) {
            bar.setProgress(percent);
        }
        value.setText(getString(R.string.percent_format, percent));
    }

    private void updateMeters() {
        if (mixer == null) {
            musicMeter.setProgress(0);
            micMeter.setProgress(0);
            outputMeter.setProgress(0);
            return;
        }
        AudioMixerEngine engine = mixer.getEngine();
        musicMeter.setProgress(Math.round(engine.getMusicLevel() * 100));
        micMeter.setProgress(Math.round(engine.getMicLevel() * 100));
        outputMeter.setProgress(Math.round(engine.getMasterLevel() * 100));
    }
}
