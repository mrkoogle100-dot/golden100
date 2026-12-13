package com.example;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.sqlite.SQLiteDatabase;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.room.Room;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory;
import androidx.sqlite.db.SupportSQLiteOpenHelper;
import androidx.test.core.app.ApplicationProvider;

import com.example.data.database.AurumDatabase;
import com.example.data.database.entity.PlaybackStateEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.player.PlaybackStateManager;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {36})
public class AurumRobolectricTest {

    @Test
    public void verifyAppNameAndStrictOfflineManifestPermissions() throws Exception {
        Context ctx = ApplicationProvider.getApplicationContext();
        assertEquals("AnniePlayer", ctx.getString(R.string.app_name));

        PackageInfo info = ctx.getPackageManager().getPackageInfo(
            ctx.getPackageName(),
            PackageManager.GET_PERMISSIONS
        );
        boolean hasInternet = false;
        if (info.requestedPermissions != null) {
            for (String perm : info.requestedPermissions) {
                if (Manifest.permission.INTERNET.equals(perm)) {
                    hasInternet = true;
                }
            }
        }
        assertFalse("App must NEVER declare INTERNET permission", hasInternet);
    }

    @Test
    public void playbackStateRestorationValidatesUrisWithoutAutoPlay() {
        Context ctx = ApplicationProvider.getApplicationContext();
        AurumDatabase db = Room.inMemoryDatabaseBuilder(ctx, AurumDatabase.class)
            .allowMainThreadQueries()
            .addCallback(AurumDatabase.FTS_CALLBACK)
            .build();

        SongEntity s1 = new SongEntity();
        s1.songId = 10L;
        s1.title = "Valid Track";
        s1.contentUri = "content://audio/10";
        SongEntity s2 = new SongEntity();
        s2.songId = 20L;
        s2.title = "Missing Track";
        s2.contentUri = "content://audio/20";
        db.songDao().upsertSongs(Arrays.asList(s1, s2));

        PlaybackStateEntity state = new PlaybackStateEntity();
        state.id = 1;
        state.currentSongId = 10L;
        state.queueIdsCsv = "20,10";
        state.queueIndex = 1;
        state.positionMs = 42_000L;
        state.playbackSpeed = 1.25f;
        db.playbackStateDao().upsertPlaybackState(state);

        PlaybackStateManager manager = new PlaybackStateManager(db);
        PlaybackStateManager.RestoredSession restored = manager.restoreSessionSync(
            uri -> "content://audio/10".equals(uri),
            true,
            true
        );

        assertNotNull(restored);
        assertEquals(1, restored.songs.size());
        assertEquals(0, restored.queueIndex);
        assertEquals(42_000L, restored.positionMs);
        assertEquals(1.25f, restored.playbackSpeed, 0.001f);
        db.close();
    }

    @Test
    public void mainActivityLaunchesCleanlyWithSunnyGlassThemeAndHiddenPlayShuffle() {
        Context ctx = ApplicationProvider.getApplicationContext();
        org.robolectric.Shadows.shadowOf((android.app.Application) ctx)
            .setComponentNameAndServiceForBindService(
                new android.content.ComponentName(ctx, com.example.player.MusicPlaybackService.class),
                new android.os.Binder()
            );

        try (org.robolectric.android.controller.ActivityController<MainActivity> controller =
                 org.robolectric.Robolectric.buildActivity(MainActivity.class).setup()) {
            MainActivity activity = controller.get();
            assertNotNull(activity);
            assertFalse(activity.isFinishing());
            activity.getSupportFragmentManager().executePendingTransactions();

            assertNotNull(activity.findViewById(R.id.bottomNavDock));
            assertNotNull(activity.findViewById(R.id.bottomNav));
            assertNotNull(activity.findViewById(R.id.fragmentContainer));

            View playShuffleRow = activity.findViewById(R.id.playShuffleRow);
            assertNotNull(playShuffleRow);
            assertEquals(View.GONE, playShuffleRow.getVisibility());
            assertNotNull(activity.findViewById(R.id.homeTabLayout));

            UserSettingsEntity defaults = new UserSettingsEntity();
            assertEquals(UserSettingsEntity.THEME_SUNNY_GLASS, defaults.themeMode);
            assertTrue(defaults.fadeOnPlayPause);
            assertTrue(defaults.gaplessPlayback);
            assertTrue(defaults.pauseOnNoisy);
            assertTrue(defaults.autoScanOnLaunch);
        }
    }

    @Test
    public void migration1To2AddsPiMusicPlayerColumns() {
        Context ctx = ApplicationProvider.getApplicationContext();
        SupportSQLiteOpenHelper.Configuration config = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name(null)
            .callback(new SupportSQLiteOpenHelper.Callback(1) {
                @Override
                public void onCreate(@NonNull SupportSQLiteDatabase db) {
                    db.execSQL("CREATE TABLE user_settings (id INTEGER NOT NULL PRIMARY KEY, theme_mode INTEGER NOT NULL DEFAULT 0)");
                    db.execSQL("INSERT INTO user_settings (id, theme_mode) VALUES (1, 0)");
                }
                @Override
                public void onUpgrade(@NonNull SupportSQLiteDatabase db, int oldVersion, int newVersion) {}
            })
            .build();
        SupportSQLiteOpenHelper helper = new FrameworkSQLiteOpenHelperFactory().create(config);
        SupportSQLiteDatabase db = helper.getWritableDatabase();
        AurumDatabase.MIGRATION_1_2.migrate(db);
        try (android.database.Cursor c = db.query("SELECT circular_artwork, crossfade_sec, shake_to_skip, bass_boost_strength, virtualizer_strength FROM user_settings WHERE id = 1")) {
            assertTrue(c.moveToFirst());
            assertEquals(0, c.getInt(0));
            assertEquals(0, c.getInt(1));
            assertEquals(0, c.getInt(2));
            assertEquals(0, c.getInt(3));
            assertEquals(0, c.getInt(4));
        }
        helper.close();
    }
}
