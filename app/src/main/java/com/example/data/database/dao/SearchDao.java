package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.SearchHistoryEntity;
import com.example.data.database.entity.SongEntity;

import java.util.List;

@Dao
public interface SearchDao {

    @RawQuery
    List<SongEntity> searchSongs(SupportSQLiteQuery query);

    @RawQuery
    List<AlbumEntity> searchAlbums(SupportSQLiteQuery query);

    @RawQuery
    List<ArtistEntity> searchArtists(SupportSQLiteQuery query);

    @Query("SELECT * FROM search_history ORDER BY searched_at DESC LIMIT 15")
    LiveData<List<SearchHistoryEntity>> observeRecentSearches();

    @Query("SELECT * FROM search_history ORDER BY searched_at DESC LIMIT 15")
    List<SearchHistoryEntity> getRecentSearchesSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertSearchHistory(SearchHistoryEntity history);

    @Query("DELETE FROM search_history WHERE id = :id")
    void deleteSearchHistory(long id);

    @Query("DELETE FROM search_history")
    void clearSearchHistory();
}
