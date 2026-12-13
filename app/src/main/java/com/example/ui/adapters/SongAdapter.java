package com.example.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.data.database.entity.SongEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.ItemSongBinding;
import com.example.ui.utils.FormatUtils;

import java.util.Objects;

public class SongAdapter extends ListAdapter<SongEntity, SongAdapter.SongViewHolder> {

    public interface SongActionListener {
        void onSongClick(@NonNull SongEntity song, int position);
        void onSongMoreClick(@NonNull SongEntity song, @NonNull View anchor);
    }

    private static final DiffUtil.ItemCallback<SongEntity> DIFF = new DiffUtil.ItemCallback<SongEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull SongEntity oldItem, @NonNull SongEntity newItem) {
            return oldItem.songId == newItem.songId;
        }

        @Override
        public boolean areContentsTheSame(@NonNull SongEntity oldItem, @NonNull SongEntity newItem) {
            return Objects.equals(oldItem, newItem);
        }
    };

    private final ArtworkManager artworkManager;
    private final SongActionListener listener;
    private long currentPlayingSongId = -1L;

    public SongAdapter(@NonNull Context context, @NonNull SongActionListener listener) {
        super(DIFF);
        this.artworkManager = ArtworkManager.getInstance(context);
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).songId;
    }

    public void setCurrentPlayingSongId(long songId) {
        if (this.currentPlayingSongId == songId) return;
        long oldId = this.currentPlayingSongId;
        this.currentPlayingSongId = songId;
        for (int i = 0; i < getItemCount(); i++) {
            long id = getItem(i).songId;
            if (id == oldId || id == songId) {
                notifyItemChanged(i);
            }
        }
    }

    @NonNull
    @Override
    public SongViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemSongBinding binding = ItemSongBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false);
        return new SongViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull SongViewHolder holder, int position) {
        holder.bind(getItem(position), position);
    }

    class SongViewHolder extends RecyclerView.ViewHolder {
        private final ItemSongBinding binding;

        SongViewHolder(@NonNull ItemSongBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull SongEntity song, int position) {
            Context ctx = binding.getRoot().getContext();
            binding.txtTitle.setText(song.title);
            binding.txtArtist.setText(song.artist);
            binding.txtDuration.setText(FormatUtils.formatDuration(song.durationMs));

            boolean isPlayingThis = song.songId == currentPlayingSongId;
            binding.imgPlayingIndicator.setVisibility(isPlayingThis ? View.VISIBLE : View.GONE);
            binding.txtTitle.setTextColor(FormatUtils.resolveThemeColor(
                ctx, isPlayingThis ? R.attr.aurumGoldLight : R.attr.aurumTextMain
            ));

            int artPx = FormatUtils.dpToPx(ctx, 52);
            artworkManager.loadArtwork(binding.imgArtwork, song.contentUri, song.albumId, artPx);

            binding.getRoot().setOnClickListener(v -> listener.onSongClick(song, getBindingAdapterPosition()));
            binding.btnMore.setOnClickListener(v -> listener.onSongMoreClick(song, v));
        }
    }
}
