package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.example.data.database.AurumDatabase;
import com.example.data.database.entity.FavoriteEntity;
import com.example.data.database.entity.PlaylistEntity;
import com.example.data.database.entity.SongEntity;
import com.example.search.FtsQueryBuilder;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {36})
public class AurumDatabaseFtsTest {

    private AurumDatabase db;

    @Before
    public void setup() {
        Context ctx = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(ctx, AurumDatabase.class)
            .allowMainThreadQueries()
            .addCallback(AurumDatabase.FTS_CALLBACK)
            .build();
    }

    @After
    public void teardown() {
        db.close();
    }

    @Test
    public void indexTenThousandTracks_andVerifyFts5SearchPerformanceAndSpecialCharacters() {
        List<SongEntity> batch = new ArrayList<>(10_000);
        for (int i = 1; i <= 10_000; i++) {
            SongEntity s = new SongEntity();
            s.songId = i;
            if (i == 5432) {
                s.title = "Don't Stop \"Golden\" Hour";
                s.artist = "Aurum Symphony";
                s.album = "O'Connor Suites";
            } else if (i == 7777) {
                s.title = "Aurum";
                s.artist = "The Orchestra";
                s.album = "Gold";
            } else {
                s.title = "Local Track Number " + i;
                s.artist = "Artist " + (i % 100);
                s.album = "Album " + (i % 250);
            }
            s.fileName = "track_" + i + ".mp3";
            s.folderId = (i % 2 == 0) ? "ms:Music/Rock/" : "ms:Music/Jazz/";
            s.folderName = (i % 2 == 0) ? "Rock" : "Jazz";
            s.folderPath = "Music/" + s.folderName + "/";
            s.contentUri = "content://media/external/audio/media/" + i;
            s.fileSize = 3_000_000L + i;
            s.durationMs = 180_000L;
            batch.add(s);
        }

        db.runInTransaction(() -> {
            for (int i = 0; i < batch.size(); i += 500) {
                db.songDao().upsertSongs(batch.subList(i, Math.min(i + 500, batch.size())));
            }
        });

        assertEquals(10_000, db.songDao().getActiveSongCountSync());

        long startMs = System.currentTimeMillis();
        List<SongEntity> exactRanked = db.searchDao().searchSongs(
            FtsQueryBuilder.buildSongFtsQuery("Aurum", 20, 0)
        );
        long elapsedMs = System.currentTimeMillis() - startMs;

        assertFalse(exactRanked.isEmpty());
        assertEquals("Aurum", exactRanked.get(0).title);
        assertTrue("FTS5 search on 10k tracks took " + elapsedMs + "ms", elapsedMs < 1000L);

        // Special characters: apostrophe & quotation marks
        List<SongEntity> special = db.searchDao().searchSongs(
            FtsQueryBuilder.buildSongFtsQuery("Don't \"Golden\"", 20, 0)
        );
        assertEquals(1, special.size());
        assertEquals(5432L, special.get(0).songId);

        // Folder exclusion hides folder songs without deleting playlists/favorites
        long playlistId = db.playlistDao().insertPlaylist(new PlaylistEntity("Gold Mix", 1L, 1L));
        db.playlistDao().addSongToPlaylist(playlistId, 7777L);
        db.favoriteDao().addFavorite(new FavoriteEntity(7777L, 1L));

        db.songDao().updateExcludedForFolder("ms:Music/Jazz/", true);
        assertEquals(5_000, db.songDao().getActiveSongCountSync());

        // Re-including restores playlists and favorites intact
        db.songDao().updateExcludedForFolder("ms:Music/Jazz/", false);
        assertEquals(1, db.playlistDao().getPlaylistSongsSync(playlistId).size());
        assertEquals(1, db.favoriteDao().countFavoriteSync(7777L));
    }

    @Test
    public void ensureFtsTableAndTriggers_reconcilesLegacyFts4WithoutBm25Error() {
        SongEntity s = new SongEntity();
        s.songId = 9001L;
        s.title = "Sunny Sunset";
        s.artist = "Annie Artist";
        s.album = "Glass Sky";
        s.fileName = "sunny_sunset.mp3";
        s.folderId = "ms:Music/";
        s.folderName = "Music";
        s.folderPath = "Music/";
        s.contentUri = "content://media/external/audio/media/9001";
        s.fileSize = 1_234_567L;
        s.durationMs = 200_000L;
        db.songDao().upsertSong(s);

        androidx.sqlite.db.SupportSQLiteDatabase rawDb = db.getOpenHelper().getWritableDatabase();
        rawDb.execSQL("DROP TABLE IF EXISTS songs_fts");
        rawDb.execSQL(
            "CREATE VIRTUAL TABLE songs_fts USING fts4(" +
                "title, artist, album, file_name, folder_name, tokenize=unicode61)"
        );

        AurumDatabase.ensureFtsTableAndTriggers(rawDb);

        List<SongEntity> found = db.searchDao().searchSongs(
            FtsQueryBuilder.buildSongFtsQuery("Sunny", 10, 0)
        );
        assertEquals(1, found.size());
        assertEquals(9001L, found.get(0).songId);
        assertFalse(AurumDatabase.getFtsMode() == AurumDatabase.FtsMode.NONE);
    }
}
