package com.example.ui.adapters;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.entity.ArtistEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.ItemArtistBinding;
import com.example.ui.utils.FormatUtils;

import java.util.Objects;

public class ArtistAdapter extends ListAdapter<ArtistEntity, ArtistAdapter.ArtistViewHolder> {

    public interface OnArtistClickListener {
        void onArtistClick(@NonNull ArtistEntity artist);
    }

    private static final DiffUtil.ItemCallback<ArtistEntity> DIFF = new DiffUtil.ItemCallback<ArtistEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull ArtistEntity oldItem, @NonNull ArtistEntity newItem) {
            return Objects.equals(oldItem.artistKey, newItem.artistKey);
        }

        @Override
        public boolean areContentsTheSame(@NonNull ArtistEntity oldItem, @NonNull ArtistEntity newItem) {
            return Objects.equals(oldItem, newItem);
        }
    };

    private final ArtworkManager artworkManager;
    private final OnArtistClickListener listener;

    public ArtistAdapter(@NonNull Context context, @NonNull OnArtistClickListener listener) {
        super(DIFF);
        this.artworkManager = ArtworkManager.getInstance(context);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ArtistViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ArtistViewHolder(
            ItemArtistBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull ArtistViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ArtistViewHolder extends RecyclerView.ViewHolder {
        private final ItemArtistBinding binding;

        ArtistViewHolder(@NonNull ItemArtistBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull ArtistEntity artist) {
            binding.txtArtistName.setText(artist.artistName);
            binding.txtArtistCount.setText(artist.songCount + " songs • " + artist.albumCount + " albums");
            int artPx = FormatUtils.dpToPx(binding.getRoot().getContext(), 52);
            artworkManager.loadArtwork(binding.imgArtistArt, artist.artworkSongUri, -1L, artPx);
            binding.getRoot().setOnClickListener(v -> listener.onArtistClick(artist));
        }
    }
}
