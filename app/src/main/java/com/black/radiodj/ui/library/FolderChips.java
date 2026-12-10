package com.black.radiodj.ui.library;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;

import com.black.radiodj.R;
import com.black.radiodj.music.LibraryModel;
import com.black.radiodj.music.LibraryStore;
import com.google.android.material.button.MaterialButton;

/** Baris jubin folder (Semua, Tanpa folder, folder pengguna, dan + Folder). Dikongsi oleh Library dan DJ Mixer. */
public final class FolderChips {

    public interface Listener {
        void onSelect(String folderId);

        /** Dipanggil apabila + Folder ditekan. Tidak dipanggil jika showNewButton false. */
        void onNewFolder();
    }

    private FolderChips() {
    }

    public static void bind(Context context, LinearLayout container, LibraryStore store, String selectedId,
                            boolean showNewButton, Listener listener) {
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(context);
        add(inflater, container, context.getString(R.string.lib_chip_format,
                context.getString(R.string.lib_folder_all), store.count(LibraryModel.FOLDER_ALL)),
                LibraryModel.FOLDER_ALL.equals(selectedId), v -> listener.onSelect(LibraryModel.FOLDER_ALL));
        add(inflater, container, context.getString(R.string.lib_chip_format,
                context.getString(R.string.lib_folder_none), store.count(LibraryModel.FOLDER_NONE)),
                LibraryModel.FOLDER_NONE.equals(selectedId), v -> listener.onSelect(LibraryModel.FOLDER_NONE));
        for (LibraryModel.Folder f : store.folders()) {
            add(inflater, container, context.getString(R.string.lib_chip_format, f.name, store.count(f.id)),
                    f.id.equals(selectedId), v -> listener.onSelect(f.id));
        }
        if (showNewButton) {
            add(inflater, container, context.getString(R.string.lib_folder_new), false, v -> listener.onNewFolder());
        }
    }

    private static void add(LayoutInflater inflater, LinearLayout container, String label, boolean selected,
                            View.OnClickListener click) {
        MaterialButton chip = (MaterialButton) inflater.inflate(
                selected ? R.layout.item_chip_folder_selected : R.layout.item_chip_folder, container, false);
        chip.setText(label);
        chip.setOnClickListener(click);
        container.addView(chip);
    }
}
