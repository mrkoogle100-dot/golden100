package com.example.ui.dialogs;

import android.content.Context;
import android.view.View;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentManager;

import com.example.AurumApplication;
import com.example.R;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.entity.SongEntity;
import com.example.data.repository.MusicRepository;
import com.example.player.PlaybackController;
import com.example.ui.lyrics.LyricsFragment;
import com.example.ui.utils.FormatUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;

public final class SongActionHelper {

    private SongActionHelper() {}

    public static void showSongMenu(@NonNull Context context,
                                    @NonNull FragmentManager fragmentManager,
                                    @NonNull View anchor,
                                    @NonNull SongEntity song) {
        AurumApplication app = (AurumApplication) context.getApplicationContext();
        PlaybackController player = app.getPlaybackController();
        MusicRepository repo = app.getMusicRepository();

        PopupMenu menu = new PopupMenu(context, anchor);
        menu.getMenuInflater().inflate(R.menu.menu_song_item, menu.getMenu());
        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.song_play_next) {
                player.playNext(song);
                Toast.makeText(context, "Playing next: " + song.title, Toast.LENGTH_SHORT).show();
                return true;
            } else if (id == R.id.song_add_queue) {
                player.addToQueue(song);
                Toast.makeText(context, "Added to queue: " + song.title, Toast.LENGTH_SHORT).show();
                return true;
            } else if (id == R.id.song_add_playlist) {
                showAddToPlaylistDialog(context, song);
                return true;
            } else if (id == R.id.song_toggle_favorite) {
                repo.toggleFavorite(song.songId);
                Toast.makeText(context, "Updated Favorites", Toast.LENGTH_SHORT).show();
                return true;
            } else if (id == R.id.song_view_lyrics) {
                LyricsFragment.showForSong(fragmentManager, song.songId);
                return true;
            } else if (id == R.id.song_edit_tags) {
                showEditTagsDialog(context, song);
                return true;
            } else if (id == R.id.song_details) {
                showTrackDetailsDialog(context, song);
                return true;
            }
            return false;
        });
        menu.show();
    }

    public static void showAddToPlaylistDialog(@NonNull Context context, @NonNull SongEntity song) {
        AurumApplication app = (AurumApplication) context.getApplicationContext();
        Executors.newSingleThreadExecutor().execute(() -> {
            List<PlaylistDao.PlaylistWithCount> playlists = app.getDatabase().playlistDao().getPlaylistsSync();
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                String[] names = new String[playlists.size() + 1];
                names[0] = "+ Create New Playlist";
                for (int i = 0; i < playlists.size(); i++) {
                    names[i + 1] = playlists.get(i).name + " (" + playlists.get(i).songCount + ")";
                }
                new MaterialAlertDialogBuilder(context)
                    .setTitle("Add to Playlist")
                    .setItems(names, (d, which) -> {
                        if (which == 0) {
                            showCreatePlaylistDialog(context, Collections.singletonList(song.songId));
                        } else {
                            PlaylistDao.PlaylistWithCount selected = playlists.get(which - 1);
                            app.getMusicRepository().addSongToPlaylist(selected.playlistId, song.songId);
                            Toast.makeText(context, "Added to " + selected.name, Toast.LENGTH_SHORT).show();
                        }
                    })
                    .show();
            });
        });
    }

    public static void showCreatePlaylistDialog(@NonNull Context context, @NonNull List<Long> initialSongIds) {
        AurumApplication app = (AurumApplication) context.getApplicationContext();
        EditText input = new EditText(context);
        input.setHint("Playlist name");
        int pad = FormatUtils.dpToPx(context, 20);
        input.setPadding(pad, pad, pad, pad);

        new MaterialAlertDialogBuilder(context)
            .setTitle(R.string.create_playlist)
            .setView(input)
            .setPositiveButton("Create", (d, w) -> {
                String name = input.getText().toString().trim();
                if (!name.isEmpty()) {
                    app.getMusicRepository().createPlaylist(name, initialSongIds);
                    Toast.makeText(context, "Created \"" + name + "\"", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    public static void showTrackDetailsDialog(@NonNull Context context, @NonNull SongEntity song) {
        String msg = "Title: " + song.title
            + "\nArtist: " + song.artist
            + "\nAlbum: " + song.album
            + "\nDuration: " + FormatUtils.formatDuration(song.durationMs)
            + "\nFile: " + song.fileName
            + "\nSize: " + FormatUtils.formatFileSize(song.fileSize)
            + "\nFolder: " + song.folderPath
            + "\nFormat: " + song.mimeType
            + "\nModified: " + FormatUtils.formatDateSeconds(song.dateModifiedSec);

        new MaterialAlertDialogBuilder(context)
            .setTitle("Track Details")
            .setMessage(msg)
            .setPositiveButton("Close", null)
            .show();
    }

    public static void showEditTagsDialog(@NonNull Context context, @NonNull SongEntity song) {
        AurumApplication app = (AurumApplication) context.getApplicationContext();
        android.widget.LinearLayout container = new android.widget.LinearLayout(context);
        container.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = FormatUtils.dpToPx(context, 20);
        container.setPadding(pad, pad / 2, pad, 0);

        EditText editTitle = new EditText(context);
        editTitle.setHint("Song Title");
        editTitle.setText(song.title);
        container.addView(editTitle);

        EditText editArtist = new EditText(context);
        editArtist.setHint("Artist");
        editArtist.setText(song.artist);
        container.addView(editArtist);

        EditText editAlbum = new EditText(context);
        editAlbum.setHint("Album");
        editAlbum.setText(song.album);
        container.addView(editAlbum);

        new MaterialAlertDialogBuilder(context)
            .setTitle("Edit Song Tags (Offline)")
            .setView(container)
            .setPositiveButton("Save", (d, w) -> {
                String title = editTitle.getText().toString();
                String artist = editArtist.getText().toString();
                String album = editAlbum.getText().toString();
                app.getMusicRepository().updateSongTags(song.songId, title, artist, album, () ->
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                        Toast.makeText(context, "Tags updated offline", Toast.LENGTH_SHORT).show()
                    )
                );
            })
            .setNegativeButton("Cancel", null)
            .show();
    }
}
