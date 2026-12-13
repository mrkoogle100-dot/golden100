package com.example.library;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.documentfile.provider.DocumentFile;

import com.example.data.database.entity.SongEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Discovers local audio files via Android MediaStore and user-granted SAF folder trees.
 * Strictly offline and scoped-storage compliant.
 */
public class MediaStoreRepository {

    public interface ScanProgressCallback {
        void onProgress(int scannedCount, int totalEstimate, @NonNull String currentFolder);
    }

    private final Context appContext;

    public MediaStoreRepository(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    @NonNull
    public List<SongEntity> queryMediaStoreAudio(int minDurationSec,
                                                 @NonNull AtomicBoolean cancelled,
                                                 @Nullable ScanProgressCallback callback) {
        List<SongEntity> results = new ArrayList<>();
        ContentResolver resolver = appContext.getContentResolver();

        List<String> cols = new ArrayList<>();
        cols.add(MediaStore.Audio.Media._ID);
        cols.add(MediaStore.Audio.Media.TITLE);
        cols.add(MediaStore.Audio.Media.ARTIST);
        cols.add(MediaStore.Audio.Media.ALBUM);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            cols.add(MediaStore.Audio.Media.ALBUM_ARTIST);
        }
        cols.add(MediaStore.Audio.Media.DURATION);
        cols.add(MediaStore.Audio.Media.DISPLAY_NAME);
        cols.add(MediaStore.Audio.Media.SIZE);
        cols.add(MediaStore.Audio.Media.DATE_ADDED);
        cols.add(MediaStore.Audio.Media.DATE_MODIFIED);
        cols.add(MediaStore.Audio.Media.MIME_TYPE);
        cols.add(MediaStore.Audio.Media.TRACK);
        cols.add(MediaStore.Audio.Media.ALBUM_ID);
        cols.add(MediaStore.Audio.Media.IS_MUSIC);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cols.add(MediaStore.Audio.Media.RELATIVE_PATH);
        } else {
            cols.add(MediaStore.Audio.Media.DATA);
        }

        String[] projection = cols.toArray(new String[0]);
        long minDurationMs = Math.max(0L, minDurationSec * 1000L);
        String selection = MediaStore.Audio.Media.SIZE + " > 0 AND " +
            MediaStore.Audio.Media.DURATION + " >= ?";
        String[] selectionArgs = new String[]{String.valueOf(minDurationMs)};

        Uri collection = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            ? MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;

        try (Cursor cursor = resolver.query(collection, projection, selection, selectionArgs,
            MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            if (cursor == null) {
                return results;
            }
            int total = cursor.getCount();
            int idxId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID);
            int idxTitle = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int idxArtist = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST);
            int idxAlbum = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
            int idxAlbumArtist = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST) : -1;
            int idxDuration = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION);
            int idxDisplayName = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME);
            int idxSize = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE);
            int idxAdded = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED);
            int idxModified = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED);
            int idxMime = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE);
            int idxTrack = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK);
            int idxAlbumId = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID);
            int idxRelPath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ? cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                : cursor.getColumnIndex(MediaStore.Audio.Media.DATA);

            int count = 0;
            while (cursor.moveToNext()) {
                if (cancelled.get()) break;
                long id = cursor.getLong(idxId);
                String displayName = safeString(cursor.getString(idxDisplayName), "audio_" + id);
                String title = sanitizeTitle(cursor.getString(idxTitle), displayName);
                String artist = sanitizeMeta(cursor.getString(idxArtist), "Unknown Artist");
                String album = sanitizeMeta(cursor.getString(idxAlbum), "Unknown Album");
                String albumArtist = idxAlbumArtist >= 0 ? cursor.getString(idxAlbumArtist) : null;
                long durationMs = cursor.getLong(idxDuration);
                long size = cursor.getLong(idxSize);
                long dateAdded = cursor.getLong(idxAdded);
                long dateModified = cursor.getLong(idxModified);
                String mime = safeString(cursor.getString(idxMime), "audio/*");
                int track = cursor.getInt(idxTrack);
                long albumId = cursor.getLong(idxAlbumId);

                String rawPath = idxRelPath >= 0 ? cursor.getString(idxRelPath) : null;
                String folderPath = extractFolderPath(rawPath);
                String folderName = extractFolderName(folderPath);
                String folderId = "ms:" + folderPath;

                Uri contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);

                SongEntity entity = new SongEntity();
                entity.songId = id;
                entity.title = title;
                entity.artist = artist;
                entity.album = album;
                entity.albumArtist = albumArtist;
                entity.durationMs = durationMs;
                entity.fileName = displayName;
                entity.fileSize = size;
                entity.dateAddedSec = dateAdded;
                entity.dateModifiedSec = dateModified;
                entity.mimeType = mime;
                entity.trackNumber = track;
                entity.albumId = albumId;
                entity.contentUri = contentUri.toString();
                entity.folderId = folderId;
                entity.folderName = folderName;
                entity.folderPath = folderPath;
                entity.isSaf = false;
                entity.isExcluded = false;

                results.add(entity);
                count++;
                if (callback != null && (count % 25 == 0 || count == total)) {
                    callback.onProgress(count, total, folderName);
                }
            }
        } catch (SecurityException ignored) {
            // Permission denied or revoked — handled gracefully by caller
        } catch (Throwable ignored) {
            // Unexpected MediaStore failure should never crash the app
        }
        return results;
    }

    @NonNull
    public List<SongEntity> querySafTree(@NonNull Uri treeUri,
                                         int minDurationSec,
                                         @NonNull AtomicBoolean cancelled,
                                         @Nullable ScanProgressCallback callback) {
        List<SongEntity> results = new ArrayList<>();
        DocumentFile root = DocumentFile.fromTreeUri(appContext, treeUri);
        if (root == null || !root.exists() || !root.canRead()) {
            return results;
        }
        String folderId = "saf:" + treeUri.toString();
        String folderName = safeString(root.getName(), "Selected Folder");
        long minDurationMs = Math.max(0L, minDurationSec * 1000L);
        traverseSafDirectory(root, folderId, folderName, treeUri.toString(), minDurationMs, cancelled, results, callback);
        return results;
    }

    private void traverseSafDirectory(@NonNull DocumentFile dir,
                                      @NonNull String folderId,
                                      @NonNull String folderName,
                                      @NonNull String folderPath,
                                      long minDurationMs,
                                      @NonNull AtomicBoolean cancelled,
                                      @NonNull List<SongEntity> out,
                                      @Nullable ScanProgressCallback callback) {
        if (cancelled.get()) return;
        DocumentFile[] children;
        try {
            children = dir.listFiles();
        } catch (Throwable t) {
            return;
        }
        for (DocumentFile file : children) {
            if (cancelled.get()) return;
            if (file.isDirectory()) {
                traverseSafDirectory(file, folderId, folderName, folderPath, minDurationMs, cancelled, out, callback);
            } else if (file.isFile() && isAudioFile(file)) {
                SongEntity song = extractSafSongMetadata(file, folderId, folderName, folderPath);
                if (song != null && song.durationMs >= minDurationMs) {
                    out.add(song);
                    if (callback != null && out.size() % 10 == 0) {
                        callback.onProgress(out.size(), 0, folderName);
                    }
                }
            }
        }
    }

    @Nullable
    private SongEntity extractSafSongMetadata(@NonNull DocumentFile file,
                                              @NonNull String folderId,
                                              @NonNull String folderName,
                                              @NonNull String folderPath) {
        Uri uri = file.getUri();
        String displayName = safeString(file.getName(), "Audio Track");
        String title = stripExtension(displayName);
        String artist = "Unknown Artist";
        String album = "Unknown Album";
        String albumArtist = null;
        long durationMs = 0L;
        int trackNum = 0;

        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(appContext, uri);
            String mTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            String mArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            String mAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM);
            String mAlbumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST);
            String mDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            String mTrack = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER);

            title = sanitizeTitle(mTitle, displayName);
            artist = sanitizeMeta(mArtist, "Unknown Artist");
            album = sanitizeMeta(mAlbum, "Unknown Album");
            albumArtist = mAlbumArtist;
            if (mDuration != null) {
                durationMs = Long.parseLong(mDuration.trim());
            }
            if (mTrack != null && !mTrack.trim().isEmpty()) {
                String firstPart = mTrack.split("/")[0].trim();
                trackNum = Integer.parseInt(firstPart);
            }
        } catch (Throwable ignored) {
            // Corrupt metadata should not skip valid playable files or crash
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {}
        }

        // Stable negative ID space for SAF documents so they never collide with MediaStore positive IDs
        long stableId = -Math.abs((long) uri.toString().hashCode() * 31L + file.length());
        if (stableId == 0L) stableId = -1L;

        SongEntity entity = new SongEntity();
        entity.songId = stableId;
        entity.title = title;
        entity.artist = artist;
        entity.album = album;
        entity.albumArtist = albumArtist;
        entity.durationMs = durationMs;
        entity.fileName = displayName;
        entity.fileSize = file.length();
        entity.dateAddedSec = file.lastModified() / 1000L;
        entity.dateModifiedSec = file.lastModified() / 1000L;
        entity.mimeType = safeString(file.getType(), "audio/*");
        entity.trackNumber = trackNum;
        entity.albumId = -Math.abs((album + "|" + artist).hashCode());
        entity.contentUri = uri.toString();
        entity.folderId = folderId;
        entity.folderName = folderName;
        entity.folderPath = folderPath;
        entity.isSaf = true;
        entity.isExcluded = false;
        return entity;
    }

    private static boolean isAudioFile(@NonNull DocumentFile file) {
        String type = file.getType();
        if (type != null && type.startsWith("audio/")) {
            return true;
        }
        String name = file.getName();
        if (name == null) return false;
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".mp3") || lower.endsWith(".flac") || lower.endsWith(".m4a")
            || lower.endsWith(".aac") || lower.endsWith(".ogg") || lower.endsWith(".opus")
            || lower.endsWith(".wav") || lower.endsWith(".alac") || lower.endsWith(".wma");
    }

    @NonNull
    private static String extractFolderPath(@Nullable String rawPath) {
        if (rawPath == null || rawPath.trim().isEmpty()) {
            return "Music/";
        }
        String normalized = rawPath.replace('\\', '/');
        if (normalized.endsWith("/")) {
            return normalized;
        }
        int lastSlash = normalized.lastIndexOf('/');
        if (lastSlash > 0) {
            return normalized.substring(0, lastSlash + 1);
        }
        return normalized;
    }

    @NonNull
    private static String extractFolderName(@NonNull String folderPath) {
        String trimmed = folderPath.endsWith("/") ? folderPath.substring(0, folderPath.length() - 1) : folderPath;
        int idx = trimmed.lastIndexOf('/');
        if (idx >= 0 && idx < trimmed.length() - 1) {
            return trimmed.substring(idx + 1);
        }
        return trimmed.isEmpty() ? "Internal Storage" : trimmed;
    }

    @NonNull
    private static String sanitizeTitle(@Nullable String title, @NonNull String fileName) {
        if (title == null || title.trim().isEmpty() || "<unknown>".equalsIgnoreCase(title.trim())) {
            return stripExtension(fileName);
        }
        return title.trim();
    }

    @NonNull
    private static String sanitizeMeta(@Nullable String value, @NonNull String fallback) {
        if (value == null || value.trim().isEmpty() || "<unknown>".equalsIgnoreCase(value.trim())) {
            return fallback;
        }
        return value.trim();
    }

    @NonNull
    private static String stripExtension(@NonNull String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    @NonNull
    private static String safeString(@Nullable String s, @NonNull String fallback) {
        return (s == null || s.trim().isEmpty()) ? fallback : s.trim();
    }
}
