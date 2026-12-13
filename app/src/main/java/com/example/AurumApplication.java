package com.example;

import android.app.Application;

import androidx.annotation.NonNull;

import com.example.data.database.AurumDatabase;
import com.example.data.media.ArtworkManager;
import com.example.data.repository.MusicRepository;
import com.example.equalizer.EqualizerManager;
import com.example.library.FolderManager;
import com.example.library.LibraryScanner;
import com.example.lyrics.LyricsManager;
import com.example.player.PlaybackController;
import com.example.player.SleepTimerManager;
import com.example.search.SearchRepository;
import com.example.ui.utils.FormatUtils;

/**
 * Application entry point holding offline-only singleton dependencies.
 */
public class AurumApplication extends Application {

    private AurumDatabase database;
    private MusicRepository musicRepository;
    private SearchRepository searchRepository;
    private LibraryScanner libraryScanner;
    private FolderManager folderManager;
    private ArtworkManager artworkManager;
    private LyricsManager lyricsManager;
    private EqualizerManager equalizerManager;
    private SleepTimerManager sleepTimerManager;
    private PlaybackController playbackController;

    @Override
    public void onCreate() {
        super.onCreate();
        FormatUtils.applyNightModeFromPrefs(this);
        database = AurumDatabase.getInstance(this);
        musicRepository = new MusicRepository(this, database);
        searchRepository = new SearchRepository(database);
        libraryScanner = new LibraryScanner(this, database, musicRepository);
        folderManager = new FolderManager(this, database, musicRepository);
        artworkManager = ArtworkManager.getInstance(this);
        lyricsManager = new LyricsManager(this, database);
        equalizerManager = new EqualizerManager(this, database);
        sleepTimerManager = new SleepTimerManager();
        playbackController = new PlaybackController(this, database, musicRepository, sleepTimerManager);
    }

    @NonNull public AurumDatabase getDatabase() { return database; }
    @NonNull public MusicRepository getMusicRepository() { return musicRepository; }
    @NonNull public SearchRepository getSearchRepository() { return searchRepository; }
    @NonNull public LibraryScanner getLibraryScanner() { return libraryScanner; }
    @NonNull public FolderManager getFolderManager() { return folderManager; }
    @NonNull public ArtworkManager getArtworkManager() { return artworkManager; }
    @NonNull public LyricsManager getLyricsManager() { return lyricsManager; }
    @NonNull public EqualizerManager getEqualizerManager() { return equalizerManager; }
    @NonNull public SleepTimerManager getSleepTimerManager() { return sleepTimerManager; }
    @NonNull public PlaybackController getPlaybackController() { return playbackController; }
}
