package com.example.ui.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.data.database.entity.FolderEntity;
import com.example.databinding.ItemFolderBinding;

import java.util.Objects;

public class FolderAdapter extends ListAdapter<FolderEntity, FolderAdapter.FolderViewHolder> {

    public interface FolderActionListener {
        void onFolderClick(@NonNull FolderEntity folder);
        void onFolderMoreClick(@NonNull FolderEntity folder, @NonNull View anchor);
    }

    private static final DiffUtil.ItemCallback<FolderEntity> DIFF = new DiffUtil.ItemCallback<FolderEntity>() {
        @Override
        public boolean areItemsTheSame(@NonNull FolderEntity oldItem, @NonNull FolderEntity newItem) {
            return Objects.equals(oldItem.folderId, newItem.folderId);
        }

        @Override
        public boolean areContentsTheSame(@NonNull FolderEntity oldItem, @NonNull FolderEntity newItem) {
            return Objects.equals(oldItem, newItem);
        }
    };

    private final FolderActionListener listener;

    public FolderAdapter(@NonNull FolderActionListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public FolderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new FolderViewHolder(
            ItemFolderBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull FolderViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class FolderViewHolder extends RecyclerView.ViewHolder {
        private final ItemFolderBinding binding;

        FolderViewHolder(@NonNull ItemFolderBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull FolderEntity folder) {
            binding.txtFolderName.setText(folder.displayName);
            StringBuilder meta = new StringBuilder();
            meta.append(folder.trackCount).append(" songs");
            if (folder.isSafTree) {
                meta.append(" • SAF Folder");
            }
            if (folder.accessMode == FolderEntity.MODE_EXCLUDED) {
                meta.append(" • Excluded");
            }
            binding.txtFolderMeta.setText(meta.toString());
            binding.getRoot().setAlpha(folder.accessMode == FolderEntity.MODE_EXCLUDED ? 0.55f : 1.0f);
            binding.getRoot().setOnClickListener(v -> listener.onFolderClick(folder));
            binding.btnFolderMore.setOnClickListener(v -> listener.onFolderMoreClick(folder, v));
        }
    }
}
