package com.example.ui.adapters;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.entity.SongEntity;
import com.example.databinding.ItemDuplicateHeaderBinding;
import com.example.databinding.ItemDuplicateSongBinding;
import com.example.duplicate.DuplicateScanner;
import com.example.ui.utils.FormatUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DuplicateAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface DuplicateActionListener {
        void onToggleSelect(long songId);
        void onPreviewSong(@NonNull SongEntity song);
    }

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_SONG = 1;

    private static class RowItem {
        final int type;
        final String headerTitle;
        final String headerBadge;
        final SongEntity song;

        RowItem(String headerTitle, String headerBadge) {
            this.type = TYPE_HEADER;
            this.headerTitle = headerTitle;
            this.headerBadge = headerBadge;
            this.song = null;
        }

        RowItem(SongEntity song) {
            this.type = TYPE_SONG;
            this.headerTitle = null;
            this.headerBadge = null;
            this.song = song;
        }
    }

    private final List<RowItem> rows = new ArrayList<>();
    private Set<Long> selectedIds = new HashSet<>();
    private final DuplicateActionListener listener;

    public DuplicateAdapter(@NonNull DuplicateActionListener listener) {
        this.listener = listener;
    }

    public void submitGroups(@NonNull DuplicateScanner.ScanResult result) {
        rows.clear();
        for (DuplicateScanner.DuplicateGroup g : result.exactGroups) {
            rows.add(new RowItem(g.groupLabel, "SHA-256 Exact"));
            for (SongEntity s : g.songs) {
                rows.add(new RowItem(s));
            }
        }
        for (DuplicateScanner.DuplicateGroup g : result.similarGroups) {
            rows.add(new RowItem(g.groupLabel, "Possible Duplicate"));
            for (SongEntity s : g.songs) {
                rows.add(new RowItem(s));
            }
        }
        notifyDataSetChanged();
    }

    public void setSelectedIds(@NonNull Set<Long> ids) {
        this.selectedIds = new HashSet<>(ids);
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).type;
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            return new HeaderHolder(ItemDuplicateHeaderBinding.inflate(inflater, parent, false));
        }
        return new SongHolder(ItemDuplicateSongBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        RowItem item = rows.get(position);
        if (holder instanceof HeaderHolder) {
            ((HeaderHolder) holder).bind(item.headerTitle, item.headerBadge);
        } else if (holder instanceof SongHolder && item.song != null) {
            ((SongHolder) holder).bind(item.song, selectedIds.contains(item.song.songId));
        }
    }

    static class HeaderHolder extends RecyclerView.ViewHolder {
        private final ItemDuplicateHeaderBinding binding;

        HeaderHolder(@NonNull ItemDuplicateHeaderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(String title, String badge) {
            binding.txtGroupHeader.setText(title);
            binding.txtGroupBadge.setText(badge);
        }
    }

    class SongHolder extends RecyclerView.ViewHolder {
        private final ItemDuplicateSongBinding binding;

        SongHolder(@NonNull ItemDuplicateSongBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull SongEntity song, boolean checked) {
            binding.txtDupFileName.setText(song.fileName);
            binding.txtDupFolder.setText(song.folderPath + " • " + song.artist);
            String specs = FormatUtils.formatFileSize(song.fileSize)
                + " • " + FormatUtils.formatDuration(song.durationMs)
                + " • " + FormatUtils.formatDateSeconds(song.dateModifiedSec);
            binding.txtDupSpecs.setText(specs);

            binding.chkDuplicate.setOnCheckedChangeListener(null);
            binding.chkDuplicate.setChecked(checked);
            binding.chkDuplicate.setOnCheckedChangeListener((buttonView, isChecked) -> listener.onToggleSelect(song.songId));
            binding.getRoot().setOnClickListener(v -> listener.onToggleSelect(song.songId));
            binding.btnPreviewDup.setOnClickListener(v -> listener.onPreviewSong(song));
        }
    }
}
