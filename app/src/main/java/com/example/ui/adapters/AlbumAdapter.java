package com.example.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.entity.AlbumEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.ItemAlbumGridBinding;
import com.example.ui.utils.FormatUtils;

import java.util.Objects;

public class AlbumAdapter extends ListAdapter<AlbumEntity, AlbumAdapter.AlbumViewHolder> {

    public interface OnAlbumClickListener {
        void onAlbumClick(@NonNull AlbumEntity album);
    }

    private static final DiffUtil.ItemCallback<AlbumEntity> DIFF = new DiffUtil.ItemCallback<AlbumEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull AlbumEntity oldItem, @NonNull AlbumEntity newItem) {
            return oldItem.albumId == newItem.albumId;
        }

        @Override
        public boolean areContentsTheSame(@NonNull AlbumEntity oldItem, @NonNull AlbumEntity newItem) {
            return Objects.equals(oldItem, newItem);
        }
    };

    private final ArtworkManager artworkManager;
    private final OnAlbumClickListener listener;

    public AlbumAdapter(@NonNull Context context, @NonNull OnAlbumClickListener listener) {
        super(DIFF);
        this.artworkManager = ArtworkManager.getInstance(context);
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).albumId;
    }

    @NonNull
    @Override
    public AlbumViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new AlbumViewHolder(
            ItemAlbumGridBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull AlbumViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class AlbumViewHolder extends RecyclerView.ViewHolder {
        private final ItemAlbumGridBinding binding;

        AlbumViewHolder(@NonNull ItemAlbumGridBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull AlbumEntity album) {
            binding.txtAlbumTitle.setText(album.albumName);
            binding.txtAlbumSubtitle.setText(album.artistName + " • " + album.songCount + " songs");
            int artPx = FormatUtils.dpToPx(binding.getRoot().getContext(), 160);
            artworkManager.loadArtwork(binding.imgAlbumArt, album.artworkSongUri, album.albumId, artPx);
            binding.getRoot().setOnClickListener(v -> listener.onAlbumClick(album));
        }
    }
}
