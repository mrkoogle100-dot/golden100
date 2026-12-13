package com.example.ui.duplicates;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.IntentSenderRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.data.database.entity.SongEntity;
import com.example.databinding.FragmentDuplicatesBinding;
import com.example.ui.adapters.DuplicateAdapter;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * Duplicate review and safe deletion screen.
 * Never auto-deletes files and never selects items by default.
 */
public class DuplicatesFragment extends DialogFragment {

    public static void show(@NonNull FragmentManager fm) {
        if (fm.findFragmentByTag("duplicates_fragment") == null) {
            new DuplicatesFragment().show(fm, "duplicates_fragment");
        }
    }

    private FragmentDuplicatesBinding binding;
    private DuplicatesViewModel viewModel;
    private DuplicateAdapter adapter;
    private List<SongEntity> pendingMediaStoreDelete = Collections.emptyList();
    private List<SongEntity> pendingSafDelete = Collections.emptyList();

    private final ActivityResultLauncher<IntentSenderRequest> deleteRequestLauncher =
        registerForActivityResult(new ActivityResultContracts.StartIntentSenderForResult(), result -> {
            if (result.getResultCode() == Activity.RESULT_OK) {
                List<Long> confirmedIds = new ArrayList<>();
                for (SongEntity s : pendingMediaStoreDelete) {
                    confirmedIds.add(s.songId);
                }
                if (!pendingSafDelete.isEmpty()) {
                    deleteSafSongsConfirmed(pendingSafDelete, confirmedIds);
                } else {
                    viewModel.onSongsDeletedConfirmed(confirmedIds);
                    Toast.makeText(requireContext(), "Deleted " + confirmedIds.size() + " files", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(requireContext(), "Deletion cancelled", Toast.LENGTH_SHORT).show();
            }
            pendingMediaStoreDelete = Collections.emptyList();
        });

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentDuplicatesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        viewModel = new ViewModelProvider(this).get(DuplicatesViewModel.class);

        binding.btnDupBack.setOnClickListener(v -> dismiss());
        binding.btnScanDuplicates.setOnClickListener(v -> viewModel.startScan());
        binding.btnKeepOne.setOnClickListener(v -> viewModel.selectExactCopiesKeepOne());
        binding.btnDeleteSelected.setOnClickListener(v -> confirmAndDeleteSelected());

        adapter = new DuplicateAdapter(new DuplicateAdapter.DuplicateActionListener() {
            @Override
            public void onToggleSelect(long songId) {
                viewModel.toggleSelection(songId);
            }

            @Override
            public void onPreviewSong(@NonNull SongEntity song) {
                app.getPlaybackController().playSongs(Collections.singletonList(song), 0, false);
            }
        });

        binding.recyclerDuplicates.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerDuplicates.setAdapter(adapter);

        viewModel.observeScanning().observe(getViewLifecycleOwner(), scanning -> {
            boolean s = Boolean.TRUE.equals(scanning);
            binding.progressDuplicates.setVisibility(s ? View.VISIBLE : View.GONE);
            if (s) {
                binding.txtDupSummary.setText("Computing SHA-256 hashes for local candidates…");
            }
        });

        viewModel.observeScanResult().observe(getViewLifecycleOwner(), res -> {
            if (res == null) return;
            adapter.submitGroups(res);
            int totalGroups = res.exactGroups.size() + res.similarGroups.size();
            binding.txtDupEmpty.setVisibility(totalGroups == 0 ? View.VISIBLE : View.GONE);
            binding.dupActionsBar.setVisibility(totalGroups > 0 ? View.VISIBLE : View.GONE);
            binding.txtDupSummary.setText(
                res.exactGroups.size() + " exact SHA-256 groups • " +
                res.similarGroups.size() + " possible duplicate groups"
            );
        });

        viewModel.observeSelectedSongIds().observe(getViewLifecycleOwner(), ids -> {
            if (ids == null) return;
            adapter.setSelectedIds(ids);
            binding.btnDeleteSelected.setText("Delete Selected (" + ids.size() + ")");
            binding.btnDeleteSelected.setEnabled(!ids.isEmpty());
        });

        viewModel.startScan();
    }

    private void confirmAndDeleteSelected() {
        List<SongEntity> selected = viewModel.getSelectedSongs();
        if (selected.isEmpty()) return;

        List<SongEntity> mediaStoreSongs = new ArrayList<>();
        List<SongEntity> safSongs = new ArrayList<>();
        for (SongEntity s : selected) {
            if (s.isSaf) safSongs.add(s);
            else mediaStoreSongs.add(s);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !mediaStoreSongs.isEmpty()) {
            pendingMediaStoreDelete = mediaStoreSongs;
            pendingSafDelete = safSongs;
            List<Uri> uris = new ArrayList<>();
            for (SongEntity s : mediaStoreSongs) {
                uris.add(Uri.parse(s.contentUri));
            }
            PendingIntent pi = MediaStore.createDeleteRequest(requireContext().getContentResolver(), uris);
            deleteRequestLauncher.launch(new IntentSenderRequest.Builder(pi.getIntentSender()).build());
            return;
        }

        new MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete Selected Files")
            .setMessage("Permanently delete " + selected.size() + " selected local audio file(s) from storage?")
            .setPositiveButton("Delete", (d, w) -> deleteLegacyAndSaf(mediaStoreSongs, safSongs))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void deleteSafSongsConfirmed(@NonNull List<SongEntity> safSongs, @NonNull List<Long> alreadyDeletedIds) {
        Executors.newSingleThreadExecutor().execute(() -> {
            ContentResolver resolver = requireContext().getContentResolver();
            List<Long> confirmed = new ArrayList<>(alreadyDeletedIds);
            for (SongEntity s : safSongs) {
                try {
                    if (DocumentsContract.deleteDocument(resolver, Uri.parse(s.contentUri))) {
                        confirmed.add(s.songId);
                    }
                } catch (Throwable ignored) {}
            }
            requireActivity().runOnUiThread(() -> {
                viewModel.onSongsDeletedConfirmed(confirmed);
                Toast.makeText(requireContext(), "Deleted " + confirmed.size() + " files", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void deleteLegacyAndSaf(@NonNull List<SongEntity> msSongs, @NonNull List<SongEntity> safSongs) {
        Executors.newSingleThreadExecutor().execute(() -> {
            ContentResolver resolver = requireContext().getContentResolver();
            List<Long> confirmed = new ArrayList<>();
            for (SongEntity s : msSongs) {
                try {
                    if (resolver.delete(Uri.parse(s.contentUri), null, null) > 0) {
                        confirmed.add(s.songId);
                    }
                } catch (Throwable ignored) {}
            }
            for (SongEntity s : safSongs) {
                try {
                    if (DocumentsContract.deleteDocument(resolver, Uri.parse(s.contentUri))) {
                        confirmed.add(s.songId);
                    }
                } catch (Throwable ignored) {}
            }
            requireActivity().runOnUiThread(() -> {
                if (confirmed.isEmpty()) {
                    Toast.makeText(requireContext(), "Failed to delete selected files", Toast.LENGTH_LONG).show();
                } else {
                    viewModel.onSongsDeletedConfirmed(confirmed);
                    Toast.makeText(requireContext(), "Deleted " + confirmed.size() + " files", Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
