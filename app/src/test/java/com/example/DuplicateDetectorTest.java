package com.example;

import static org.junit.Assert.assertEquals;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.example.data.database.entity.SongEntity;
import com.example.duplicate.DuplicateScanner;
import com.example.duplicate.HashCalculator;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {36})
public class DuplicateDetectorTest {

    private SongEntity song(long id, String uri, String title, String artist, long size, long dur) {
        SongEntity s = new SongEntity();
        s.songId = id;
        s.contentUri = uri;
        s.title = title;
        s.artist = artist;
        s.fileName = title + ".mp3";
        s.fileSize = size;
        s.durationMs = dur;
        return s;
    }

    @Test
    public void detectsExactSha256AndSimilarAndIgnoresSameUri() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        DuplicateScanner scanner = new DuplicateScanner(ctx);

        String h1 = HashCalculator.sha256(new ByteArrayInputStream("audio-bytes-A".getBytes(StandardCharsets.UTF_8)));
        String h2 = HashCalculator.sha256(new ByteArrayInputStream("audio-bytes-B".getBytes(StandardCharsets.UTF_8)));

        SongEntity a1 = song(1, "content://audio/1", "Golden Hour", "Aurum", 5000L, 180_000L);
        SongEntity a1DuplicateIndex = song(99, "content://audio/1", "Golden Hour", "Aurum", 5000L, 180_000L);
        SongEntity a2 = song(2, "content://audio/2", "Golden Hour (Copy)", "Aurum", 5000L, 180_000L);
        SongEntity b1 = song(3, "content://audio/3", "Midnight Dreams", "Aurora", 6200L, 210_000L);
        SongEntity b2 = song(4, "content://audio/4", "Midnight Dreams (Remastered)", "Aurora", 7400L, 210_500L);

        DuplicateScanner.ScanResult res = scanner.scanWithHasher(
            Arrays.asList(a1, a1DuplicateIndex, a2, b1, b2),
            new AtomicBoolean(false),
            s -> s.songId <= 2 ? h1 : h2
        );

        assertEquals(1, res.exactGroups.size());
        assertEquals(2, res.exactGroups.get(0).songs.size());
        assertEquals(1, res.similarGroups.size());
        assertEquals(2, res.similarGroups.get(0).songs.size());
    }
}
