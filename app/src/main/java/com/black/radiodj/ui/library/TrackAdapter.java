package com.black.radiodj.ui.library;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import com.black.radiodj.R;
import com.black.radiodj.music.AudioTrack;
import com.black.radiodj.utils.TimeFormat;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/** Adapter senarai lagu untuk Library dan Playlist. */
public final class TrackAdapter extends BaseAdapter {

    public interface ActionListener {
        void onAction(AudioTrack track);
    }

    private final Context context;
    private final LayoutInflater inflater;
    private final int actionLabelRes;
    private final ActionListener actionListener;
    private List<AudioTrack> items = new ArrayList<>();

    public TrackAdapter(Context context, boolean playlistMode, ActionListener actionListener) {
        this(context, playlistMode ? R.string.btn_remove : R.string.btn_add, actionListener);
    }

    /** @param actionLabelRes teks butang tindakan pada setiap baris (contoh Tambah, Buang, Seterusnya). */
    public TrackAdapter(Context context, int actionLabelRes, ActionListener actionListener) {
        this.context = context;
        this.inflater = LayoutInflater.from(context);
        this.actionLabelRes = actionLabelRes;
        this.actionListener = actionListener;
    }

    public void setItems(List<AudioTrack> newItems) {
        items = new ArrayList<>(newItems);
        notifyDataSetChanged();
    }

    public List<AudioTrack> getItems() {
        return new ArrayList<>(items);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public AudioTrack getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView != null
                ? convertView
                : inflater.inflate(R.layout.item_audio_track, parent, false);
        AudioTrack track = items.get(position);

        TextView title = view.findViewById(R.id.item_title);
        TextView meta = view.findViewById(R.id.item_meta);
        MaterialButton action = view.findViewById(R.id.item_action);

        title.setText(track.title.isEmpty() ? context.getString(R.string.unknown_title) : track.title);
        meta.setText(buildMeta(track));
        action.setText(actionLabelRes);
        action.setOnClickListener(v -> actionListener.onAction(track));
        return view;
    }

    private String buildMeta(AudioTrack track) {
        String artist = track.artist.isEmpty() ? context.getString(R.string.unknown_artist) : track.artist;
        StringBuilder sb = new StringBuilder(artist);
        if (!track.album.isEmpty()) {
            sb.append(" • ").append(track.album);
        }
        sb.append("  |  ").append(TimeFormat.formatClock(track.durationMs));
        if (track.sizeBytes > 0) {
            sb.append("  |  ").append(context.getString(R.string.size_mb_format, track.sizeBytes / 1048576.0));
        }
        return sb.toString();
    }
}
