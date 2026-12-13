package com.example.data.repository;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.AlbumDao;
import com.example.data.database.dao.ArtistDao;
import com.example.data.database.dao.FavoriteDao;
import com.example.data.database.dao.FolderDao;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.dao.SongDao;
import com.example.data.database.dao.UserSettingsDao;
import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.FavoriteEntity;
import com.example.data.database.entity.FolderEntity;
import com.example.data.database.entity.PlaylistEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.search.FtsQueryBuilder;
import com.example.ui.utils.FormatUtils;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MusicRepository {

    @Nullable
    private final Context appContext;
    private final AurumDatabase database;
    private final SongDao songDao;
    private final AlbumDao albumDao;
    private final ArtistDao artistDao;
    private final PlaylistDao playlistDao;
    private final FavoriteDao favoriteDao;
    private final FolderDao folderDao;
    private final UserSettingsDao settingsDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public MusicRepository(@NonNull AurumDatabase database) {
        this(null, database);
    }

    public MusicRepository(@Nullable Context context, @NonNull AurumDatabase database) {
        this.appContext = context != null ? context.getApplicationContext() : null;
        this.database = database;
        this.songDao = database.songDao();
        this.albumDao = database.albumDao();
        this.artistDao = database.artistDao();
        this.playlistDao = database.playlistDao();
        this.favoriteDao = database.favoriteDao();
        this.folderDao = database.folderDao();
        this.settingsDao = database.userSettingsDao();
    }

    public LiveData<Integer> observeActiveSongCount() {
        return songDao.observeActiveSongCount();
    }

    public LiveData<List<SongEntity>> observeSongsSorted(@NonNull String sortBy, boolean asc) {
        SupportSQLiteQuery query = FtsQueryBuilder.buildSongsSortedQuery(sortBy, asc);
        return songDao.observeSongs(query);
    }

    public LiveData<List<SongEntity>> observeRecentlyAdded(int limit) {
        return songDao.observeRecentlyAdded(limit);
    }

    public LiveData<List<AlbumEntity>> observeAlbumsSorted(@NonNull String sortBy, boolean asc) {
        return albumDao.observeAlbums(FtsQueryBuilder.buildAlbumsSortedQuery(sortBy, asc));
    }

    public LiveData<List<ArtistEntity>> observeArtistsSorted(@NonNull String sortBy, boolean asc) {
        return artistDao.observeArtists(FtsQueryBuilder.buildArtistsSortedQuery(sortBy, asc));
    }

    public LiveData<List<FolderEntity>> observeFoldersSorted(@NonNull String sortBy, boolean asc) {
        return folderDao.observeFolders(FtsQueryBuilder.buildFoldersSortedQuery(sortBy, asc));
    }

    public LiveData<List<PlaylistDao.PlaylistWithCount>> observePlaylists() {
        return playlistDao.observePlaylists();
    }

    public LiveData<List<SongEntity>> observePlaylistSongs(long playlistId) {
        return playlistDao.observePlaylistSongs(playlistId);
    }

    public LiveData<List<SongEntity>> observeFavoriteSongs() {
        return favoriteDao.observeFavoriteSongs();
    }

    public LiveData<List<Long>> observeFavoriteIds() {
        return favoriteDao.observeFavoriteIds();
    }

    public LiveData<UserSettingsEntity> observeSettings() {
        return settingsDao.observeSettings();
    }

    @NonNull
    public UserSettingsEntity getSettingsOrDefaultSync() {
        UserSettingsEntity existing = settingsDao.getSettingsSync();
        if (existing == null) {
            existing = new UserSettingsEntity();
            settingsDao.upsertSettings(existing);
        }
        return existing;
    }

    public void saveSettings(@NonNull UserSettingsEntity settings) {
        if (appContext != null) {
            FormatUtils.saveAppearancePrefs(appContext, settings.themeMode, settings.fontFamily, settings.fontScale);
            FormatUtils.saveAutoScanPref(appContext, settings.autoScanOnLaunch);
        }
        executor.execute(() -> settingsDao.upsertSettings(settings));
    }

    public void updateSongTags(long songId,
                               @NonNull String newTitle,
                               @NonNull String newArtist,
                               @NonNull String newAlbum,
                               @Nullable Runnable onDone) {
        executor.execute(() -> {
            SongEntity song = songDao.getSongByIdSync(songId);
            if (song != null) {
                song.title = newTitle.trim().isEmpty() ? song.title : newTitle.trim();
                song.artist = newArtist.trim().isEmpty() ? song.artist : newArtist.trim();
                song.album = newAlbum.trim().isEmpty() ? song.album : newAlbum.trim();
                songDao.upsertSong(song);
                rebuildAlbumsAndArtistsSync();
            }
            if (onDone != null) {
                onDone.run();
            }
        });
    }

    public void toggleFavorite(long songId) {
        executor.execute(() -> {
            if (favoriteDao.countFavoriteSync(songId) > 0) {
                favoriteDao.removeFavorite(songId);
            } else {
                favoriteDao.addFavorite(new FavoriteEntity(songId, System.currentTimeMillis()));
            }
        });
    }

    public void createPlaylist(@NonNull String name, @NonNull List<Long> initialSongIds) {
        executor.execute(() -> {
            long now = System.currentTimeMillis();
            long id = playlistDao.insertPlaylist(new PlaylistEntity(name.trim(), now, now));
            if (initialSongIds != null && !initialSongIds.isEmpty()) {
                playlistDao.addSongsToPlaylist(id, initialSongIds);
            }
        });
    }

    public void renamePlaylist(long playlistId, @NonNull String newName) {
        executor.execute(() -> playlistDao.renamePlaylist(playlistId, newName.trim(), System.currentTimeMillis()));
    }

    public void deletePlaylist(long playlistId) {
        executor.execute(() -> playlistDao.deletePlaylist(playlistId));
    }

    public void addSongToPlaylist(long playlistId, long songId) {
        executor.execute(() -> playlistDao.addSongToPlaylist(playlistId, songId));
    }

    public void removeSongFromPlaylist(long playlistId, long songId) {
        executor.execute(() -> playlistDao.removeSongFromPlaylist(playlistId, songId));
    }

    public void reorderPlaylistSongs(long playlistId, @NonNull List<Long> orderedSongIds) {
        executor.execute(() -> playlistDao.reorderPlaylistSongs(playlistId, orderedSongIds));
    }

    public void getSongsByAlbumAsync(long albumId, @NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(songDao.getSongsByAlbumSync(albumId)));
    }

    public void getSongsByArtistAsync(@NonNull String artistName, @NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(songDao.getSongsByArtistSync(artistName)));
    }

    public void getSongsByFolderAsync(@NonNull String folderId, @NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(songDao.getSongsByFolderSync(folderId)));
    }

    public void getAllActiveSongsAsync(@NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(songDao.getAllActiveSongsSync()));
    }

    public void getFavoriteSongsAsync(@NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(favoriteDao.getFavoriteSongsSync()));
    }

    public void getPlaylistSongsAsync(long playlistId, @NonNull Callback<List<SongEntity>> callback) {
        executor.execute(() -> callback.onResult(playlistDao.getPlaylistSongsSync(playlistId)));
    }

    public void removeDeletedSongsFromDb(@NonNull List<Long> deletedSongIds) {
        if (deletedSongIds.isEmpty()) return;
        executor.execute(() -> {
            songDao.deleteSongsByIds(deletedSongIds);
            rebuildAlbumsAndArtistsSync();
        });
    }

    public void rebuildAlbumsAndArtistsSync() {
        List<SongEntity> activeSongs = songDao.getAllActiveSongsSync();
        java.util.Map<Long, AlbumEntity> albumMap = new java.util.LinkedHashMap<>();
        java.util.Map<String, ArtistEntity> artistMap = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.Set<Long>> artistAlbums = new java.util.HashMap<>();

        for (SongEntity song : activeSongs) {
            AlbumEntity album = albumMap.get(song.albumId);
            if (album == null) {
                String artistLabel = (song.albumArtist != null && !song.albumArtist.trim().isEmpty())
                    ? song.albumArtist : song.artist;
                album = new AlbumEntity(song.albumId, song.album, artistLabel, 0, 0L, song.contentUri);
                albumMap.put(song.albumId, album);
            }
            album.songCount++;
            album.totalDurationMs += song.durationMs;
            if (album.artworkSongUri == null) {
                album.artworkSongUri = song.contentUri;
            }

            String artistKey = song.artist.trim().toLowerCase(java.util.Locale.ROOT);
            ArtistEntity artist = artistMap.get(artistKey);
            if (artist == null) {
                artist = new ArtistEntity(artistKey, song.artist, 0, 0, song.contentUri);
                artistMap.put(artistKey, artist);
                artistAlbums.put(artistKey, new java.util.HashSet<>());
            }
            artist.songCount++;
            artistAlbums.get(artistKey).add(song.albumId);
            artist.albumCount = artistAlbums.get(artistKey).size();
        }

        database.runInTransaction(() -> {
            albumDao.replaceAlbums(new java.util.ArrayList<>(albumMap.values()));
            artistDao.replaceArtists(new java.util.ArrayList<>(artistMap.values()));
        });
    }

    public interface Callback<T> {
        void onResult(T result);
    }
}
