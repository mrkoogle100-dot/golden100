package com.example.player;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.PlaybackStateDao;
import com.example.data.database.dao.SongDao;
import com.example.data.database.entity.PlaybackStateEntity;
import com.example.data.database.entity.SongEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Persists and restores the last queue, track, position, repeat, shuffle, and speed in Room.
 */
public class PlaybackStateManager {

    public static class RestoredSession {
        public final List<SongEntity> songs;
        public final int queueIndex;
        public final long positionMs;
        public final int repeatMode;
        public final boolean shuffleEnabled;
        public final float playbackSpeed;
        public final String shuffleHistoryCsv;

        public RestoredSession(@NonNull List<SongEntity> songs, int queueIndex, long positionMs,
                               int repeatMode, boolean shuffleEnabled, float playbackSpeed,
                               @NonNull String shuffleHistoryCsv) {
            this.songs = songs;
            this.queueIndex = queueIndex;
            this.positionMs = positionMs;
            this.repeatMode = repeatMode;
            this.shuffleEnabled = shuffleEnabled;
            this.playbackSpeed = playbackSpeed;
            this.shuffleHistoryCsv = shuffleHistoryCsv;
        }
    }

    private final PlaybackStateDao stateDao;
    private final SongDao songDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public PlaybackStateManager(@NonNull AurumDatabase database) {
        this.stateDao = database.playbackStateDao();
        this.songDao = database.songDao();
    }

    public void saveStateAsync(@NonNull QueueManager queueManager, long positionMs, float speed) {
        SongEntity current = queueManager.getCurrentSong();
        PlaybackStateEntity entity = new PlaybackStateEntity();
        entity.id = 1;
        entity.currentSongId = current != null ? current.songId : -1L;
        entity.queueIndex = Math.max(0, queueManager.getCurrentIndex());
        entity.positionMs = Math.max(0L, positionMs);
        entity.repeatMode = queueManager.getRepeatMode();
        entity.shuffleEnabled = queueManager.isShuffleEnabled();
        entity.playbackSpeed = speed;
        entity.queueIdsCsv = queueManager.serializeQueueIdsCsv();
        entity.shuffleHistoryCsv = queueManager.serializeShuffleHistoryCsv();
        entity.updatedAt = System.currentTimeMillis();

        executor.execute(() -> stateDao.upsertPlaybackState(entity));
    }

    @Nullable
    public RestoredSession restoreSessionSync(@NonNull UriValidator validator, boolean resumePositionEnabled, boolean rememberSpeedEnabled) {
        PlaybackStateEntity saved = stateDao.getPlaybackStateSync();
        if (saved == null || saved.queueIdsCsv == null || saved.queueIdsCsv.trim().isEmpty()) {
            return null;
        }
        List<Long> requestedIds = new ArrayList<>();
        for (String s : saved.queueIdsCsv.split(",")) {
            try {
                requestedIds.add(Long.parseLong(s.trim()));
            } catch (NumberFormatException ignored) {}
        }
        if (requestedIds.isEmpty()) return null;

        List<SongEntity> dbSongs = new ArrayList<>();
        for (int i = 0; i < requestedIds.size(); i += 500) {
            int end = Math.min(i + 500, requestedIds.size());
            dbSongs.addAll(songDao.getSongsByIdsSync(requestedIds.subList(i, end)));
        }
        Map<Long, SongEntity> byId = new HashMap<>();
        for (SongEntity song : dbSongs) {
            byId.put(song.songId, song);
        }

        List<SongEntity> validSongs = new ArrayList<>();
        int adjustedIndex = 0;
        for (int i = 0; i < requestedIds.size(); i++) {
            SongEntity song = byId.get(requestedIds.get(i));
            if (song != null && !song.isExcluded && validator.isValid(song.contentUri)) {
                if (i == saved.queueIndex) {
                    adjustedIndex = validSongs.size();
                }
                validSongs.add(song);
            }
        }
        if (validSongs.isEmpty()) return null;
        if (adjustedIndex >= validSongs.size()) {
            adjustedIndex = 0;
        }
        long pos = resumePositionEnabled ? Math.max(0L, saved.positionMs) : 0L;
        float speed = rememberSpeedEnabled ? Math.max(0.5f, Math.min(2.0f, saved.playbackSpeed)) : 1.0f;
        return new RestoredSession(
            validSongs, adjustedIndex, pos, saved.repeatMode,
            saved.shuffleEnabled, speed, saved.shuffleHistoryCsv
        );
    }

    public interface UriValidator {
        boolean isValid(@NonNull String contentUri);
    }
}
