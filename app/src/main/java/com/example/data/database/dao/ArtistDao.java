package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Transaction;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.entity.ArtistEntity;

import java.util.List;

@Dao
public abstract class ArtistDao {

    @RawQuery(observedEntities = ArtistEntity.class)
    public abstract LiveData<List<ArtistEntity>> observeArtists(SupportSQLiteQuery query);

    @Query("SELECT * FROM artists ORDER BY artist_name COLLATE NOCASE ASC")
    public abstract List<ArtistEntity> getAllArtistsSync();

    @Query("DELETE FROM artists")
    protected abstract void clearArtists();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract void insertAll(List<ArtistEntity> artists);

    @Transaction
    public void replaceArtists(List<ArtistEntity> artists) {
        clearArtists();
        if (artists != null && !artists.isEmpty()) {
            insertAll(artists);
        }
    }
}
