package com.example.ui.search;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.example.AurumApplication;
import com.example.MainActivity;
import com.example.R;
import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.SearchHistoryEntity;
import com.example.data.database.entity.SongEntity;
import com.example.databinding.FragmentSearchBinding;
import com.example.search.SearchViewModel;
import com.example.ui.adapters.SearchResultsAdapter;
import com.example.ui.dialogs.SongActionHelper;
import com.example.ui.dialogs.TrackListBottomSheet;
import com.google.android.material.chip.Chip;

import java.util.List;

/**
 * Strictly local-only search interface powered by Room + SQLite FTS5.
 */
public class SearchFragment extends Fragment {

    private FragmentSearchBinding binding;
    private SearchViewModel viewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSearchBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        viewModel = new ViewModelProvider(this).get(SearchViewModel.class);

        binding.btnSearchBack.setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).navigateToTab(R.id.nav_home);
            }
        });

        SearchResultsAdapter adapter = new SearchResultsAdapter(requireContext(), new SearchResultsAdapter.Listener() {
            @Override
            public void onSongClick(@NonNull SongEntity song, @NonNull List<SongEntity> allResultSongs, int songIndex) {
                viewModel.submitQuery(String.valueOf(binding.editSearchQuery.getText()));
                app.getPlaybackController().playSongs(allResultSongs, songIndex, false);
            }

            @Override
            public void onSongMoreClick(@NonNull SongEntity song, @NonNull View anchor) {
                SongActionHelper.showSongMenu(requireContext(), getParentFragmentManager(), anchor, song);
            }

            @Override
            public void onAlbumClick(@NonNull AlbumEntity album) {
                viewModel.submitQuery(String.valueOf(binding.editSearchQuery.getText()));
                TrackListBottomSheet.showAlbum(getParentFragmentManager(), album.albumId, album.albumName);
            }

            @Override
            public void onArtistClick(@NonNull ArtistEntity artist) {
                viewModel.submitQuery(String.valueOf(binding.editSearchQuery.getText()));
                TrackListBottomSheet.showArtist(getParentFragmentManager(), artist.artistName);
            }

            @Override
            public void onSeeAllSongs() { viewModel.expandCategorySongs(); }

            @Override
            public void onSeeAllAlbums() { viewModel.expandCategoryAlbums(); }

            @Override
            public void onSeeAllArtists() { viewModel.expandCategoryArtists(); }
        });

        binding.recyclerSearchResults.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recyclerSearchResults.setAdapter(adapter);

        binding.editSearchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                String q = s != null ? s.toString() : "";
                binding.btnSearchClear.setVisibility(q.isEmpty() ? View.GONE : View.VISIBLE);
                viewModel.setQuery(q);
            }
        });

        binding.editSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                viewModel.submitQuery(String.valueOf(binding.editSearchQuery.getText()));
                return true;
            }
            return false;
        });

        View.OnClickListener clearAction = v -> {
            binding.editSearchQuery.setText("");
            viewModel.setQuery("");
        };
        binding.btnSearchClear.setOnClickListener(clearAction);
        binding.btnEmptyClearSearch.setOnClickListener(clearAction);
        binding.btnClearHistory.setOnClickListener(v -> viewModel.clearHistory());

        viewModel.observeResults().observe(getViewLifecycleOwner(), res -> {
            if (res == null) return;
            adapter.submitResults(res);
            boolean hasQuery = !res.query.isEmpty();
            binding.recentSearchesContainer.setVisibility(hasQuery ? View.GONE : View.VISIBLE);
            binding.searchEmptyState.setVisibility(hasQuery && res.isEmpty() ? View.VISIBLE : View.GONE);
            binding.recyclerSearchResults.setVisibility(hasQuery && !res.isEmpty() ? View.VISIBLE : View.GONE);
        });

        viewModel.observeRecentSearches().observe(getViewLifecycleOwner(), history -> {
            binding.chipGroupRecent.removeAllViews();
            String currentText = String.valueOf(binding.editSearchQuery.getText()).trim();
            if (history == null || history.isEmpty() || !currentText.isEmpty()) {
                binding.recentSearchesContainer.setVisibility(View.GONE);
                return;
            }
            binding.recentSearchesContainer.setVisibility(View.VISIBLE);
            for (SearchHistoryEntity item : history) {
                Chip chip = new Chip(requireContext());
                chip.setText(item.query);
                chip.setCloseIconVisible(true);
                chip.setOnClickListener(v -> {
                    binding.editSearchQuery.setText(item.query);
                    binding.editSearchQuery.setSelection(item.query.length());
                    viewModel.submitQuery(item.query);
                });
                chip.setOnCloseIconClickListener(v -> viewModel.deleteHistoryItem(item.id));
                binding.chipGroupRecent.addView(chip);
            }
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
