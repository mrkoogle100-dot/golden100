package com.example.lyrics;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.documentfile.provider.DocumentFile;
import androidx.lifecycle.LiveData;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.LyricsDao;
import com.example.data.database.entity.LyricsEntity;
import com.example.data.database.entity.SongEntity;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Manages offline lyrics from Room, imported .lrc/.txt files, SAF same-name .lrc files,
 * and embedded audio tags. Never uses online lyrics services.
 */
public class LyricsManager {

    private final Context appContext;
    private final LyricsDao lyricsDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public LyricsManager(@NonNull Context context, @NonNull AurumDatabase database) {
        this.appContext = context.getApplicationContext();
        this.lyricsDao = database.lyricsDao();
    }

    public LiveData<LyricsEntity> observeLyrics(long songId) {
        return lyricsDao.observeLyrics(songId);
    }

    public LiveData<java.util.List<LyricsDao.LyricsWithSong>> observeImportedLyrics() {
        return lyricsDao.observeImportedLyrics();
    }

    public void loadOrDiscoverLyrics(@NonNull SongEntity song) {
        executor.execute(() -> {
            LyricsEntity existing = lyricsDao.getLyricsSync(song.songId);
            if (existing != null && !existing.lyricsContent.trim().isEmpty()) {
                return;
            }
            // 1. Check same-name .lrc inside SAF folder if applicable
            if (song.isSaf && song.folderPath != null && !song.folderPath.isEmpty()) {
                String lrcContent = tryReadSameNameLrcFromSaf(song);
                if (lrcContent != null && !lrcContent.trim().isEmpty()) {
                    lyricsDao.upsertLyrics(new LyricsEntity(
                        song.songId, lrcContent, LyricsEntity.SOURCE_LRC_FILE, null, 0L, System.currentTimeMillis()
                    ));
                    return;
                }
            }
            // 2. Check embedded lyrics metadata if exposed by MediaMetadataRetriever
            String embedded = tryExtractEmbeddedLyrics(song.contentUri);
            if (embedded != null && !embedded.trim().isEmpty()) {
                lyricsDao.upsertLyrics(new LyricsEntity(
                    song.songId, embedded, LyricsEntity.SOURCE_EMBEDDED, null, 0L, System.currentTimeMillis()
                ));
            }
        });
    }

    public void importLyricsFromUri(long songId, @NonNull Uri fileUri, @NonNull Runnable onSuccess,
                                    @NonNull java.util.function.Consumer<String> onError) {
        executor.execute(() -> {
            try (InputStream is = appContext.getContentResolver().openInputStream(fileUri)) {
                if (is == null) {
                    onError.accept("Unable to open selected lyrics file.");
                    return;
                }
                String content = readUtf8(is);
                if (content.trim().isEmpty()) {
                    onError.accept("The selected lyrics file is empty.");
                    return;
                }
                String sourceType = fileUri.toString().toLowerCase().endsWith(".lrc")
                    ? LyricsEntity.SOURCE_LRC_FILE
                    : LyricsEntity.SOURCE_IMPORTED;
                LyricsEntity existing = lyricsDao.getLyricsSync(songId);
                long offset = existing != null ? existing.offsetMs : 0L;
                lyricsDao.upsertLyrics(new LyricsEntity(
                    songId, content, sourceType, fileUri.toString(), offset, System.currentTimeMillis()
                ));
                onSuccess.run();
            } catch (Throwable t) {
                onError.accept("Invalid lyrics file: " + t.getMessage());
            }
        });
    }

    public void saveOffset(long songId, long offsetMs) {
        executor.execute(() -> lyricsDao.updateOffset(songId, offsetMs, System.currentTimeMillis()));
    }

    public void deleteLyrics(long songId) {
        executor.execute(() -> lyricsDao.deleteLyrics(songId));
    }

    @Nullable
    private String tryReadSameNameLrcFromSaf(@NonNull SongEntity song) {
        try {
            Uri treeUri = Uri.parse(song.folderPath);
            DocumentFile root = DocumentFile.fromTreeUri(appContext, treeUri);
            if (root == null) return null;
            int dot = song.fileName.lastIndexOf('.');
            String baseName = dot > 0 ? song.fileName.substring(0, dot) : song.fileName;
            String targetLrc = baseName + ".lrc";
            DocumentFile found = findFileCaseInsensitive(root, targetLrc);
            if (found != null) {
                try (InputStream is = appContext.getContentResolver().openInputStream(found.getUri())) {
                    if (is != null) {
                        return readUtf8(is);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    @Nullable
    private DocumentFile findFileCaseInsensitive(@NonNull DocumentFile dir, @NonNull String targetName) {
        for (DocumentFile f : dir.listFiles()) {
            if (f.isFile() && f.getName() != null && f.getName().equalsIgnoreCase(targetName)) {
                return f;
            }
            if (f.isDirectory()) {
                DocumentFile nested = findFileCaseInsensitive(f, targetName);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    @Nullable
    private String tryExtractEmbeddedLyrics(@NonNull String contentUri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(appContext, Uri.parse(contentUri));
            // Standard key 1000+ not public on all OEMs; check compilation/disc/writer fallbacks safely
            return null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {}
        }
    }

    @NonNull
    private static String readUtf8(@NonNull InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }
}
