package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.entity.SongEntity;

import java.util.List;

@Dao
public interface SongDao {

    @Query("SELECT COUNT(*) FROM songs WHERE is_excluded = 0")
    LiveData<Integer> observeActiveSongCount();

    @Query("SELECT COUNT(*) FROM songs WHERE is_excluded = 0")
    int getActiveSongCountSync();

    @RawQuery(observedEntities = SongEntity.class)
    LiveData<List<SongEntity>> observeSongs(SupportSQLiteQuery query);

    @Query("SELECT * FROM songs WHERE is_excluded = 0 ORDER BY date_added_sec DESC, title ASC LIMIT :limit")
    LiveData<List<SongEntity>> observeRecentlyAdded(int limit);

    @Query("SELECT * FROM songs WHERE is_excluded = 0 ORDER BY title COLLATE NOCASE ASC")
    List<SongEntity> getAllActiveSongsSync();

    @Query("SELECT * FROM songs")
    List<SongEntity> getAllSongsSync();

    @Query("SELECT * FROM songs WHERE song_id = :songId LIMIT 1")
    SongEntity getSongByIdSync(long songId);

    @Query("SELECT * FROM songs WHERE song_id IN (:songIds)")
    List<SongEntity> getSongsByIdsSync(List<Long> songIds);

    @Query("SELECT * FROM songs WHERE is_excluded = 0 AND album_id = :albumId ORDER BY track_number ASC, title COLLATE NOCASE ASC")
    List<SongEntity> getSongsByAlbumSync(long albumId);

    @Query("SELECT * FROM songs WHERE is_excluded = 0 AND LOWER(artist) = LOWER(:artistName) ORDER BY album COLLATE NOCASE ASC, track_number ASC, title COLLATE NOCASE ASC")
    List<SongEntity> getSongsByArtistSync(String artistName);

    @Query("SELECT * FROM songs WHERE folder_id = :folderId ORDER BY title COLLATE NOCASE ASC")
    List<SongEntity> getSongsByFolderSync(String folderId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertSongs(List<SongEntity> songs);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertSong(SongEntity song);

    @Query("DELETE FROM songs WHERE song_id IN (:songIds)")
    void deleteSongsByIds(List<Long> songIds);

    @Query("DELETE FROM songs WHERE folder_id = :folderId")
    void deleteSongsByFolderId(String folderId);

    @Query("UPDATE songs SET is_excluded = :excluded WHERE folder_id = :folderId")
    void updateExcludedForFolder(String folderId, boolean excluded);

    @Query("SELECT COUNT(*) FROM songs WHERE is_excluded = 0 AND file_size > 0")
    int countNonZeroSongsSync();
}
