package com.example.ui.duplicates;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.AurumApplication;
import com.example.data.database.entity.SongEntity;
import com.example.data.repository.MusicRepository;
import com.example.duplicate.DuplicateScanner;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class DuplicatesViewModel extends AndroidViewModel {

    private final MusicRepository repository;
    private final DuplicateScanner scanner;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancelled = new AtomicBoolean(false);

    private final MutableLiveData<Boolean> scanning = new MutableLiveData<>(false);
    private final MutableLiveData<DuplicateScanner.ScanResult> scanResult = new MutableLiveData<>(
        new DuplicateScanner.ScanResult(Collections.emptyList(), Collections.emptyList())
    );
    private final MutableLiveData<Set<Long>> selectedSongIds = new MutableLiveData<>(new HashSet<>());

    public DuplicatesViewModel(@NonNull Application application) {
        super(application);
        this.repository = ((AurumApplication) application).getMusicRepository();
        this.scanner = new DuplicateScanner(application);
    }

    public LiveData<Boolean> observeScanning() { return scanning; }
    public LiveData<DuplicateScanner.ScanResult> observeScanResult() { return scanResult; }
    public LiveData<Set<Long>> observeSelectedSongIds() { return selectedSongIds; }

    public void startScan() {
        if (Boolean.TRUE.equals(scanning.getValue())) return;
        cancelled.set(false);
        scanning.setValue(true);
        // Never pre-select any files by default
        selectedSongIds.setValue(new HashSet<>());
        repository.getAllActiveSongsAsync(songs -> executor.execute(() -> {
            DuplicateScanner.ScanResult result = scanner.scan(songs, cancelled);
            scanResult.postValue(result);
            scanning.postValue(false);
        }));
    }

    public void toggleSelection(long songId) {
        Set<Long> next = new HashSet<>(selectedSongIds.getValue() != null ? selectedSongIds.getValue() : Collections.emptySet());
        if (next.contains(songId)) {
            next.remove(songId);
        } else {
            next.add(songId);
        }
        selectedSongIds.setValue(next);
    }

    /**
     * Selects all copies except the first/newest copy in exact duplicate groups.
     */
    public void selectExactCopiesKeepOne() {
        DuplicateScanner.ScanResult res = scanResult.getValue();
        if (res == null) return;
        Set<Long> next = new HashSet<>();
        for (DuplicateScanner.DuplicateGroup group : res.exactGroups) {
            for (int i = 1; i < group.songs.size(); i++) {
                next.add(group.songs.get(i).songId);
            }
        }
        selectedSongIds.setValue(next);
    }

    public void clearSelection() {
        selectedSongIds.setValue(new HashSet<>());
    }

    @NonNull
    public List<SongEntity> getSelectedSongs() {
        DuplicateScanner.ScanResult res = scanResult.getValue();
        Set<Long> ids = selectedSongIds.getValue();
        if (res == null || ids == null || ids.isEmpty()) return Collections.emptyList();
        List<SongEntity> out = new ArrayList<>();
        for (DuplicateScanner.DuplicateGroup g : res.exactGroups) {
            for (SongEntity s : g.songs) {
                if (ids.contains(s.songId)) out.add(s);
            }
        }
        for (DuplicateScanner.DuplicateGroup g : res.similarGroups) {
            for (SongEntity s : g.songs) {
                if (ids.contains(s.songId)) out.add(s);
            }
        }
        return out;
    }

    public void onSongsDeletedConfirmed(@NonNull List<Long> deletedIds) {
        repository.removeDeletedSongsFromDb(deletedIds);
        selectedSongIds.setValue(new HashSet<>());
        // Re-scan after DB updates
        startScan();
    }

    @Override
    protected void onCleared() {
        cancelled.set(true);
        executor.shutdownNow();
        super.onCleared();
    }
}
