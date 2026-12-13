package com.example.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.dao.PlaylistDao;
import com.example.databinding.ItemPlaylistBinding;

import java.util.Objects;

public class PlaylistAdapter extends ListAdapter<PlaylistDao.PlaylistWithCount, PlaylistAdapter.PlaylistViewHolder> {

    public interface PlaylistActionListener {
        void onPlaylistClick(@NonNull PlaylistDao.PlaylistWithCount playlist);
        void onPlaylistMoreClick(@NonNull PlaylistDao.PlaylistWithCount playlist, @NonNull View anchor);
    }

    private static final DiffUtil.ItemCallback<PlaylistDao.PlaylistWithCount> DIFF =
        new DiffUtil.ItemCallback<PlaylistDao.PlaylistWithCount>() {
            @Override
            public boolean areItemsTheSame(@NonNull PlaylistDao.PlaylistWithCount oldItem,
                                           @NonNull PlaylistDao.PlaylistWithCount newItem) {
                return oldItem.playlistId == newItem.playlistId;
            }

            @Override
            public boolean areContentsTheSame(@NonNull PlaylistDao.PlaylistWithCount oldItem,
                                              @NonNull PlaylistDao.PlaylistWithCount newItem) {
                return oldItem.playlistId == newItem.playlistId
                    && oldItem.songCount == newItem.songCount
                    && Objects.equals(oldItem.name, newItem.name);
            }
        };

    private final PlaylistActionListener listener;

    public PlaylistAdapter(@NonNull PlaylistActionListener listener) {
        super(DIFF);
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).playlistId;
    }

    @NonNull
    @Override
    public PlaylistViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new PlaylistViewHolder(
            ItemPlaylistBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull PlaylistViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class PlaylistViewHolder extends RecyclerView.ViewHolder {
        private final ItemPlaylistBinding binding;

        PlaylistViewHolder(@NonNull ItemPlaylistBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull PlaylistDao.PlaylistWithCount playlist) {
            binding.txtPlaylistName.setText(playlist.name);
            binding.txtPlaylistCount.setText(playlist.songCount + " songs");
            binding.getRoot().setOnClickListener(v -> listener.onPlaylistClick(playlist));
            binding.btnPlaylistMore.setOnClickListener(v -> listener.onPlaylistMoreClick(playlist, v));
        }
    }
}
