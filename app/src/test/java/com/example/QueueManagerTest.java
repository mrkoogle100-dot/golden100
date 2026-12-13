package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.data.database.entity.SongEntity;
import com.example.player.QueueManager;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class QueueManagerTest {

    private SongEntity makeSong(long id, String title) {
        SongEntity s = new SongEntity();
        s.songId = id;
        s.title = title;
        s.contentUri = "content://media/external/audio/media/" + id;
        return s;
    }

    @Test
    public void playNextAddToQueueMoveRemoveClearUpcomingAndHistory() {
        QueueManager qm = new QueueManager();
        SongEntity s1 = makeSong(1, "One");
        SongEntity s2 = makeSong(2, "Two");
        SongEntity s3 = makeSong(3, "Three");
        SongEntity s4 = makeSong(4, "Four");

        qm.setQueue(Arrays.asList(s1, s2, s3), 0, true);
        assertEquals(0, qm.getCurrentIndex());
        assertEquals(1, qm.getShuffleHistorySnapshot().size());

        // Play Next inserts right after current index 0
        int insertedAt = qm.playNext(s4);
        assertEquals(1, insertedAt);
        assertEquals(0, qm.getCurrentIndex());
        assertEquals(4L, qm.getQueueSnapshot().get(1).songId);

        // Move item 3 (s3) to index 1 while playing index 0 -> currentIndex stays 0
        assertTrue(qm.moveItem(3, 1));
        assertEquals(0, qm.getCurrentIndex());
        assertEquals(3L, qm.getQueueSnapshot().get(1).songId);

        // Advance to index 1 -> previousHistory records 1, shuffleHistory records 3
        qm.setCurrentIndex(1);
        assertEquals(1, qm.getPreviousHistorySnapshot().size());
        assertEquals(1L, (long) qm.getPreviousHistorySnapshot().get(0));
        assertEquals(2, qm.getShuffleHistorySnapshot().size());

        // Clear upcoming keeps index 0 and 1, removes 2 and 3
        qm.clearUpcoming();
        List<SongEntity> remaining = qm.getQueueSnapshot();
        assertEquals(2, remaining.size());
        assertNotNull(qm.getCurrentSong());
        assertEquals(3L, qm.getCurrentSong().songId);
    }
}
