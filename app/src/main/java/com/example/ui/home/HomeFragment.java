package com.example.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.example.AurumApplication;
import com.example.MainActivity;
import com.example.R;
import com.example.databinding.FragmentHomeBinding;
import com.example.ui.dialogs.SleepTimerDialog;
import com.example.ui.dialogs.TrackListBottomSheet;
import com.example.ui.duplicates.DuplicatesFragment;
import com.example.ui.equalizer.EqualizerFragment;
import com.example.ui.library.LibraryTabFragment;
import com.google.android.material.tabs.TabLayoutMediator;

public class HomeFragment extends Fragment {

    private static final int[] TAB_TITLES = new int[]{
        R.string.tab_songs, R.string.tab_albums, R.string.tab_artists, R.string.tab_folders, R.string.tab_playlists
    };

    private FragmentHomeBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        LibraryViewModel vm = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        binding.homeViewPager.setAdapter(new FragmentStateAdapter(this) {
            @Override
            public int getItemCount() {
                return TAB_TITLES.length;
            }

            @NonNull
            @Override
            public Fragment createFragment(int position) {
                return LibraryTabFragment.newInstance(position);
            }
        });

        new TabLayoutMediator(binding.homeTabLayout, binding.homeViewPager, (tab, position) ->
            tab.setText(TAB_TITLES[position])
        ).attach();
        com.example.ui.utils.FormatUtils.styleFluffyGlassTabs(binding.homeTabLayout);

        binding.btnHomeSearch.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToTab(R.id.nav_search);
            }
        });
        binding.btnHomeSettings.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToTab(R.id.nav_settings);
            }
        });
        binding.btnHomeMore.setOnClickListener(this::showOverflowMenu);

        binding.btnPlayAll.setOnClickListener(v ->
            app.getMusicRepository().getAllActiveSongsAsync(songs -> requireActivity().runOnUiThread(() -> {
                if (songs.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.empty_library_title, Toast.LENGTH_SHORT).show();
                } else {
                    app.getPlaybackController().playSongs(songs, 0, false);
                }
            }))
        );

        binding.btnShuffleAll.setOnClickListener(v ->
            app.getMusicRepository().getAllActiveSongsAsync(songs -> requireActivity().runOnUiThread(() -> {
                if (songs.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.empty_library_title, Toast.LENGTH_SHORT).show();
                } else {
                    int randomStart = new java.util.Random().nextInt(songs.size());
                    app.getPlaybackController().playSongs(songs, randomStart, true);
                }
            }))
        );

        binding.chipRecentlyAdded.setOnClickListener(v ->
            TrackListBottomSheet.showRecentlyAdded(getParentFragmentManager())
        );

        binding.chipFavorites.setOnClickListener(v ->
            TrackListBottomSheet.showFavorites(getParentFragmentManager())
        );

        binding.btnCancelScan.setOnClickListener(v -> app.getLibraryScanner().cancelScan());

        binding.btnGrantPermission.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).requestAudioPermission();
            }
        });
        binding.btnEmptyAddFolder.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).launchSafFolderPicker();
            }
        });

        vm.observeScanProgress().observe(getViewLifecycleOwner(), progress -> {
            if (progress == null) return;
            binding.scanProgressBarContainer.setVisibility(progress.scanning ? View.VISIBLE : View.GONE);
            binding.txtScanStatus.setText(progress.statusMessage);
        });

        vm.observeSongCount().observe(getViewLifecycleOwner(), count -> {
            int safeCount = count != null ? count : 0;
            binding.txtHeroSongCount.setText(getString(R.string.songs_count_format, safeCount));
            updatePermissionOrEmptyBanner(safeCount);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            Integer c = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class).observeSongCount().getValue();
            updatePermissionOrEmptyBanner(c != null ? c : 0);
        }
    }

    private void updatePermissionOrEmptyBanner(int songCount) {
        if (binding == null) return;
        boolean hasPerm = requireActivity() instanceof MainActivity && ((MainActivity) requireActivity()).hasAudioPermission();
        if (!hasPerm && songCount == 0) {
            binding.cardEmptyPermission.setVisibility(View.VISIBLE);
            binding.btnGrantPermission.setVisibility(View.VISIBLE);
            binding.txtEmptyStateTitle.setText(R.string.permission_title);
            binding.txtEmptyStateMessage.setText(R.string.permission_rationale);
        } else if (songCount == 0) {
            binding.cardEmptyPermission.setVisibility(View.VISIBLE);
            binding.btnGrantPermission.setVisibility(View.GONE);
            binding.txtEmptyStateTitle.setText(R.string.empty_library_title);
            binding.txtEmptyStateMessage.setText(R.string.empty_library_subtitle);
        } else {
            binding.cardEmptyPermission.setVisibility(View.GONE);
        }
    }

    private void showOverflowMenu(@NonNull View anchor) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenuInflater().inflate(R.menu.menu_home_overflow, popup.getMenu());
        popup.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_rescan) {
                boolean hasPerm = requireActivity() instanceof MainActivity && ((MainActivity) requireActivity()).hasAudioPermission();
                app.getLibraryScanner().startFullScan(hasPerm);
                return true;
            } else if (id == R.id.action_add_folder) {
                if (requireActivity() instanceof MainActivity) {
                    ((MainActivity) requireActivity()).launchSafFolderPicker();
                }
                return true;
            } else if (id == R.id.action_duplicates) {
                DuplicatesFragment.show(getParentFragmentManager());
                return true;
            } else if (id == R.id.action_equalizer) {
                EqualizerFragment.show(getParentFragmentManager());
                return true;
            } else if (id == R.id.action_sleep_timer) {
                SleepTimerDialog.show(getParentFragmentManager());
                return true;
            } else if (id == R.id.action_stop_playback) {
                app.getPlaybackController().stopPlaybackExplicitly();
                return true;
            }
            return false;
        });
        popup.show();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
