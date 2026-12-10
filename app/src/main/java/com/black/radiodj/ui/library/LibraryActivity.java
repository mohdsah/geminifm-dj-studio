package com.black.radiodj.ui.library;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.LibraryModel;
import com.black.radiodj.music.LibraryStore;
import com.black.radiodj.music.MusicLibraryManager;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.music.PlaylistManager;
import com.black.radiodj.music.TrackImporter;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.utils.AudioPermissionHelper;
import com.black.radiodj.ui.nav.BottomNav;
import com.black.radiodj.utils.SystemBars;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Music Library manual: pengguna menambah lagu sendiri melalui pemilih fail sistem (tiada imbasan automatik, jadi
 * nota suara WhatsApp dan fail lain tidak masuk) dan menyusunnya dalam folder buatan sendiri.
 */
public class LibraryActivity extends AppCompatActivity {

    private final ExecutorService importer = Executors.newSingleThreadExecutor();
    private LibraryStore store;
    private String selectedFolder = LibraryModel.FOLDER_ALL;
    private boolean sortAscending = true;
    private boolean notificationAsked;
    private PlayerConnection connection;
    private TrackAdapter adapter;

    private EditText searchInput;
    private MaterialButton btnSortAz;
    private MaterialButton btnSortZa;
    private MaterialButton btnAddSongs;
    private MaterialButton btnFolderManage;
    private LinearLayout folderChips;
    private TextView trackCount;
    private TextView emptyMessage;
    private ListView listTracks;

    private final ActivityResultLauncher<Intent> pickLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    result -> onSongsPicked(result.getData()));

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> { });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_library);
        SystemBars.apply(this);
        BottomNav.attach(this, BottomNav.Tab.LIBRARY);
        bindViews();
        store = LibraryStore.getInstance(this);

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager player) {
            }

            @Override
            public void onPlayerDisconnected() {
            }
        });

        adapter = new TrackAdapter(this, R.string.btn_add, this::addToPlaylist);
        listTracks.setAdapter(adapter);
        listTracks.setOnItemClickListener((parent, view, position, id) -> playFrom(position));
        listTracks.setOnItemLongClickListener((parent, view, position, id) -> {
            showTrackMenu(adapter.getItem(position));
            return true;
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilter();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        btnSortAz.setOnClickListener(v -> {
            sortAscending = true;
            applyFilter();
        });
        btnSortZa.setOnClickListener(v -> {
            sortAscending = false;
            applyFilter();
        });
        btnAddSongs.setOnClickListener(v -> pickSongs());
        btnFolderManage.setOnClickListener(v -> showFolderMenu());
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        connection.unbind();
    }

    @Override
    protected void onDestroy() {
        importer.shutdownNow();
        super.onDestroy();
    }

    private void bindViews() {
        searchInput = findViewById(R.id.search_input);
        btnSortAz = findViewById(R.id.btn_sort_az);
        btnSortZa = findViewById(R.id.btn_sort_za);
        btnAddSongs = findViewById(R.id.btn_add_songs);
        btnFolderManage = findViewById(R.id.btn_folder_manage);
        folderChips = findViewById(R.id.folder_chips);
        trackCount = findViewById(R.id.track_count);
        emptyMessage = findViewById(R.id.empty_message);
        listTracks = findViewById(R.id.list_tracks);
    }

    private boolean isRealFolder(String id) {
        return !LibraryModel.FOLDER_ALL.equals(id) && !LibraryModel.FOLDER_NONE.equals(id);
    }

    // ---------- Paparan ----------

    private void refresh() {
        if (isRealFolder(selectedFolder) && store.folder(selectedFolder) == null) {
            selectedFolder = LibraryModel.FOLDER_ALL; // folder dipadam
        }
        FolderChips.bind(this, folderChips, store, selectedFolder, true, new FolderChips.Listener() {
            @Override
            public void onSelect(String folderId) {
                selectedFolder = folderId;
                refresh();
            }

            @Override
            public void onNewFolder() {
                showNewFolderDialog("");
            }
        });
        LibraryModel.Folder current = isRealFolder(selectedFolder) ? store.folder(selectedFolder) : null;
        btnAddSongs.setText(current == null ? getString(R.string.lib_add_songs)
                : getString(R.string.lib_add_songs_to, current.name));
        btnFolderManage.setVisibility(current == null ? View.GONE : View.VISIBLE);
        applyFilter();
    }

    private void applyFilter() {
        List<AudioTrack> base = store.tracksIn(selectedFolder);
        String query = searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<AudioTrack> filtered = new ArrayList<>();
        for (AudioTrack track : base) {
            if (query.isEmpty() || matches(track, query)) {
                filtered.add(track);
            }
        }
        MusicLibraryManager.sortByTitle(filtered, sortAscending);
        adapter.setItems(filtered);
        trackCount.setText(getString(R.string.track_count_format, base.size()));

        if (store.count(LibraryModel.FOLDER_ALL) == 0) {
            emptyMessage.setText(R.string.lib_empty_library);
        } else if (base.isEmpty()) {
            emptyMessage.setText(R.string.lib_empty_folder);
        } else {
            emptyMessage.setText(R.string.empty_search);
        }
        emptyMessage.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private boolean matches(AudioTrack track, String query) {
        return track.title.toLowerCase(Locale.ROOT).contains(query)
                || track.artist.toLowerCase(Locale.ROOT).contains(query)
                || track.album.toLowerCase(Locale.ROOT).contains(query);
    }

    // ---------- Tambah lagu (pemilih fail sistem) ----------

    private void pickSongs() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("audio/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        pickLauncher.launch(intent);
    }

    private void onSongsPicked(Intent data) {
        if (data == null) {
            return;
        }
        final List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null) {
                    uris.add(u);
                }
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }
        int notPersisted = 0;
        for (Uri uri : uris) {
            try {
                // Supaya lagu masih boleh dimain selepas aplikasi dibuka semula.
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (SecurityException | IllegalArgumentException e) {
                notPersisted++;
            }
        }
        final int warn = notPersisted;
        final String target = isRealFolder(selectedFolder) ? selectedFolder : LibraryModel.FOLDER_NONE;
        Toast.makeText(this, R.string.lib_importing, Toast.LENGTH_SHORT).show();
        importer.execute(() -> {
            TrackImporter.Result result = TrackImporter.read(getApplicationContext(), uris);
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                int added = store.addTracks(result.tracks, target);
                int skipped = uris.size() - added;
                String msg = added == 0 ? getString(R.string.lib_toast_none_added)
                        : skipped > 0 ? getString(R.string.lib_toast_added_skipped, added, skipped)
                        : getString(R.string.lib_toast_added, added);
                if (warn > 0) {
                    msg += "\n" + getString(R.string.lib_toast_not_persisted, warn);
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                refresh();
            });
        });
    }

    // ---------- Folder ----------

    private FrameLayout padded(View child) {
        FrameLayout box = new FrameLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(child);
        return box;
    }

    private EditText nameInput(String initial) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(R.string.lib_hint_folder_name);
        input.setSingleLine(true);
        input.setText(initial);
        input.setSelection(input.getText().length());
        return input;
    }

    private void showNewFolderDialog(String initial) {
        EditText input = nameInput(initial);
        new AlertDialog.Builder(this)
                .setTitle(R.string.lib_dialog_new_folder)
                .setView(padded(input))
                .setPositiveButton(R.string.lib_btn_create, (d, w) -> {
                    String name = input.getText().toString();
                    String error = store.validateFolderName(name, null);
                    if (error != null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                        showNewFolderDialog(name);
                        return;
                    }
                    LibraryModel.Folder f = store.createFolder(name);
                    if (f != null) {
                        selectedFolder = f.id;
                        Toast.makeText(this, getString(R.string.lib_toast_folder_created, f.name),
                                Toast.LENGTH_SHORT).show();
                        refresh();
                    }
                })
                .setNeutralButton(R.string.lib_btn_suggested, (d, w) -> {
                    int n = store.addSuggestedFolders();
                    Toast.makeText(this, getString(R.string.lib_toast_suggested, n), Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(R.string.lib_btn_cancel, null)
                .show();
    }

    private void showFolderMenu() {
        LibraryModel.Folder f = store.folder(selectedFolder);
        if (f == null) {
            return;
        }
        String[] items = {getString(R.string.lib_menu_rename), getString(R.string.lib_menu_delete)};
        new AlertDialog.Builder(this)
                .setTitle(f.name)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        showRenameDialog(f, f.name);
                    } else {
                        confirmDelete(f);
                    }
                })
                .show();
    }

    private void showRenameDialog(LibraryModel.Folder f, String initial) {
        EditText input = nameInput(initial);
        new AlertDialog.Builder(this)
                .setTitle(R.string.lib_dialog_rename_folder)
                .setView(padded(input))
                .setPositiveButton(R.string.lib_btn_save, (d, w) -> {
                    String name = input.getText().toString();
                    String error = store.validateFolderName(name, f.id);
                    if (error != null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                        showRenameDialog(f, name);
                        return;
                    }
                    store.renameFolder(f.id, name);
                    Toast.makeText(this, R.string.lib_toast_folder_renamed, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(R.string.lib_btn_cancel, null)
                .show();
    }

    private void confirmDelete(LibraryModel.Folder f) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.lib_menu_delete)
                .setMessage(getString(R.string.lib_confirm_delete, f.name))
                .setPositiveButton(R.string.lib_btn_delete, (d, w) -> {
                    store.deleteFolder(f.id);
                    selectedFolder = LibraryModel.FOLDER_ALL;
                    Toast.makeText(this, R.string.lib_toast_folder_deleted, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNegativeButton(R.string.lib_btn_cancel, null)
                .show();
    }

    // ---------- Tindakan lagu ----------

    private void showTrackMenu(AudioTrack track) {
        String[] items = {
                getString(R.string.lib_menu_add_playlist),
                getString(R.string.lib_menu_move),
                getString(R.string.lib_menu_remove)
        };
        new AlertDialog.Builder(this)
                .setTitle(track.title)
                .setItems(items, (d, which) -> {
                    if (which == 0) {
                        addToPlaylist(track);
                    } else if (which == 1) {
                        showMoveDialog(track);
                    } else {
                        store.removeTrack(track.uri);
                        Toast.makeText(this, R.string.lib_toast_removed, Toast.LENGTH_SHORT).show();
                        refresh();
                    }
                })
                .show();
    }

    private void showMoveDialog(AudioTrack track) {
        List<LibraryModel.Folder> folders = store.folders();
        String[] names = new String[folders.size() + 1];
        names[0] = getString(R.string.lib_folder_none);
        for (int i = 0; i < folders.size(); i++) {
            names[i + 1] = folders.get(i).name;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.lib_title_move)
                .setItems(names, (d, which) -> {
                    String target = which == 0 ? LibraryModel.FOLDER_NONE : folders.get(which - 1).id;
                    store.moveTrack(track.uri, target);
                    Toast.makeText(this, R.string.lib_toast_moved, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .show();
    }

    private void playFrom(int position) {
        requestNotificationPermissionIfNeeded();
        connection.playQueue(adapter.getItems(), position);
    }

    /** Pilih playlist sasaran supaya lagu tidak bercampur (My Playlist, AutoDJ atau playlist kategori). */
    private void addToPlaylist(AudioTrack track) {
        final PlaylistManager playlists = PlaylistManager.getInstance(this);
        final List<PlaylistManager.Summary> lists = playlists.summaries();
        String[] names = new String[lists.size()];
        for (int i = 0; i < lists.size(); i++) {
            names[i] = lists.get(i).name;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.playlist_choose)
                .setItems(names, (d, which) -> {
                    PlaylistManager.Summary target = lists.get(which);
                    boolean added = playlists.addTrack(target.id, track);
                    Toast.makeText(this, added
                                    ? getString(R.string.playlist_toast_added_to, target.name)
                                    : getString(R.string.playlist_toast_exists, target.name),
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    /** Notifikasi kawalan muzik memerlukan permission pada Android 13 ke atas. Diminta sekali sahaja. */
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !notificationAsked
                && !AudioPermissionHelper.hasNotificationPermission(this)) {
            notificationAsked = true;
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }
}
