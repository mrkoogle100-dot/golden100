package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.ColumnInfo;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import com.example.data.database.entity.PlaylistEntity;
import com.example.data.database.entity.PlaylistSongCrossRef;
import com.example.data.database.entity.SongEntity;

import java.util.List;

@Dao
public abstract class PlaylistDao {

    public static class PlaylistWithCount {
        @ColumnInfo(name = "playlist_id")
        public long playlistId;

        @ColumnInfo(name = "name")
        public String name;

        @ColumnInfo(name = "created_at")
        public long createdAt;

        @ColumnInfo(name = "updated_at")
        public long updatedAt;

        @ColumnInfo(name = "song_count")
        public int songCount;
    }

    @Query("SELECT p.playlist_id, p.name, p.created_at, p.updated_at, " +
           "COUNT(s.song_id) AS song_count " +
           "FROM playlists p " +
           "LEFT JOIN playlist_songs ps ON p.playlist_id = ps.playlist_id " +
           "LEFT JOIN songs s ON ps.song_id = s.song_id AND s.is_excluded = 0 " +
           "GROUP BY p.playlist_id " +
           "ORDER BY p.updated_at DESC, p.name COLLATE NOCASE ASC")
    public abstract LiveData<List<PlaylistWithCount>> observePlaylists();

    @Query("SELECT p.playlist_id, p.name, p.created_at, p.updated_at, " +
           "COUNT(s.song_id) AS song_count " +
           "FROM playlists p " +
           "LEFT JOIN playlist_songs ps ON p.playlist_id = ps.playlist_id " +
           "LEFT JOIN songs s ON ps.song_id = s.song_id AND s.is_excluded = 0 " +
           "GROUP BY p.playlist_id " +
           "ORDER BY p.updated_at DESC, p.name COLLATE NOCASE ASC")
    public abstract List<PlaylistWithCount> getPlaylistsSync();

    @Query("SELECT s.* FROM songs s " +
           "INNER JOIN playlist_songs ps ON s.song_id = ps.song_id " +
           "WHERE ps.playlist_id = :playlistId AND s.is_excluded = 0 " +
           "ORDER BY ps.position ASC")
    public abstract LiveData<List<SongEntity>> observePlaylistSongs(long playlistId);

    @Query("SELECT s.* FROM songs s " +
           "INNER JOIN playlist_songs ps ON s.song_id = ps.song_id " +
           "WHERE ps.playlist_id = :playlistId AND s.is_excluded = 0 " +
           "ORDER BY ps.position ASC")
    public abstract List<SongEntity> getPlaylistSongsSync(long playlistId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public abstract long insertPlaylist(PlaylistEntity playlist);

    @Query("UPDATE playlists SET name = :name, updated_at = :updatedAt WHERE playlist_id = :playlistId")
    public abstract void renamePlaylist(long playlistId, String name, long updatedAt);

    @Query("DELETE FROM playlists WHERE playlist_id = :playlistId")
    public abstract void deletePlaylist(long playlistId);

    @Query("SELECT COALESCE(MAX(position), -1) FROM playlist_songs WHERE playlist_id = :playlistId")
    protected abstract int getMaxPosition(long playlistId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract long insertCrossRef(PlaylistSongCrossRef crossRef);

    @Query("UPDATE playlists SET updated_at = :updatedAt WHERE playlist_id = :playlistId")
    protected abstract void touchPlaylist(long playlistId, long updatedAt);

    @Transaction
    public void addSongToPlaylist(long playlistId, long songId) {
        int nextPos = getMaxPosition(playlistId) + 1;
        insertCrossRef(new PlaylistSongCrossRef(playlistId, songId, nextPos));
        touchPlaylist(playlistId, System.currentTimeMillis());
    }

    @Transaction
    public void addSongsToPlaylist(long playlistId, List<Long> songIds) {
        int nextPos = getMaxPosition(playlistId) + 1;
        for (Long songId : songIds) {
            if (songId != null) {
                long inserted = insertCrossRef(new PlaylistSongCrossRef(playlistId, songId, nextPos));
                if (inserted != -1L) {
                    nextPos++;
                }
            }
        }
        touchPlaylist(playlistId, System.currentTimeMillis());
    }

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId AND song_id = :songId")
    public abstract void removeSongFromPlaylist(long playlistId, long songId);

    @Query("DELETE FROM playlist_songs WHERE playlist_id = :playlistId")
    protected abstract void clearPlaylistSongs(long playlistId);

    @Transaction
    public void reorderPlaylistSongs(long playlistId, List<Long> orderedSongIds) {
        clearPlaylistSongs(playlistId);
        for (int i = 0; i < orderedSongIds.size(); i++) {
            insertCrossRef(new PlaylistSongCrossRef(playlistId, orderedSongIds.get(i), i));
        }
        touchPlaylist(playlistId, System.currentTimeMillis());
    }
}
