package com.example.ui.home;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;
import androidx.lifecycle.Transformations;

import com.example.AurumApplication;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.FolderEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.data.repository.MusicRepository;
import com.example.library.LibraryScanner;

import java.util.List;
import java.util.Objects;

public class LibraryViewModel extends AndroidViewModel {

    public static class SortOption {
        public final String sortBy;
        public final boolean ascending;

        public SortOption(@NonNull String sortBy, boolean ascending) {
            this.sortBy = sortBy;
            this.ascending = ascending;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof SortOption)) return false;
            SortOption that = (SortOption) o;
            return ascending == that.ascending && Objects.equals(sortBy, that.sortBy);
        }

        @Override
        public int hashCode() {
            return Objects.hash(sortBy, ascending);
        }
    }

    private final MusicRepository repository;
    private final LibraryScanner scanner;

    private final MutableLiveData<SortOption> songsSort = new MutableLiveData<>(
        new SortOption(UserSettingsEntity.SORT_TITLE, true)
    );
    private final MutableLiveData<SortOption> albumsSort = new MutableLiveData<>(
        new SortOption(UserSettingsEntity.SORT_TITLE, true)
    );
    private final MutableLiveData<SortOption> artistsSort = new MutableLiveData<>(
        new SortOption(UserSettingsEntity.SORT_TITLE, true)
    );
    private final MutableLiveData<SortOption> foldersSort = new MutableLiveData<>(
        new SortOption(UserSettingsEntity.SORT_TITLE, true)
    );

    private final LiveData<List<SongEntity>> songs;
    private final LiveData<List<AlbumEntity>> albums;
    private final LiveData<List<ArtistEntity>> artists;
    private final LiveData<List<FolderEntity>> folders;
    private final Observer<UserSettingsEntity> settingsObserver;

    public LibraryViewModel(@NonNull Application application) {
        super(application);
        AurumApplication app = (AurumApplication) application;
        this.repository = app.getMusicRepository();
        this.scanner = app.getLibraryScanner();

        this.songs = Transformations.switchMap(songsSort, opt -> repository.observeSongsSorted(opt.sortBy, opt.ascending));
        this.albums = Transformations.switchMap(albumsSort, opt -> repository.observeAlbumsSorted(opt.sortBy, opt.ascending));
        this.artists = Transformations.switchMap(artistsSort, opt -> repository.observeArtistsSorted(opt.sortBy, opt.ascending));
        this.folders = Transformations.switchMap(foldersSort, opt -> repository.observeFoldersSorted(opt.sortBy, opt.ascending));

        this.settingsObserver = settings -> {
            if (settings != null) {
                SortOption nextSongs = new SortOption(settings.songsSortBy, settings.songsSortAsc);
                if (!nextSongs.equals(songsSort.getValue())) songsSort.setValue(nextSongs);

                SortOption nextAlbums = new SortOption(settings.albumsSortBy, settings.albumsSortAsc);
                if (!nextAlbums.equals(albumsSort.getValue())) albumsSort.setValue(nextAlbums);

                SortOption nextArtists = new SortOption(settings.artistsSortBy, settings.artistsSortAsc);
                if (!nextArtists.equals(artistsSort.getValue())) artistsSort.setValue(nextArtists);

                SortOption nextFolders = new SortOption(settings.foldersSortBy, settings.foldersSortAsc);
                if (!nextFolders.equals(foldersSort.getValue())) foldersSort.setValue(nextFolders);
            }
        };
        repository.observeSettings().observeForever(settingsObserver);
    }

    @Override
    protected void onCleared() {
        repository.observeSettings().removeObserver(settingsObserver);
        super.onCleared();
    }

    public LiveData<Integer> observeSongCount() { return repository.observeActiveSongCount(); }
    public LiveData<List<SongEntity>> observeSongs() { return songs; }
    public LiveData<List<SongEntity>> observeRecentlyAdded() { return repository.observeRecentlyAdded(50); }
    public LiveData<List<SongEntity>> observeFavorites() { return repository.observeFavoriteSongs(); }
    public LiveData<List<Long>> observeFavoriteIds() { return repository.observeFavoriteIds(); }
    public LiveData<List<AlbumEntity>> observeAlbums() { return albums; }
    public LiveData<List<ArtistEntity>> observeArtists() { return artists; }
    public LiveData<List<FolderEntity>> observeFolders() { return folders; }
    public LiveData<List<PlaylistDao.PlaylistWithCount>> observePlaylists() { return repository.observePlaylists(); }
    public LiveData<LibraryScanner.ScanProgress> observeScanProgress() { return scanner.observeScanProgress(); }
    public LiveData<UserSettingsEntity> observeSettings() { return repository.observeSettings(); }

    public void updateTabSort(int tabIndex, @NonNull String sortBy, boolean ascending) {
        SortOption opt = new SortOption(sortBy, ascending);
        switch (tabIndex) {
            case 0:
                songsSort.setValue(opt);
                break;
            case 1:
                albumsSort.setValue(opt);
                break;
            case 2:
                artistsSort.setValue(opt);
                break;
            case 3:
                foldersSort.setValue(opt);
                break;
        }
        new Thread(() -> {
            UserSettingsEntity s = repository.getSettingsOrDefaultSync();
            switch (tabIndex) {
                case 0: s.songsSortBy = sortBy; s.songsSortAsc = ascending; break;
                case 1: s.albumsSortBy = sortBy; s.albumsSortAsc = ascending; break;
                case 2: s.artistsSortBy = sortBy; s.artistsSortAsc = ascending; break;
                case 3: s.foldersSortBy = sortBy; s.foldersSortAsc = ascending; break;
            }
            repository.saveSettings(s);
        }).start();
    }

    @NonNull
    public SortOption getSortForTab(int tabIndex) {
        SortOption opt = null;
        switch (tabIndex) {
            case 0: opt = songsSort.getValue(); break;
            case 1: opt = albumsSort.getValue(); break;
            case 2: opt = artistsSort.getValue(); break;
            case 3: opt = foldersSort.getValue(); break;
        }
        return opt != null ? opt : new SortOption(UserSettingsEntity.SORT_TITLE, true);
    }
}
