package com.example.ui.dialogs;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.AurumApplication;
import com.example.R;
import com.example.data.database.entity.SongEntity;
import com.example.player.PlaybackController;
import com.example.ui.adapters.SongAdapter;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.button.MaterialButton;

import java.util.Collections;
import java.util.List;

/**
 * Full-screen detail modal displaying tracks for an Album, Artist, Folder, Playlist,
 * Favorites, or Recently Added collection.
 */
public class TrackListBottomSheet extends DialogFragment {

    private static final String ARG_MODE = "mode";
    private static final String ARG_TITLE = "title";
    private static final String ARG_LONG_ID = "long_id";
    private static final String ARG_STR_KEY = "str_key";

    public static final int MODE_ALBUM = 1;
    public static final int MODE_ARTIST = 2;
    public static final int MODE_FOLDER = 3;
    public static final int MODE_PLAYLIST = 4;
    public static final int MODE_FAVORITES = 5;
    public static final int MODE_RECENTLY_ADDED = 6;

    public static void showAlbum(@NonNull FragmentManager fm, long albumId, @NonNull String albumName) {
        show(fm, MODE_ALBUM, albumName, albumId, "");
    }

    public static void showArtist(@NonNull FragmentManager fm, @NonNull String artistName) {
        show(fm, MODE_ARTIST, artistName, 0L, artistName);
    }

    public static void showFolder(@NonNull FragmentManager fm, @NonNull String folderId, @NonNull String folderName) {
        show(fm, MODE_FOLDER, folderName, 0L, folderId);
    }

    public static void showPlaylist(@NonNull FragmentManager fm, long playlistId, @NonNull String playlistName) {
        show(fm, MODE_PLAYLIST, playlistName, playlistId, "");
    }

    public static void showFavorites(@NonNull FragmentManager fm) {
        show(fm, MODE_FAVORITES, "Favorites", 0L, "");
    }

    public static void showRecentlyAdded(@NonNull FragmentManager fm) {
        show(fm, MODE_RECENTLY_ADDED, "Recently Added", 0L, "");
    }

    private static void show(@NonNull FragmentManager fm, int mode, @NonNull String title, long longId, @NonNull String strKey) {
        TrackListBottomSheet sheet = new TrackListBottomSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_MODE, mode);
        args.putString(ARG_TITLE, title);
        args.putLong(ARG_LONG_ID, longId);
        args.putString(ARG_STR_KEY, strKey);
        sheet.setArguments(args);
        sheet.show(fm, "track_list_detail");
    }

    private SongAdapter adapter;
    private List<SongEntity> currentSongs = Collections.emptyList();

    @Override
    public int getTheme() {
        return R.style.Theme_AurumMusic_FullScreenDialog;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        return super.onCreateDialog(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        AurumApplication app = (AurumApplication) requireContext().getApplicationContext();
        PlaybackController player = app.getPlaybackController();

        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumBgMain));

        LinearLayout topBar = new LinearLayout(requireContext());
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pad = FormatUtils.dpToPx(requireContext(), 12);
        topBar.setPadding(pad, pad, pad, pad);

        android.widget.ImageButton btnBack = new android.widget.ImageButton(requireContext());
        btnBack.setImageResource(R.drawable.ic_arrow_back);
        btnBack.setContentDescription(getString(R.string.cd_back));
        btnBack.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        btnBack.setColorFilter(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumTextMain));
        int btnSize = FormatUtils.dpToPx(requireContext(), 48);
        topBar.addView(btnBack, new LinearLayout.LayoutParams(btnSize, btnSize));

        TextView txtTitle = new TextView(requireContext());
        txtTitle.setTextSize(19f);
        txtTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        txtTitle.setTextColor(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumTextMain));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleLp.setMarginStart(FormatUtils.dpToPx(requireContext(), 8));
        topBar.addView(txtTitle, titleLp);
        root.addView(topBar);

        LinearLayout actionRow = new LinearLayout(requireContext());
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        int hPad = FormatUtils.dpToPx(requireContext(), 16);
        actionRow.setPadding(hPad, 0, hPad, FormatUtils.dpToPx(requireContext(), 8));

        MaterialButton btnPlayAll = new MaterialButton(requireContext());
        btnPlayAll.setText(R.string.play_all);
        btnPlayAll.setBackgroundColor(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumGold));
        btnPlayAll.setTextColor(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumOnGold));
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, btnSize, 1f);
        pLp.setMarginEnd(FormatUtils.dpToPx(requireContext(), 6));
        actionRow.addView(btnPlayAll, pLp);

        MaterialButton btnShuffleAll = new MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnShuffleAll.setText(R.string.shuffle_all);
        btnShuffleAll.setTextColor(FormatUtils.resolveThemeColor(requireContext(), R.attr.aurumGoldLight));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, btnSize, 1f);
        sLp.setMarginStart(FormatUtils.dpToPx(requireContext(), 6));
        actionRow.addView(btnShuffleAll, sLp);
        root.addView(actionRow);

        RecyclerView rv = new RecyclerView(requireContext());
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new SongAdapter(requireContext(), new SongAdapter.SongActionListener() {
            @Override
            public void onSongClick(@NonNull SongEntity song, int position) {
                player.playSongs(currentSongs, position, false);
            }

            @Override
            public void onSongMoreClick(@NonNull SongEntity song, @NonNull View anchor) {
                SongActionHelper.showSongMenu(requireContext(), getParentFragmentManager(), anchor, song);
            }
        });
        rv.setAdapter(adapter);
        root.addView(rv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        Bundle args = getArguments();
        int mode = args != null ? args.getInt(ARG_MODE, MODE_ALBUM) : MODE_ALBUM;
        String title = args != null ? args.getString(ARG_TITLE, "") : "";
        long longId = args != null ? args.getLong(ARG_LONG_ID, 0L) : 0L;
        String strKey = args != null ? args.getString(ARG_STR_KEY, "") : "";
        txtTitle.setText(title);

        btnBack.setOnClickListener(v -> dismiss());
        btnPlayAll.setOnClickListener(v -> {
            if (!currentSongs.isEmpty()) player.playSongs(currentSongs, 0, false);
        });
        btnShuffleAll.setOnClickListener(v -> {
            if (!currentSongs.isEmpty()) player.playSongs(currentSongs, 0, true);
        });

        player.observeCurrentSong().observe(getViewLifecycleOwner(), s ->
            adapter.setCurrentPlayingSongId(s != null ? s.songId : -1L)
        );

        switch (mode) {
            case MODE_ALBUM:
                app.getMusicRepository().getSongsByAlbumAsync(longId, list -> rv.post(() -> submit(list)));
                break;
            case MODE_ARTIST:
                app.getMusicRepository().getSongsByArtistAsync(strKey, list -> rv.post(() -> submit(list)));
                break;
            case MODE_FOLDER:
                app.getMusicRepository().getSongsByFolderAsync(strKey, list -> rv.post(() -> submit(list)));
                break;
            case MODE_PLAYLIST:
                app.getMusicRepository().observePlaylistSongs(longId).observe(getViewLifecycleOwner(), this::submit);
                break;
            case MODE_FAVORITES:
                app.getMusicRepository().observeFavoriteSongs().observe(getViewLifecycleOwner(), this::submit);
                break;
            case MODE_RECENTLY_ADDED:
                app.getMusicRepository().observeRecentlyAdded(50).observe(getViewLifecycleOwner(), this::submit);
                break;
        }
        return root;
    }

    private void submit(@NonNull List<SongEntity> list) {
        currentSongs = list;
        adapter.submitList(list);
    }
}
