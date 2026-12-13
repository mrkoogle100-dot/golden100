package com.example.data.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.data.database.entity.PlaybackStateEntity;

@Dao
public interface PlaybackStateDao {

    @Query("SELECT * FROM playback_state WHERE id = 1 LIMIT 1")
    PlaybackStateEntity getPlaybackStateSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertPlaybackState(PlaybackStateEntity state);
}
