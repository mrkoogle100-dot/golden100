package com.example.ui.queue;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.AurumApplication;
import com.example.R;
import com.example.databinding.FragmentQueueBinding;
import com.example.player.PlaybackController;
import com.example.ui.adapters.QueueAdapter;

import java.util.Collections;

/**
 * Full-screen Queue manager with drag-to-reorder, remove, and Clear Upcoming.
 */
public class QueueFragment extends DialogFragment {

    public static void show(@NonNull FragmentManager fm) {
        if (fm.findFragmentByTag("queue_fragment") == null) {
            new QueueFragment().show(fm, "queue_fragment");
        }
    }

    private FragmentQueueBinding binding;
    private QueueAdapter adapter;
    private ItemTouchHelper itemTouchHelper;

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentQueueBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController controller = app.getPlaybackController();

        binding.btnQueueBack.setOnClickListener(v -> dismiss());
        binding.btnClearUpcoming.setOnClickListener(v -> controller.clearUpcoming());

        adapter = new QueueAdapter(requireContext(), new QueueAdapter.QueueActionListener() {
            @Override
            public void onQueueItemClick(int position) {
                controller.jumpToQueueIndex(position);
            }

            @Override
            public void onQueueRemoveClick(int position) {
                controller.removeQueueItem(position);
            }

            @Override
            public void onStartDrag(@NonNull RecyclerView.ViewHolder viewHolder) {
                if (itemTouchHelper != null) {
                    itemTouchHelper.startDrag(viewHolder);
                }
            }
        });

        binding.recyclerQueue.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerQueue.setAdapter(adapter);

        itemTouchHelper = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0
        ) {
            @Override
            public boolean isLongPressDragEnabled() {
                return false;
            }

            @Override
            public boolean onMove(@NonNull RecyclerView recyclerView,
                                  @NonNull RecyclerView.ViewHolder viewHolder,
                                  @NonNull RecyclerView.ViewHolder target) {
                int from = viewHolder.getBindingAdapterPosition();
                int to = target.getBindingAdapterPosition();
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false;
                controller.moveQueueItem(from, to);
                return true;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {}
        });
        itemTouchHelper.attachToRecyclerView(binding.recyclerQueue);

        controller.observeQueue().observe(getViewLifecycleOwner(), list -> {
            int size = list != null ? list.size() : 0;
            adapter.submitList(list != null ? list : Collections.emptyList());
            binding.txtQueueSummary.setText(size + " tracks in queue");
        });

        controller.observeCurrentQueueIndex().observe(getViewLifecycleOwner(), idx -> {
            if (idx != null) adapter.setCurrentIndex(idx);
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
