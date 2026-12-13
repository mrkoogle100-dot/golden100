package com.example.ui.lyrics;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.data.database.entity.LyricsEntity;
import com.example.data.database.entity.SongEntity;
import com.example.databinding.FragmentLyricsBinding;
import com.example.lyrics.LrcParser;
import com.example.lyrics.LyricsManager;
import com.example.player.PlaybackController;
import com.example.ui.adapters.LyricsAdapter;
import com.example.ui.utils.FormatUtils;

import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * Full-screen offline Lyrics viewer and LRC synchronizer.
 */
public class LyricsFragment extends DialogFragment {

    private static final String ARG_SONG_ID = "arg_song_id";

    public static void showForSong(@NonNull FragmentManager fm, long songId) {
        LyricsFragment f = new LyricsFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_SONG_ID, songId);
        f.setArguments(b);
        f.show(fm, "lyrics_fragment");
    }

    private FragmentLyricsBinding binding;
    private LyricsAdapter adapter;
    private List<LrcParser.LyricLine> currentLines = Collections.emptyList();
    private long targetSongId = -1L;
    private long currentOffsetMs = 0L;
    private boolean autoScrollEnabled = true;
    private int lastAutoScrolledIndex = -1;
    private LyricsManager lyricsManager;

    private final ActivityResultLauncher<String[]> importLyricsLauncher =
        registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null && targetSongId != -1L && lyricsManager != null) {
                lyricsManager.importLyricsFromUri(
                    targetSongId,
                    uri,
                    () -> requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "Offline lyrics imported", Toast.LENGTH_SHORT).show()
                    ),
                    err -> requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), err, Toast.LENGTH_LONG).show()
                    )
                );
            }
        });

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLyricsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        targetSongId = getArguments() != null ? getArguments().getLong(ARG_SONG_ID, -1L) : -1L;
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController controller = app.getPlaybackController();
        lyricsManager = app.getLyricsManager();

        binding.btnLyricsBack.setOnClickListener(v -> dismiss());

        View.OnClickListener importAction = v ->
            importLyricsLauncher.launch(new String[]{"text/*", "application/octet-stream"});
        binding.btnImportLyrics.setOnClickListener(importAction);
        binding.btnEmptyImportLyrics.setOnClickListener(importAction);

        LinearLayoutManager lm = new LinearLayoutManager(requireContext());
        binding.recyclerLyrics.setLayoutManager(lm);
        adapter = new LyricsAdapter(line -> {
            if (line.isTimed && line.timestampMs >= 0L) {
                long seekTarget = Math.max(0L, line.timestampMs - currentOffsetMs);
                controller.seekTo(seekTarget);
            }
        });
        binding.recyclerLyrics.setAdapter(adapter);

        app.getMusicRepository().observeSettings().observe(getViewLifecycleOwner(), s -> {
            if (s != null) {
                autoScrollEnabled = s.lyricsAutoScroll;
                adapter.setTextSizeSp(s.lyricsTextSizeSp);
                if (getDialog() != null && getDialog().getWindow() != null) {
                    if (s.keepScreenOnLyrics) {
                        getDialog().getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    } else {
                        getDialog().getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    }
                }
            }
        });

        binding.btnOffsetMinus.setOnClickListener(v -> updateOffset(currentOffsetMs - 500L));
        binding.btnOffsetPlus.setOnClickListener(v -> updateOffset(currentOffsetMs + 500L));
        binding.btnOffsetReset.setOnClickListener(v -> updateOffset(0L));

        Executors.newSingleThreadExecutor().execute(() -> {
            SongEntity song = app.getDatabase().songDao().getSongByIdSync(targetSongId);
            if (song != null && isAdded()) {
                lyricsManager.loadOrDiscoverLyrics(song);
                requireActivity().runOnUiThread(() -> {
                    if (binding == null) return;
                    binding.txtLyricsSongTitle.setText(song.title);
                    binding.txtLyricsArtist.setText(song.artist);
                    app.getArtworkManager().loadArtwork(
                        binding.imgLyricsArtwork, song.contentUri, song.albumId, FormatUtils.dpToPx(requireContext(), 48)
                    );
                });
            }
        });

        lyricsManager.observeLyrics(targetSongId).observe(getViewLifecycleOwner(), entity -> {
            if (entity == null || entity.lyricsContent.trim().isEmpty()) {
                currentLines = Collections.emptyList();
                adapter.submitList(Collections.emptyList());
                binding.lyricsEmptyState.setVisibility(View.VISIBLE);
                binding.recyclerLyrics.setVisibility(View.GONE);
                currentOffsetMs = 0L;
                updateOffsetLabel();
            } else {
                currentOffsetMs = entity.offsetMs;
                updateOffsetLabel();
                currentLines = LrcParser.parse(entity.lyricsContent);
                adapter.submitList(currentLines);
                boolean empty = currentLines.isEmpty();
                binding.lyricsEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
                binding.recyclerLyrics.setVisibility(empty ? View.GONE : View.VISIBLE);
            }
        });

        controller.observePositionMs().observe(getViewLifecycleOwner(), posMs -> {
            if (posMs == null || currentLines.isEmpty()) return;
            SongEntity active = controller.observeCurrentSong().getValue();
            if (active == null || active.songId != targetSongId) return;

            int idx = LrcParser.findActiveLineIndex(currentLines, posMs, currentOffsetMs);
            adapter.setActiveIndex(idx);
            if (autoScrollEnabled && idx >= 0 && idx != lastAutoScrolledIndex) {
                lastAutoScrolledIndex = idx;
                lm.smoothScrollToPosition(binding.recyclerLyrics, null, idx);
            }
        });
    }

    private void updateOffset(long nextOffsetMs) {
        currentOffsetMs = Math.max(-30_000L, Math.min(30_000L, nextOffsetMs));
        updateOffsetLabel();
        lyricsManager.saveOffset(targetSongId, currentOffsetMs);
    }

    private void updateOffsetLabel() {
        if (binding == null) return;
        binding.txtOffsetLabel.setText(String.format(Locale.US, "Sync Offset: %.1fs", currentOffsetMs / 1000.0));
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
