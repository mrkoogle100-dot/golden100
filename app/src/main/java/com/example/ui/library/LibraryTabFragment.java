package com.example.ui.library;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.AurumApplication;
import com.example.MainActivity;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.entity.FolderEntity;
import com.example.data.database.entity.SongEntity;
import com.example.databinding.FragmentLibraryListBinding;
import com.example.player.PlaybackController;
import com.example.ui.adapters.AlbumAdapter;
import com.example.ui.adapters.ArtistAdapter;
import com.example.ui.adapters.FolderAdapter;
import com.example.ui.adapters.PlaylistAdapter;
import com.example.ui.adapters.SongAdapter;
import com.example.ui.dialogs.SongActionHelper;
import com.example.ui.dialogs.TrackListBottomSheet;
import com.example.ui.home.LibraryViewModel;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;

/**
 * Reusable tab page for Songs (0), Albums (1), Artists (2), Folders (3), and Playlists (4).
 */
public class LibraryTabFragment extends Fragment {

    private static final String ARG_TAB = "arg_tab";
    public static final int TAB_SONGS = 0;
    public static final int TAB_ALBUMS = 1;
    public static final int TAB_ARTISTS = 2;
    public static final int TAB_FOLDERS = 3;
    public static final int TAB_PLAYLISTS = 4;

    public static LibraryTabFragment newInstance(int tabIndex) {
        LibraryTabFragment f = new LibraryTabFragment();
        Bundle b = new Bundle();
        b.putInt(ARG_TAB, tabIndex);
        f.setArguments(b);
        return f;
    }

    private FragmentLibraryListBinding binding;
    private int tabIndex;
    private List<SongEntity> latestSongs = Collections.emptyList();

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLibraryListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        tabIndex = getArguments() != null ? getArguments().getInt(ARG_TAB, TAB_SONGS) : TAB_SONGS;
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController player = app.getPlaybackController();
        LibraryViewModel vm = new ViewModelProvider(requireActivity()).get(LibraryViewModel.class);

        RecyclerView rv = binding.recyclerLibraryList;
        rv.setHasFixedSize(true);

        if (tabIndex == TAB_ALBUMS) {
            rv.setLayoutManager(new GridLayoutManager(requireContext(), 2));
            AlbumAdapter adapter = new AlbumAdapter(requireContext(), album ->
                TrackListBottomSheet.showAlbum(getParentFragmentManager(), album.albumId, album.albumName)
            );
            rv.setAdapter(adapter);
            vm.observeAlbums().observe(getViewLifecycleOwner(), list -> {
                adapter.submitList(list);
                updateEmptyState(list == null || list.isEmpty(), "No local albums indexed yet.");
            });
        } else if (tabIndex == TAB_ARTISTS) {
            rv.setLayoutManager(new LinearLayoutManager(requireContext()));
            ArtistAdapter adapter = new ArtistAdapter(requireContext(), artist ->
                TrackListBottomSheet.showArtist(getParentFragmentManager(), artist.artistName)
            );
            rv.setAdapter(adapter);
            vm.observeArtists().observe(getViewLifecycleOwner(), list -> {
                adapter.submitList(list);
                updateEmptyState(list == null || list.isEmpty(), "No local artists indexed yet.");
            });
        } else if (tabIndex == TAB_FOLDERS) {
            rv.setLayoutManager(new LinearLayoutManager(requireContext()));
            FolderAdapter adapter = new FolderAdapter(new FolderAdapter.FolderActionListener() {
                @Override
                public void onFolderClick(@NonNull FolderEntity folder) {
                    TrackListBottomSheet.showFolder(getParentFragmentManager(), folder.folderId, folder.displayName);
                }

                @Override
                public void onFolderMoreClick(@NonNull FolderEntity folder, @NonNull View anchor) {
                    showFolderMenu(folder, anchor);
                }
            });
            rv.setAdapter(adapter);
            vm.observeFolders().observe(getViewLifecycleOwner(), list -> {
                adapter.submitList(list);
                updateEmptyState(list == null || list.isEmpty(), "No audio folders indexed. Tap Add Folder to pick one.");
            });
        } else if (tabIndex == TAB_PLAYLISTS) {
            rv.setLayoutManager(new LinearLayoutManager(requireContext()));
            PlaylistAdapter adapter = new PlaylistAdapter(new PlaylistAdapter.PlaylistActionListener() {
                @Override
                public void onPlaylistClick(@NonNull PlaylistDao.PlaylistWithCount playlist) {
                    TrackListBottomSheet.showPlaylist(getParentFragmentManager(), playlist.playlistId, playlist.name);
                }

                @Override
                public void onPlaylistMoreClick(@NonNull PlaylistDao.PlaylistWithCount playlist, @NonNull View anchor) {
                    showPlaylistMenu(playlist, anchor);
                }
            });
            rv.setAdapter(adapter);
            vm.observePlaylists().observe(getViewLifecycleOwner(), list -> {
                adapter.submitList(list);
                updateEmptyState(list == null || list.isEmpty(), "No local playlists yet. Create one to organize your music.");
            });
        } else {
            LinearLayoutManager lm = new LinearLayoutManager(requireContext());
            rv.setLayoutManager(lm);
            SongAdapter adapter = new SongAdapter(requireContext(), new SongAdapter.SongActionListener() {
                @Override
                public void onSongClick(@NonNull SongEntity song, int position) {
                    if (position >= 0 && position < latestSongs.size()) {
                        player.playSongs(latestSongs, position, false);
                    }
                }

                @Override
                public void onSongMoreClick(@NonNull SongEntity song, @NonNull View anchor) {
                    SongActionHelper.showSongMenu(requireContext(), getParentFragmentManager(), anchor, song);
                }
            });
            rv.setAdapter(adapter);
            player.observeCurrentSong().observe(getViewLifecycleOwner(), s ->
                adapter.setCurrentPlayingSongId(s != null ? s.songId : -1L)
            );
            vm.observeSongs().observe(getViewLifecycleOwner(), list -> {
                latestSongs = list != null ? list : Collections.emptyList();
                adapter.submitList(latestSongs);
                updateEmptyState(latestSongs.isEmpty(), "No local songs indexed yet.");
            });

            // Optional A-Z fast scroll letter bubble while flinging/scrolling
            rv.addOnScrollListener(new RecyclerView.OnScrollListener() {
                @Override
                public void onScrollStateChanged(@NonNull RecyclerView recyclerView, int newState) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        binding.txtAzBubble.setVisibility(View.GONE);
                    }
                }

                @Override
                public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                    if (Math.abs(dy) > 35 && !latestSongs.isEmpty()) {
                        int first = lm.findFirstVisibleItemPosition();
                        if (first >= 0 && first < latestSongs.size()) {
                            String title = latestSongs.get(first).title;
                            if (!title.isEmpty()) {
                                binding.txtAzBubble.setText(title.substring(0, 1).toUpperCase());
                                binding.txtAzBubble.setVisibility(View.VISIBLE);
                            }
                        }
                    }
                }
            });
        }
    }

    private void showFolderMenu(@NonNull FolderEntity folder, @NonNull View anchor) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        boolean excluded = folder.accessMode == FolderEntity.MODE_EXCLUDED;
        popup.getMenu().add(0, 1, 0, excluded ? "Include Folder" : "Exclude Folder");
        popup.getMenu().add(0, 2, 1, "Rescan Folder");
        if (folder.isSafTree) {
            popup.getMenu().add(0, 3, 2, "Remove Folder Access");
        }
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                app.getFolderManager().setFolderExcluded(folder.folderId, !excluded);
                return true;
            } else if (item.getItemId() == 2) {
                boolean hasPerm = requireActivity() instanceof MainActivity && ((MainActivity) requireActivity()).hasAudioPermission();
                app.getLibraryScanner().rescanFolder(folder, hasPerm);
                return true;
            } else if (item.getItemId() == 3) {
                app.getFolderManager().removeSafFolder(folder, () -> {});
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void showPlaylistMenu(@NonNull PlaylistDao.PlaylistWithCount playlist, @NonNull View anchor) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PopupMenu popup = new PopupMenu(requireContext(), anchor);
        popup.getMenu().add(0, 1, 0, "Play All");
        popup.getMenu().add(0, 2, 1, "Rename");
        popup.getMenu().add(0, 3, 2, "Delete");
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 1) {
                app.getMusicRepository().getPlaylistSongsAsync(playlist.playlistId, songs -> {
                    if (!songs.isEmpty()) {
                        requireActivity().runOnUiThread(() ->
                            app.getPlaybackController().playSongs(songs, 0, false)
                        );
                    }
                });
                return true;
            } else if (item.getItemId() == 2) {
                EditText input = new EditText(requireContext());
                input.setText(playlist.name);
                int pad = FormatUtils.dpToPx(requireContext(), 20);
                input.setPadding(pad, pad, pad, pad);
                new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Rename Playlist")
                    .setView(input)
                    .setPositiveButton("Save", (d, w) -> {
                        String next = input.getText().toString().trim();
                        if (!next.isEmpty()) {
                            app.getMusicRepository().renamePlaylist(playlist.playlistId, next);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
                return true;
            } else if (item.getItemId() == 3) {
                new MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Delete Playlist")
                    .setMessage("Delete \"" + playlist.name + "\"? Local audio files will not be deleted.")
                    .setPositiveButton("Delete", (d, w) -> {
                        app.getMusicRepository().deletePlaylist(playlist.playlistId);
                        Toast.makeText(requireContext(), "Deleted playlist", Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
                return true;
            }
            return false;
        });
        popup.show();
    }

    private void updateEmptyState(boolean isEmpty, @NonNull String message) {
        if (binding == null) return;
        binding.layoutTabEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        binding.txtTabEmptyMessage.setText(message);
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
