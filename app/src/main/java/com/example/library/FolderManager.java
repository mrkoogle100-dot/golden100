package com.example.library;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.documentfile.provider.DocumentFile;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.FolderDao;
import com.example.data.database.dao.SongDao;
import com.example.data.database.entity.FolderEntity;
import com.example.data.repository.MusicRepository;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages included, excluded, and SAF user-selected folders.
 */
public class FolderManager {

    private final Context appContext;
    private final AurumDatabase database;
    private final FolderDao folderDao;
    private final SongDao songDao;
    private final MusicRepository repository;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FolderManager(@NonNull Context context, @NonNull AurumDatabase database, @NonNull MusicRepository repository) {
        this.appContext = context.getApplicationContext();
        this.database = database;
        this.folderDao = database.folderDao();
        this.songDao = database.songDao();
        this.repository = repository;
    }

    public void addSafFolder(@NonNull Uri treeUri, @NonNull Runnable onAdded) {
        try {
            int flags = Intent.FLAG_GRANT_READ_URI_PERMISSION;
            appContext.getContentResolver().takePersistableUriPermission(treeUri, flags);
        } catch (Throwable ignored) {}

        executor.execute(() -> {
            DocumentFile root = DocumentFile.fromTreeUri(appContext, treeUri);
            String name = (root != null && root.getName() != null) ? root.getName() : "Selected Folder";
            FolderEntity folder = new FolderEntity();
            folder.folderId = "saf:" + treeUri.toString();
            folder.displayName = name;
            folder.uriOrPath = treeUri.toString();
            folder.isSafTree = true;
            folder.accessMode = FolderEntity.MODE_INCLUDED;
            folder.lastScannedAt = System.currentTimeMillis();
            folderDao.upsertFolder(folder);
            onAdded.run();
        });
    }

    public void removeSafFolder(@NonNull FolderEntity folder, @NonNull Runnable onComplete) {
        executor.execute(() -> {
            if (folder.isSafTree) {
                try {
                    appContext.getContentResolver().releasePersistableUriPermission(
                        Uri.parse(folder.uriOrPath), Intent.FLAG_GRANT_READ_URI_PERMISSION
                    );
                } catch (Throwable ignored) {}
            }
            database.runInTransaction(() -> {
                songDao.deleteSongsByFolderId(folder.folderId);
                folderDao.deleteFolder(folder.folderId);
                repository.rebuildAlbumsAndArtistsSync();
            });
            onComplete.run();
        });
    }

    public void setFolderExcluded(@NonNull String folderId, boolean excluded) {
        executor.execute(() -> database.runInTransaction(() -> {
            FolderEntity folder = folderDao.getFolderByIdSync(folderId);
            if (folder != null) {
                folder.accessMode = excluded ? FolderEntity.MODE_EXCLUDED : FolderEntity.MODE_INCLUDED;
                folderDao.upsertFolder(folder);
            }
            songDao.updateExcludedForFolder(folderId, excluded);
            repository.rebuildAlbumsAndArtistsSync();
        }));
    }
}
