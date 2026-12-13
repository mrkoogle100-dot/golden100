package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.room.Transaction;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.entity.AlbumEntity;

import java.util.List;

@Dao
public abstract class AlbumDao {

    @RawQuery(observedEntities = AlbumEntity.class)
    public abstract LiveData<List<AlbumEntity>> observeAlbums(SupportSQLiteQuery query);

    @Query("SELECT * FROM albums ORDER BY album_name COLLATE NOCASE ASC")
    public abstract List<AlbumEntity> getAllAlbumsSync();

    @Query("DELETE FROM albums")
    protected abstract void clearAlbums();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    protected abstract void insertAll(List<AlbumEntity> albums);

    @Transaction
    public void replaceAlbums(List<AlbumEntity> albums) {
        clearAlbums();
        if (albums != null && !albums.isEmpty()) {
            insertAll(albums);
        }
    }
}
