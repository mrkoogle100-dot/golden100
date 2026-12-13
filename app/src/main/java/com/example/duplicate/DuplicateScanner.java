package com.example.duplicate;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;

import com.example.data.database.entity.SongEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Detects exact local duplicates (identical file size + SHA-256 hash) and
 * possible duplicates (normalized title + artist + close duration).
 * Never automatically deletes files.
 */
public class DuplicateScanner {

    public static class DuplicateGroup {
        public final boolean exactMatch;
        @NonNull
        public final String groupLabel;
        @NonNull
        public final List<SongEntity> songs;

        public DuplicateGroup(boolean exactMatch, @NonNull String groupLabel, @NonNull List<SongEntity> songs) {
            this.exactMatch = exactMatch;
            this.groupLabel = groupLabel;
            this.songs = songs;
        }
    }

    public static class ScanResult {
        @NonNull
        public final List<DuplicateGroup> exactGroups;
        @NonNull
        public final List<DuplicateGroup> similarGroups;

        public ScanResult(@NonNull List<DuplicateGroup> exactGroups,
                          @NonNull List<DuplicateGroup> similarGroups) {
            this.exactGroups = exactGroups;
            this.similarGroups = similarGroups;
        }
    }

    private final Context appContext;

    public DuplicateScanner(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    @NonNull
    public ScanResult scan(@NonNull List<SongEntity> allSongs, @NonNull AtomicBoolean cancelled) {
        ContentResolver resolver = appContext.getContentResolver();
        return scanWithHasher(allSongs, cancelled, song -> HashCalculator.sha256(resolver, Uri.parse(song.contentUri)));
    }

    public interface SongHasher {
        String hash(@NonNull SongEntity song);
    }

    @NonNull
    public ScanResult scanWithHasher(@NonNull List<SongEntity> allSongs,
                                     @NonNull AtomicBoolean cancelled,
                                     @NonNull SongHasher hasher) {
        // Deduplicate identical URIs so duplicate indexing of the same underlying file is ignored
        Map<String, SongEntity> uniqueByUri = new LinkedHashMap<>();
        for (SongEntity song : allSongs) {
            if (!uniqueByUri.containsKey(song.contentUri)) {
                uniqueByUri.put(song.contentUri, song);
            }
        }
        List<SongEntity> uniqueSongs = new ArrayList<>(uniqueByUri.values());

        // 1. Group by file size
        Map<Long, List<SongEntity>> bySize = new LinkedHashMap<>();
        for (SongEntity song : uniqueSongs) {
            if (song.fileSize <= 0) continue;
            bySize.computeIfAbsent(song.fileSize, k -> new ArrayList<>()).add(song);
        }

        List<DuplicateGroup> exactGroups = new ArrayList<>();
        java.util.Set<Long> exactSongIds = new java.util.HashSet<>();

        for (Map.Entry<Long, List<SongEntity>> entry : bySize.entrySet()) {
            if (cancelled.get()) break;
            List<SongEntity> candidates = entry.getValue();
            if (candidates.size() < 2) continue;

            Map<String, List<SongEntity>> byHash = new LinkedHashMap<>();
            for (SongEntity candidate : candidates) {
                if (cancelled.get()) break;
                String hash = hasher.hash(candidate);
                if (hash != null && !hash.isEmpty()) {
                    byHash.computeIfAbsent(hash, k -> new ArrayList<>()).add(candidate);
                }
            }
            for (Map.Entry<String, List<SongEntity>> hashEntry : byHash.entrySet()) {
                List<SongEntity> groupSongs = hashEntry.getValue();
                if (groupSongs.size() > 1) {
                    exactGroups.add(new DuplicateGroup(
                        true,
                        "Exact match • " + groupSongs.get(0).title,
                        groupSongs
                    ));
                    for (SongEntity s : groupSongs) {
                        exactSongIds.add(s.songId);
                    }
                }
            }
        }

        // 2. Similar tracks by normalized title + artist + rounded duration (2s bucket)
        Map<String, List<SongEntity>> byMeta = new LinkedHashMap<>();
        for (SongEntity song : uniqueSongs) {
            if (cancelled.get()) break;
            if (exactSongIds.contains(song.songId)) continue;
            String normTitle = normalize(song.title);
            String normArtist = normalize(song.artist);
            long durationBucket = Math.round(song.durationMs / 2000.0);
            String key = normTitle + "|" + normArtist + "|" + durationBucket;
            byMeta.computeIfAbsent(key, k -> new ArrayList<>()).add(song);
        }

        List<DuplicateGroup> similarGroups = new ArrayList<>();
        for (List<SongEntity> groupSongs : byMeta.values()) {
            if (groupSongs.size() > 1) {
                similarGroups.add(new DuplicateGroup(
                    false,
                    "Possible duplicate • " + groupSongs.get(0).title,
                    groupSongs
                ));
            }
        }

        return new ScanResult(
            Collections.unmodifiableList(exactGroups),
            Collections.unmodifiableList(similarGroups)
        );
    }

    @NonNull
    public static String normalize(@NonNull String raw) {
        return raw.toLowerCase(Locale.ROOT)
            .replaceAll("\\(.*?\\)|\\[.*?\\]", "")
            .replaceAll("[^a-z0-9\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
    }
}
