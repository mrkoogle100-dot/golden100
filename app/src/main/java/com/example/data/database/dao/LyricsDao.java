package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.ColumnInfo;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.data.database.entity.LyricsEntity;

import java.util.List;

@Dao
public interface LyricsDao {

    class LyricsWithSong {
        @ColumnInfo(name = "song_id")
        public long songId;

        @ColumnInfo(name = "title")
        public String title;

        @ColumnInfo(name = "artist")
        public String artist;

        @ColumnInfo(name = "source_type")
        public String sourceType;

        @ColumnInfo(name = "offset_ms")
        public long offsetMs;

        @ColumnInfo(name = "updated_at")
        public long updatedAt;
    }

    @Query("SELECT * FROM lyrics WHERE song_id = :songId LIMIT 1")
    LiveData<LyricsEntity> observeLyrics(long songId);

    @Query("SELECT * FROM lyrics WHERE song_id = :songId LIMIT 1")
    LyricsEntity getLyricsSync(long songId);

    @Query("SELECT l.song_id, s.title, s.artist, l.source_type, l.offset_ms, l.updated_at " +
           "FROM lyrics l INNER JOIN songs s ON l.song_id = s.song_id " +
           "ORDER BY l.updated_at DESC")
    LiveData<List<LyricsWithSong>> observeImportedLyrics();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertLyrics(LyricsEntity lyrics);

    @Query("UPDATE lyrics SET offset_ms = :offsetMs, updated_at = :updatedAt WHERE song_id = :songId")
    void updateOffset(long songId, long offsetMs, long updatedAt);

    @Query("DELETE FROM lyrics WHERE song_id = :songId")
    void deleteLyrics(long songId);
}
