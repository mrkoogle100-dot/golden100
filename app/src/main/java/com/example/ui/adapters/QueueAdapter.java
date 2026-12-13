package com.example.ui.adapters;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.data.database.entity.SongEntity;
import com.example.data.media.ArtworkManager;
import com.example.databinding.ItemQueueBinding;
import com.example.ui.utils.FormatUtils;

import java.util.Objects;

public class QueueAdapter extends ListAdapter<SongEntity, QueueAdapter.QueueViewHolder> {

    public interface QueueActionListener {
        void onQueueItemClick(int position);
        void onQueueRemoveClick(int position);
        void onStartDrag(@NonNull RecyclerView.ViewHolder viewHolder);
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
    private final QueueActionListener listener;
    private int currentIndex = -1;

    public QueueAdapter(@NonNull Context context, @NonNull QueueActionListener listener) {
        super(DIFF);
        this.artworkManager = ArtworkManager.getInstance(context);
        this.listener = listener;
    }

    public void setCurrentIndex(int index) {
        if (this.currentIndex == index) return;
        int prev = this.currentIndex;
        this.currentIndex = index;
        if (prev >= 0 && prev < getItemCount()) notifyItemChanged(prev);
        if (index >= 0 && index < getItemCount()) notifyItemChanged(index);
    }

    @NonNull
    @Override
    public QueueViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new QueueViewHolder(
            ItemQueueBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull QueueViewHolder holder, int position) {
        holder.bind(getItem(position), position);
    }

    class QueueViewHolder extends RecyclerView.ViewHolder {
        private final ItemQueueBinding binding;

        QueueViewHolder(@NonNull ItemQueueBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        @SuppressLint("ClickableViewAccessibility")
        void bind(@NonNull SongEntity song, int position) {
            Context ctx = binding.getRoot().getContext();
            boolean isActive = position == currentIndex;
            binding.txtQueueIndex.setText(isActive ? "▶" : String.valueOf(position + 1));
            binding.txtQueueIndex.setTextColor(FormatUtils.resolveThemeColor(
                ctx, isActive ? R.attr.aurumGold : R.attr.aurumTextSecondary
            ));
            binding.txtQueueTitle.setText(song.title);
            binding.txtQueueTitle.setTextColor(FormatUtils.resolveThemeColor(
                ctx, isActive ? R.attr.aurumGoldLight : R.attr.aurumTextMain
            ));
            binding.txtQueueArtist.setText(song.artist);

            int artPx = FormatUtils.dpToPx(ctx, 44);
            artworkManager.loadArtwork(binding.imgQueueArtwork, song.contentUri, song.albumId, artPx);

            binding.getRoot().setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onQueueItemClick(pos);
            });
            binding.btnQueueRemove.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onQueueRemoveClick(pos);
            });
            binding.imgDragHandle.setOnTouchListener((v, event) -> {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    listener.onStartDrag(this);
                }
                return false;
            });
        }
    }
}
