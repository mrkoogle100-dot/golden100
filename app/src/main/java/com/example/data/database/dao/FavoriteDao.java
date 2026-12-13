package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.data.database.entity.FavoriteEntity;
import com.example.data.database.entity.SongEntity;

import java.util.List;

@Dao
public interface FavoriteDao {

    @Query("SELECT s.* FROM songs s INNER JOIN favorites f ON s.song_id = f.song_id " +
           "WHERE s.is_excluded = 0 ORDER BY f.added_at DESC")
    LiveData<List<SongEntity>> observeFavoriteSongs();

    @Query("SELECT s.* FROM songs s INNER JOIN favorites f ON s.song_id = f.song_id " +
           "WHERE s.is_excluded = 0 ORDER BY f.added_at DESC")
    List<SongEntity> getFavoriteSongsSync();

    @Query("SELECT song_id FROM favorites")
    LiveData<List<Long>> observeFavoriteIds();

    @Query("SELECT COUNT(*) FROM favorites WHERE song_id = :songId")
    int countFavoriteSync(long songId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void addFavorite(FavoriteEntity favorite);

    @Query("DELETE FROM favorites WHERE song_id = :songId")
    void removeFavorite(long songId);
}
