package com.example.search;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.SearchDao;
import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.SearchHistoryEntity;
import com.example.data.database.entity.SongEntity;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local-only search repository querying Room + SQLite FTS5.
 */
public class SearchRepository {

    public static class SearchResults {
        public final String query;
        public final List<SongEntity> songs;
        public final List<AlbumEntity> albums;
        public final List<ArtistEntity> artists;

        public SearchResults(@NonNull String query,
                             @NonNull List<SongEntity> songs,
                             @NonNull List<AlbumEntity> albums,
                             @NonNull List<ArtistEntity> artists) {
            this.query = query;
            this.songs = songs;
            this.albums = albums;
            this.artists = artists;
        }

        public boolean isEmpty() {
            return songs.isEmpty() && albums.isEmpty() && artists.isEmpty();
        }
    }

    private final SearchDao searchDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public SearchRepository(@NonNull AurumDatabase database) {
        this.searchDao = database.searchDao();
    }

    @NonNull
    public SearchResults searchLocalSync(@NonNull String rawQuery, int songLimit, int albumLimit, int artistLimit) {
        String trimmed = rawQuery.trim();
        if (trimmed.isEmpty()) {
            return new SearchResults("", Collections.emptyList(), Collections.emptyList(), Collections.emptyList());
        }
        List<SongEntity> songs = searchDao.searchSongs(FtsQueryBuilder.buildSongFtsQuery(trimmed, songLimit, 0));
        List<AlbumEntity> albums = searchDao.searchAlbums(FtsQueryBuilder.buildAlbumSearchQuery(trimmed, albumLimit, 0));
        List<ArtistEntity> artists = searchDao.searchArtists(FtsQueryBuilder.buildArtistSearchQuery(trimmed, artistLimit, 0));
        return new SearchResults(trimmed, songs, albums, artists);
    }

    @NonNull
    public List<SongEntity> searchSongsPageSync(@NonNull String rawQuery, int limit, int offset) {
        String trimmed = rawQuery.trim();
        if (trimmed.isEmpty()) return Collections.emptyList();
        return searchDao.searchSongs(FtsQueryBuilder.buildSongFtsQuery(trimmed, limit, offset));
    }

    @NonNull
    public LiveData<List<SearchHistoryEntity>> observeRecentSearches() {
        return searchDao.observeRecentSearches();
    }

    public void saveSearchQuery(@NonNull String query) {
        String trimmed = query.trim();
        if (trimmed.isEmpty()) return;
        executor.execute(() -> searchDao.insertSearchHistory(
            new SearchHistoryEntity(trimmed, System.currentTimeMillis())
        ));
    }

    public void deleteSearchHistory(long id) {
        executor.execute(() -> searchDao.deleteSearchHistory(id));
    }

    public void clearSearchHistory() {
        executor.execute(searchDao::clearSearchHistory);
    }
}
