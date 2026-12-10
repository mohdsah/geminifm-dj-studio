package com.black.radiodj.ui.playlist;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.music.LibraryModel;
import com.black.radiodj.music.LibraryStore;
import com.black.radiodj.music.MusicPlayerManager;
import com.black.radiodj.music.PlaylistManager;
import com.black.radiodj.music.PlaylistModel;
import com.black.radiodj.service.PlayerConnection;
import com.black.radiodj.ui.library.TrackAdapter;
import com.black.radiodj.ui.nav.BottomNav;
import com.black.radiodj.utils.SystemBars;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Halaman playlist berbilang: My Playlist, AutoDJ (sumber siaran 24 jam) dan playlist kategori buatan pengguna
 * (contoh Dusun, Iban, Melayu). Setiap playlist mempunyai senarai lagunya sendiri, jadi lagu tidak bercampur.
 */
public class PlaylistActivity extends AppCompatActivity {

    private static final String STATE_SELECTED = "selected_playlist";

    private PlayerConnection connection;
    private PlaylistManager store;
    private TrackAdapter adapter;
    private String selectedId = PlaylistModel.DEFAULT_ID;

    private LinearLayout chips;
    private TextView playlistCount;
    private TextView playlistHint;
    private TextView emptyMessage;
    private ListView listPlaylist;
    private MaterialButton btnPlayAll;
    private MaterialButton btnPlayShuffle;
    private MaterialButton btnAddFolder;
    private MaterialButton btnManage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_playlist);
        SystemBars.apply(this);
        BottomNav.attach(this, BottomNav.Tab.PLAYLIST);

        store = PlaylistManager.getInstance(this);
        if (savedInstanceState != null) {
            selectedId = savedInstanceState.getString(STATE_SELECTED, PlaylistModel.DEFAULT_ID);
        }

        chips = findViewById(R.id.playlist_chips);
        playlistCount = findViewById(R.id.playlist_count);
        playlistHint = findViewById(R.id.playlist_hint);
        emptyMessage = findViewById(R.id.empty_message);
        listPlaylist = findViewById(R.id.list_playlist);
        btnPlayAll = findViewById(R.id.btn_play_all);
        btnPlayShuffle = findViewById(R.id.btn_play_shuffle);
        btnAddFolder = findViewById(R.id.btn_add_folder);
        btnManage = findViewById(R.id.btn_pl_manage);

        connection = new PlayerConnection(this, new PlayerConnection.Callback() {
            @Override
            public void onPlayerConnected(MusicPlayerManager player) {
            }

            @Override
            public void onPlayerDisconnected() {
            }
        });

        adapter = new TrackAdapter(this, true, this::removeFromPlaylist);
        listPlaylist.setAdapter(adapter);
        listPlaylist.setOnItemClickListener((parent, view, position, id) ->
                connection.playQueue(adapter.getItems(), position));
        listPlaylist.setOnItemLongClickListener((parent, view, position, id) -> {
            showTrackMenu(position);
            return true;
        });

        btnPlayAll.setOnClickListener(v -> {
            List<AudioTrack> items = adapter.getItems();
            if (!items.isEmpty()) {
                connection.playQueue(items, 0);
            }
        });
        btnPlayShuffle.setOnClickListener(v -> {
            List<AudioTrack> items = adapter.getItems();
            if (!items.isEmpty()) {
                Collections.shuffle(items);
                connection.playQueue(items, 0);
            }
        });
        btnAddFolder.setOnClickListener(v -> showAddFolderDialog());
        btnManage.setOnClickListener(v -> showManageDialog());
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_SELECTED, selectedId);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onStop() {
        super.onStop();
        connection.unbind();
    }

    // ---------- Paparan ----------

    private void refresh() {
        if (!store.exists(selectedId)) {
            selectedId = PlaylistModel.DEFAULT_ID; // playlist telah dipadam
        }
        bindChips();
        List<AudioTrack> tracks = store.tracks(selectedId);
        adapter.setItems(tracks);
        playlistCount.setText(getString(R.string.track_count_format, tracks.size()));
        playlistHint.setText(PlaylistModel.AUTODJ_ID.equals(selectedId)
                ? R.string.playlist_hint_autodj : R.string.playlist_hint_manual);
        boolean has = !tracks.isEmpty();
        emptyMessage.setVisibility(has ? View.GONE : View.VISIBLE);
        btnPlayAll.setEnabled(has);
        btnPlayShuffle.setEnabled(has);
    }

    private void bindChips() {
        chips.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (PlaylistManager.Summary s : store.summaries()) {
            final String id = s.id;
            addChip(inflater, getString(R.string.lib_chip_format, s.name, s.count), id.equals(selectedId), v -> {
                selectedId = id;
                refresh();
            });
        }
        addChip(inflater, getString(R.string.playlist_new), false, v -> showCreateDialog());
    }

    private void addChip(LayoutInflater inflater, String label, boolean selected, View.OnClickListener click) {
        MaterialButton chip = (MaterialButton) inflater.inflate(
                selected ? R.layout.item_chip_folder_selected : R.layout.item_chip_folder, chips, false);
        chip.setText(label);
        chip.setOnClickListener(click);
        chips.addView(chip);
    }

    // ---------- Playlist ----------

    private EditText nameInput(String initial) {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(R.string.playlist_name_hint);
        input.setSingleLine(true);
        input.setText(initial);
        input.setSelection(input.getText().length());
        return input;
    }

    private void showCreateDialog() {
        EditText input = nameInput("");
        new AlertDialog.Builder(this)
                .setTitle(R.string.playlist_new_title)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText().toString();
                    String error = store.validateName(name, null);
                    if (error != null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                        return;
                    }
                    String id = store.create(name);
                    if (id != null) {
                        selectedId = id;
                        Toast.makeText(this, R.string.playlist_toast_created, Toast.LENGTH_SHORT).show();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showRenameDialog() {
        EditText input = nameInput(store.name(selectedId));
        new AlertDialog.Builder(this)
                .setTitle(R.string.playlist_rename_title)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (d, w) -> {
                    String name = input.getText().toString();
                    String error = store.validateName(name, selectedId);
                    if (error != null) {
                        Toast.makeText(this, error, Toast.LENGTH_LONG).show();
                        return;
                    }
                    store.rename(selectedId, name);
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void showManageDialog() {
        final boolean system = store.isSystem(selectedId);
        final List<Integer> actions = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        if (!system) {
            actions.add(R.string.playlist_manage_rename);
            labels.add(getString(R.string.playlist_manage_rename));
            actions.add(R.string.playlist_manage_delete);
            labels.add(getString(R.string.playlist_manage_delete));
        }
        actions.add(R.string.playlist_manage_clear);
        labels.add(getString(R.string.playlist_manage_clear));
        new AlertDialog.Builder(this)
                .setTitle(store.name(selectedId))
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int action = actions.get(which);
                    if (action == R.string.playlist_manage_rename) {
                        showRenameDialog();
                    } else if (action == R.string.playlist_manage_delete) {
                        confirm(getString(R.string.playlist_confirm_delete, store.name(selectedId)), () -> {
                            store.delete(selectedId);
                            selectedId = PlaylistModel.DEFAULT_ID;
                            Toast.makeText(this, R.string.playlist_toast_deleted, Toast.LENGTH_SHORT).show();
                            refresh();
                        });
                    } else {
                        confirm(getString(R.string.playlist_confirm_clear, store.name(selectedId)), () -> {
                            store.clear(selectedId);
                            Toast.makeText(this, R.string.playlist_toast_cleared, Toast.LENGTH_SHORT).show();
                            refresh();
                        });
                    }
                })
                .show();
    }

    private void confirm(String message, Runnable onYes) {
        new AlertDialog.Builder(this)
                .setMessage(message)
                .setPositiveButton(R.string.playlist_confirm_yes, (d, w) -> onYes.run())
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ---------- Tambah folder Library ----------

    private void showAddFolderDialog() {
        final LibraryStore library = LibraryStore.getInstance(this);
        final List<String> ids = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        ids.add(LibraryModel.FOLDER_ALL);
        names.add(getString(R.string.lib_chip_format, getString(R.string.lib_folder_all),
                library.count(LibraryModel.FOLDER_ALL)));
        ids.add(LibraryModel.FOLDER_NONE);
        names.add(getString(R.string.lib_chip_format, getString(R.string.lib_folder_none),
                library.count(LibraryModel.FOLDER_NONE)));
        for (LibraryModel.Folder f : library.folders()) {
            ids.add(f.id);
            names.add(getString(R.string.lib_chip_format, f.name, library.count(f.id)));
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.playlist_add_folder_title)
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    int added = store.addTracks(selectedId, library.tracksIn(ids.get(which)));
                    Toast.makeText(this, added > 0
                                    ? getString(R.string.playlist_toast_folder_added, added)
                                    : getString(R.string.playlist_toast_folder_none),
                            Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .show();
    }

    // ---------- Lagu ----------

    private void removeFromPlaylist(AudioTrack track) {
        if (store.removeTrack(selectedId, track.uri)) {
            Toast.makeText(this, R.string.toast_removed, Toast.LENGTH_SHORT).show();
        }
        refresh();
    }

    private void showTrackMenu(int position) {
        final List<AudioTrack> items = adapter.getItems();
        if (position < 0 || position >= items.size()) {
            return;
        }
        final AudioTrack track = items.get(position);
        final String[] labels = {
                getString(R.string.playlist_item_up),
                getString(R.string.playlist_item_down),
                getString(R.string.playlist_item_move),
                getString(R.string.playlist_item_copy),
                getString(R.string.playlist_item_remove)
        };
        new AlertDialog.Builder(this)
                .setTitle(track.title.isEmpty() ? getString(R.string.unknown_title) : track.title)
                .setItems(labels, (d, which) -> {
                    switch (which) {
                        case 0:
                            store.move(selectedId, position, position - 1);
                            refresh();
                            break;
                        case 1:
                            store.move(selectedId, position, position + 1);
                            refresh();
                            break;
                        case 2:
                            chooseOtherPlaylist(track, true);
                            break;
                        case 3:
                            chooseOtherPlaylist(track, false);
                            break;
                        default:
                            removeFromPlaylist(track);
                            break;
                    }
                })
                .show();
    }

    /** Pilih playlist lain (selain yang sedang dipilih) untuk memindah atau menyalin lagu. */
    private void chooseOtherPlaylist(AudioTrack track, boolean move) {
        final List<String> ids = new ArrayList<>();
        final List<String> names = new ArrayList<>();
        for (PlaylistManager.Summary s : store.summaries()) {
            if (!s.id.equals(selectedId)) {
                ids.add(s.id);
                names.add(s.name);
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(move ? R.string.playlist_item_move : R.string.playlist_item_copy)
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (store.transfer(selectedId, ids.get(which), track.uri, move)) {
                        Toast.makeText(this, R.string.playlist_toast_transferred, Toast.LENGTH_SHORT).show();
                    }
                    refresh();
                })
                .show();
    }
}
