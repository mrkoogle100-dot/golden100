package com.example.ui.adapters;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.example.R;
import com.example.databinding.ItemLyricLineBinding;
import com.example.lyrics.LrcParser;
import com.example.ui.utils.FormatUtils;

import java.util.Objects;

public class LyricsAdapter extends ListAdapter<LrcParser.LyricLine, LyricsAdapter.LyricViewHolder> {

    public interface OnLyricLineClickListener {
        void onLyricClick(@NonNull LrcParser.LyricLine line);
    }

    private static final DiffUtil.ItemCallback<LrcParser.LyricLine> DIFF =
        new DiffUtil.ItemCallback<LrcParser.LyricLine>() {
            @Override
            public boolean areItemsTheSame(@NonNull LrcParser.LyricLine oldItem,
                                           @NonNull LrcParser.LyricLine newItem) {
                return oldItem.timestampMs == newItem.timestampMs && Objects.equals(oldItem.text, newItem.text);
            }

            @Override
            public boolean areContentsTheSame(@NonNull LrcParser.LyricLine oldItem,
                                              @NonNull LrcParser.LyricLine newItem) {
                return oldItem.timestampMs == newItem.timestampMs
                    && oldItem.isTimed == newItem.isTimed
                    && Objects.equals(oldItem.text, newItem.text);
            }
        };

    private final OnLyricLineClickListener listener;
    private int activeIndex = -1;
    private int textSizeSp = 17;

    public LyricsAdapter(@NonNull OnLyricLineClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    public void setActiveIndex(int index) {
        if (this.activeIndex == index) return;
        int prev = this.activeIndex;
        this.activeIndex = index;
        if (prev >= 0 && prev < getItemCount()) notifyItemChanged(prev);
        if (index >= 0 && index < getItemCount()) notifyItemChanged(index);
    }

    public void setTextSizeSp(int sp) {
        this.textSizeSp = sp;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public LyricViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new LyricViewHolder(
            ItemLyricLineBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false)
        );
    }

    @Override
    public void onBindViewHolder(@NonNull LyricViewHolder holder, int position) {
        holder.bind(getItem(position), position == activeIndex);
    }

    class LyricViewHolder extends RecyclerView.ViewHolder {
        private final ItemLyricLineBinding binding;

        LyricViewHolder(@NonNull ItemLyricLineBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(@NonNull LrcParser.LyricLine line, boolean isActive) {
            Context ctx = binding.getRoot().getContext();
            binding.txtLyricLine.setText(line.text);
            binding.txtLyricLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, isActive ? textSizeSp + 2 : textSizeSp);
            binding.txtLyricLine.setTypeface(null, isActive ? Typeface.BOLD : Typeface.NORMAL);
            binding.txtLyricLine.setTextColor(FormatUtils.resolveThemeColor(
                ctx, isActive ? R.attr.aurumGoldLight : R.attr.aurumTextSecondary
            ));
            binding.txtLyricLine.setOnClickListener(v -> listener.onLyricClick(line));
        }
    }
}
