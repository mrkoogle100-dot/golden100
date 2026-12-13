package com.example.library;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.FolderDao;
import com.example.data.database.dao.SongDao;
import com.example.data.database.entity.FolderEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.data.repository.MusicRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Background incremental music scanner that updates Room database, FTS5 index,
 * folders, albums, and artists while preserving playlists and favorites.
 */
public class LibraryScanner {

    public static class ScanProgress {
        public final boolean scanning;
        public final int scannedCount;
        public final int totalCount;
        public final String currentFolder;
        public final String statusMessage;

        public ScanProgress(boolean scanning, int scannedCount, int totalCount,
                            @NonNull String currentFolder, @NonNull String statusMessage) {
            this.scanning = scanning;
            this.scannedCount = scannedCount;
            this.totalCount = totalCount;
            this.currentFolder = currentFolder;
            this.statusMessage = statusMessage;
        }
    }

    private final AurumDatabase database;
    private final SongDao songDao;
    private final FolderDao folderDao;
    private final MusicRepository repository;
    private final MediaStoreRepository mediaStoreRepository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<ScanProgress> scanProgress = new MutableLiveData<>(
        new ScanProgress(false, 0, 0, "", "")
    );
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private Future<?> activeScan;

    public LibraryScanner(@NonNull Context context,
                          @NonNull AurumDatabase database,
                          @NonNull MusicRepository repository) {
        this.database = database;
        this.songDao = database.songDao();
        this.folderDao = database.folderDao();
        this.repository = repository;
        this.mediaStoreRepository = new MediaStoreRepository(context);
    }

    public LiveData<ScanProgress> observeScanProgress() {
        return scanProgress;
    }

    public synchronized void startFullScan(boolean hasAudioPermission) {
        if (activeScan != null && !activeScan.isDone()) {
            return;
        }
        cancelled.set(false);
        scanProgress.postValue(new ScanProgress(true, 0, 0, "", "Scanning local audio files…"));

        activeScan = executor.submit(() -> {
            try {
                UserSettingsEntity settings = repository.getSettingsOrDefaultSync();
                int minDurationSec = settings.minDurationSec;

                List<FolderEntity> existingFolders = folderDao.getAllFoldersSync();
                Map<String, FolderEntity> folderMap = new LinkedHashMap<>();
                for (FolderEntity f : existingFolders) {
                    f.trackCount = 0;
                    folderMap.put(f.folderId, f);
                }

                List<SongEntity> discovered = new ArrayList<>();
                if (hasAudioPermission) {
                    List<SongEntity> mediaStoreSongs = mediaStoreRepository.queryMediaStoreAudio(
                        minDurationSec,
                        cancelled,
                        (count, total, folder) -> scanProgress.postValue(
                            new ScanProgress(true, count, total, folder, "Scanning " + folder + " (" + count + ")")
                        )
                    );
                    discovered.addAll(mediaStoreSongs);
                }

                for (FolderEntity folder : existingFolders) {
                    if (cancelled.get()) break;
                    if (folder.isSafTree) {
                        List<SongEntity> safSongs = mediaStoreRepository.querySafTree(
                            Uri.parse(folder.uriOrPath),
                            minDurationSec,
                            cancelled,
                            (count, total, name) -> scanProgress.postValue(
                                new ScanProgress(true, discovered.size() + count, 0, name, "Scanning folder " + name)
                            )
                        );
                        discovered.addAll(safSongs);
                    }
                }

                if (cancelled.get()) {
                    scanProgress.postValue(new ScanProgress(false, 0, 0, "", "Scan cancelled"));
                    return;
                }

                applyIncrementalDiff(discovered, folderMap);
                scanProgress.postValue(new ScanProgress(false, discovered.size(), discovered.size(), "", "Scan complete"));
            } catch (Throwable t) {
                scanProgress.postValue(new ScanProgress(false, 0, 0, "", "Scan error: " + t.getMessage()));
            }
        });
    }

    public void rescanFolder(@NonNull FolderEntity folder, boolean hasAudioPermission) {
        startFullScan(hasAudioPermission);
    }

    public void cancelScan() {
        cancelled.set(true);
    }

    private void applyIncrementalDiff(@NonNull List<SongEntity> scannedSongs,
                                      @NonNull Map<String, FolderEntity> folderMap) {
        // Deduplicate by contentUri in case a SAF folder overlaps with MediaStore
        Map<String, SongEntity> scannedByUri = new LinkedHashMap<>();
        for (SongEntity s : scannedSongs) {
            FolderEntity folder = folderMap.get(s.folderId);
            if (folder == null) {
                folder = new FolderEntity();
                folder.folderId = s.folderId;
                folder.displayName = s.folderName;
                folder.uriOrPath = s.folderPath;
                folder.isSafTree = s.isSaf;
                folder.accessMode = FolderEntity.MODE_DISCOVERED;
                folderMap.put(s.folderId, folder);
            }
            folder.trackCount++;
            folder.lastScannedAt = System.currentTimeMillis();
            s.isExcluded = (folder.accessMode == FolderEntity.MODE_EXCLUDED);
            if (!scannedByUri.containsKey(s.contentUri)) {
                scannedByUri.put(s.contentUri, s);
            }
        }

        List<SongEntity> existingSongs = songDao.getAllSongsSync();
        Map<String, SongEntity> existingByUri = new HashMap<>(existingSongs.size());
        for (SongEntity e : existingSongs) {
            existingByUri.put(e.contentUri, e);
        }

        List<SongEntity> toUpsert = new ArrayList<>();
        Set<Long> survivingIds = new HashSet<>();

        for (SongEntity scanned : scannedByUri.values()) {
            SongEntity prev = existingByUri.get(scanned.contentUri);
            if (prev != null) {
                // Keep previous songId so playlists/favorites/lyrics remain intact
                scanned.songId = prev.songId;
                survivingIds.add(prev.songId);
                if (!prev.equals(scanned)) {
                    toUpsert.add(scanned);
                }
            } else {
                toUpsert.add(scanned);
            }
        }

        List<Long> toDelete = new ArrayList<>();
        for (SongEntity prev : existingSongs) {
            if (!scannedByUri.containsKey(prev.contentUri)) {
                toDelete.add(prev.songId);
            }
        }

        database.runInTransaction(() -> {
            if (!toDelete.isEmpty()) {
                // Batch deletes to stay well below SQLite 999 bind parameter limit
                for (int i = 0; i < toDelete.size(); i += 500) {
                    int end = Math.min(i + 500, toDelete.size());
                    songDao.deleteSongsByIds(toDelete.subList(i, end));
                }
            }
            if (!toUpsert.isEmpty()) {
                for (int i = 0; i < toUpsert.size(); i += 250) {
                    int end = Math.min(i + 250, toUpsert.size());
                    songDao.upsertSongs(toUpsert.subList(i, end));
                }
            }
            folderDao.upsertFolders(new ArrayList<>(folderMap.values()));
            repository.rebuildAlbumsAndArtistsSync();
        });
    }
}
