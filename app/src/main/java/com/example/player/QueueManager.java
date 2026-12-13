package com.example.player;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.data.database.entity.SongEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Manages the active playback queue, upcoming ordering, shuffle history, and previous track history.
 */
public class QueueManager {

    private final List<SongEntity> queue = new ArrayList<>();
    private final List<Long> shuffleHistory = new ArrayList<>();
    private final List<Long> previousHistory = new ArrayList<>();
    private int currentIndex = -1;
    private boolean shuffleEnabled = false;
    private int repeatMode = 0; // Player.REPEAT_MODE_OFF

    public synchronized void setQueue(@NonNull List<SongEntity> songs, int startIndex, boolean shuffle) {
        queue.clear();
        queue.addAll(songs);
        shuffleEnabled = shuffle;
        shuffleHistory.clear();
        previousHistory.clear();
        if (queue.isEmpty()) {
            currentIndex = -1;
        } else {
            currentIndex = Math.max(0, Math.min(startIndex, queue.size() - 1));
            recordTrackPlayed(queue.get(currentIndex).songId);
        }
    }

    public synchronized void setCurrentIndex(int index) {
        if (index >= 0 && index < queue.size()) {
            if (currentIndex >= 0 && currentIndex < queue.size() && currentIndex != index) {
                previousHistory.add(queue.get(currentIndex).songId);
            }
            currentIndex = index;
            recordTrackPlayed(queue.get(index).songId);
        }
    }

    public synchronized int playNext(@NonNull SongEntity song) {
        if (queue.isEmpty()) {
            queue.add(song);
            currentIndex = 0;
            return 0;
        }
        int insertIndex = Math.min(queue.size(), Math.max(0, currentIndex + 1));
        queue.add(insertIndex, song);
        return insertIndex;
    }

    public synchronized int addToQueue(@NonNull SongEntity song) {
        queue.add(song);
        if (currentIndex == -1) {
            currentIndex = 0;
        }
        return queue.size() - 1;
    }

    public synchronized boolean moveItem(int fromIndex, int toIndex) {
        if (fromIndex < 0 || fromIndex >= queue.size() || toIndex < 0 || toIndex >= queue.size() || fromIndex == toIndex) {
            return false;
        }
        SongEntity moved = queue.remove(fromIndex);
        queue.add(toIndex, moved);
        if (currentIndex == fromIndex) {
            currentIndex = toIndex;
        } else if (fromIndex < currentIndex && toIndex >= currentIndex) {
            currentIndex--;
        } else if (fromIndex > currentIndex && toIndex <= currentIndex) {
            currentIndex++;
        }
        return true;
    }

    public synchronized boolean removeAt(int index) {
        if (index < 0 || index >= queue.size()) return false;
        queue.remove(index);
        if (queue.isEmpty()) {
            currentIndex = -1;
        } else if (index < currentIndex) {
            currentIndex--;
        } else if (index == currentIndex) {
            currentIndex = Math.min(currentIndex, queue.size() - 1);
        }
        return true;
    }

    public synchronized void clearUpcoming() {
        if (currentIndex < 0 || currentIndex >= queue.size() - 1) return;
        queue.subList(currentIndex + 1, queue.size()).clear();
    }

    public synchronized void recordTrackPlayed(long songId) {
        if (shuffleEnabled) {
            if (shuffleHistory.isEmpty() || shuffleHistory.get(shuffleHistory.size() - 1) != songId) {
                shuffleHistory.add(songId);
                if (shuffleHistory.size() > 200) {
                    shuffleHistory.remove(0);
                }
            }
        }
    }

    public synchronized void setShuffleEnabled(boolean enabled) {
        this.shuffleEnabled = enabled;
        if (enabled && currentIndex >= 0 && currentIndex < queue.size()) {
            recordTrackPlayed(queue.get(currentIndex).songId);
        }
    }

    public synchronized boolean isShuffleEnabled() {
        return shuffleEnabled;
    }

    public synchronized void setRepeatMode(int repeatMode) {
        this.repeatMode = repeatMode;
    }

    public synchronized int getRepeatMode() {
        return repeatMode;
    }

    public synchronized int getCurrentIndex() {
        return currentIndex;
    }

    @Nullable
    public synchronized SongEntity getCurrentSong() {
        if (currentIndex >= 0 && currentIndex < queue.size()) {
            return queue.get(currentIndex);
        }
        return null;
    }

    @NonNull
    public synchronized List<SongEntity> getQueueSnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(queue));
    }

    @NonNull
    public synchronized List<Long> getShuffleHistorySnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(shuffleHistory));
    }

    @NonNull
    public synchronized List<Long> getPreviousHistorySnapshot() {
        return Collections.unmodifiableList(new ArrayList<>(previousHistory));
    }

    @NonNull
    public synchronized String serializeQueueIdsCsv() {
        List<String> ids = new ArrayList<>(queue.size());
        for (SongEntity s : queue) {
            ids.add(String.valueOf(s.songId));
        }
        return String.join(",", ids);
    }

    @NonNull
    public synchronized String serializeShuffleHistoryCsv() {
        List<String> ids = new ArrayList<>(shuffleHistory.size());
        for (Long id : shuffleHistory) {
            ids.add(String.valueOf(id));
        }
        return String.join(",", ids);
    }

    public synchronized void restoreHistoryFromCsv(@NonNull String csv) {
        shuffleHistory.clear();
        if (csv == null || csv.trim().isEmpty()) return;
        for (String part : csv.split(",")) {
            try {
                shuffleHistory.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {}
        }
    }
}
