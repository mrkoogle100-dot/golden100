package com.example.ui.library;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.example.MainActivity;
import com.example.R;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.databinding.FragmentLibraryBinding;
import com.example.ui.dialogs.SongActionHelper;
import com.example.ui.home.LibraryViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.Collections;

public class LibraryFragment extends Fragment {

    private static final int[] TAB_TITLES = new int[]{
        R.string.tab_songs, R.string.tab_albums, R.string.tab_artists, R.string.tab_folders, R.string.tab_playlists
    };

    private FragmentLibraryBinding binding;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLibraryBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        LibraryViewModel vm = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        binding.libraryViewPager.setAdapter(new FragmentStateAdapter(this) {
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

        new TabLayoutMediator(binding.libraryTabLayout, binding.libraryViewPager, (tab, position) ->
            tab.setText(TAB_TITLES[position])
        ).attach();
        com.example.ui.utils.FormatUtils.styleFluffyGlassTabs(binding.libraryTabLayout);

        binding.btnLibrarySort.setOnClickListener(v -> {
            int currentTab = binding.libraryViewPager.getCurrentItem();
            if (currentTab == LibraryTabFragment.TAB_PLAYLISTS) return;
            showSortDialog(vm, currentTab);
        });

        binding.btnLibraryAddFolder.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).launchSafFolderPicker();
            }
        });

        binding.btnLibraryAddPlaylist.setOnClickListener(v ->
            SongActionHelper.showCreatePlaylistDialog(requireContext(), Collections.emptyList())
        );
    }

    private void showSortDialog(@NonNull LibraryViewModel vm, int tabIndex) {
        String[] labels = new String[]{
            "Title (A–Z)", "Title (Z–A)",
            "Artist (A–Z)", "Artist (Z–A)",
            "Album (A–Z)", "Album (Z–A)",
            "Date Added (Newest)", "Date Added (Oldest)",
            "Duration (Longest)", "Duration (Shortest)",
            "File Size (Largest)", "File Size (Smallest)"
        };
        String[] keys = new String[]{
            UserSettingsEntity.SORT_TITLE, UserSettingsEntity.SORT_TITLE,
            UserSettingsEntity.SORT_ARTIST, UserSettingsEntity.SORT_ARTIST,
            UserSettingsEntity.SORT_ALBUM, UserSettingsEntity.SORT_ALBUM,
            UserSettingsEntity.SORT_DATE_ADDED, UserSettingsEntity.SORT_DATE_ADDED,
            UserSettingsEntity.SORT_DURATION, UserSettingsEntity.SORT_DURATION,
            UserSettingsEntity.SORT_FILE_SIZE, UserSettingsEntity.SORT_FILE_SIZE
        };
        boolean[] ascFlags = new boolean[]{
            true, false, true, false, true, false, false, true, false, true, false, true
        };

        new MaterialAlertDialogBuilder(requireContext())
            .setTitle("Sort " + getString(TAB_TITLES[tabIndex]))
            .setItems(labels, (d, which) -> vm.updateTabSort(tabIndex, keys[which], ascFlags[which]))
            .show();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
