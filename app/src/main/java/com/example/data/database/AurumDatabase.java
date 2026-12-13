package com.example.data.database;

import android.content.Context;
import android.database.Cursor;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.data.database.dao.AlbumDao;
import com.example.data.database.dao.ArtistDao;
import com.example.data.database.dao.FavoriteDao;
import com.example.data.database.dao.FolderDao;
import com.example.data.database.dao.LyricsDao;
import com.example.data.database.dao.PlaybackStateDao;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.dao.SearchDao;
import com.example.data.database.dao.SongDao;
import com.example.data.database.dao.UserSettingsDao;
import com.example.data.database.entity.AlbumEntity;
import com.example.data.database.entity.ArtistEntity;
import com.example.data.database.entity.FavoriteEntity;
import com.example.data.database.entity.FolderEntity;
import com.example.data.database.entity.LyricsEntity;
import com.example.data.database.entity.PlaybackStateEntity;
import com.example.data.database.entity.PlaylistEntity;
import com.example.data.database.entity.PlaylistSongCrossRef;
import com.example.data.database.entity.SearchHistoryEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;

import java.util.Locale;

@Database(
    entities = {
        SongEntity.class,
        AlbumEntity.class,
        ArtistEntity.class,
        PlaylistEntity.class,
        PlaylistSongCrossRef.class,
        FavoriteEntity.class,
        FolderEntity.class,
        SearchHistoryEntity.class,
        LyricsEntity.class,
        PlaybackStateEntity.class,
        UserSettingsEntity.class
    },
    version = 2,
    exportSchema = false
)
public abstract class AurumDatabase extends RoomDatabase {

    private static volatile AurumDatabase instance;

    public abstract SongDao songDao();
    public abstract AlbumDao albumDao();
    public abstract ArtistDao artistDao();
    public abstract PlaylistDao playlistDao();
    public abstract FavoriteDao favoriteDao();
    public abstract FolderDao folderDao();
    public abstract SearchDao searchDao();
    public abstract LyricsDao lyricsDao();
    public abstract PlaybackStateDao playbackStateDao();
    public abstract UserSettingsDao userSettingsDao();

    public enum FtsMode {
        FTS5,
        FTS4,
        NONE
    }

    private static volatile FtsMode ftsMode = FtsMode.FTS5;

    @NonNull
    public static FtsMode getFtsMode() {
        return ftsMode;
    }

    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE user_settings ADD COLUMN circular_artwork INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN show_notification_artwork INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN crossfade_sec INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN fade_on_play_pause INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN gapless_playback INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN shake_to_skip INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN pause_on_noisy INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN default_playback_speed REAL NOT NULL DEFAULT 1.0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN auto_scan_on_launch INTEGER NOT NULL DEFAULT 1");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN keep_screen_on_lyrics INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN bass_boost_strength INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE user_settings ADD COLUMN virtualizer_strength INTEGER NOT NULL DEFAULT 0");
        }
    };

    public static AurumDatabase getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (AurumDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                            context.getApplicationContext(),
                            AurumDatabase.class,
                            "aurum_music.db"
                        )
                        .addMigrations(MIGRATION_1_2)
                        .fallbackToDestructiveMigrationOnDowngrade(true)
                        .addCallback(FTS_CALLBACK)
                        .build();
                }
            }
        }
        return instance;
    }

    public static final RoomDatabase.Callback FTS_CALLBACK = new RoomDatabase.Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            super.onCreate(db);
            ensureFtsTableAndTriggers(db);
        }

        @Override
        public void onOpen(@NonNull SupportSQLiteDatabase db) {
            super.onOpen(db);
            ensureFtsTableAndTriggers(db);
        }
    };

    public static void ensureFtsTableAndTriggers(@NonNull SupportSQLiteDatabase db) {
        java.util.Set<String> modules = getModuleList(db);
        boolean supportsFts5 = modules.contains("fts5") && hasSqliteFunction(db, "bm25");
        boolean supportsFts4 = modules.contains("fts4") || modules.isEmpty();

        FtsMode targetMode = supportsFts5
            ? FtsMode.FTS5
            : (supportsFts4 ? FtsMode.FTS4 : FtsMode.NONE);

        String existingSql = getExistingFtsTableSql(db);
        String existingLower = existingSql == null ? "" : existingSql.toLowerCase(Locale.ROOT);
        boolean existingIsFts5 = existingLower.contains("using fts5");
        boolean existingIsFts4 = existingLower.contains("using fts4");

        FtsMode detectedMode = FtsMode.NONE;
        boolean recreated = false;

        if (targetMode == FtsMode.FTS5) {
            if (existingIsFts5) {
                detectedMode = FtsMode.FTS5;
            } else {
                if (existingSql != null) {
                    db.execSQL("DROP TABLE IF EXISTS songs_fts");
                }
                try {
                    db.execSQL(
                        "CREATE VIRTUAL TABLE IF NOT EXISTS songs_fts USING fts5(" +
                            "title, artist, album, file_name, folder_name, " +
                            "tokenize='unicode61 remove_diacritics 2'" +
                        ")"
                    );
                    detectedMode = FtsMode.FTS5;
                    recreated = true;
                } catch (Exception fts5Unavailable) {
                    try {
                        db.execSQL("DROP TABLE IF EXISTS songs_fts");
                    } catch (Exception ignored) {
                    }
                    targetMode = supportsFts4 ? FtsMode.FTS4 : FtsMode.NONE;
                }
            }
        }

        if (detectedMode == FtsMode.NONE && targetMode == FtsMode.FTS4) {
            if (existingIsFts4) {
                detectedMode = FtsMode.FTS4;
            } else {
                if (existingSql != null) {
                    db.execSQL("DROP TABLE IF EXISTS songs_fts");
                }
                try {
                    db.execSQL(
                        "CREATE VIRTUAL TABLE IF NOT EXISTS songs_fts USING fts4(" +
                            "title, artist, album, file_name, folder_name, " +
                            "tokenize=unicode61" +
                        ")"
                    );
                    detectedMode = FtsMode.FTS4;
                    recreated = true;
                } catch (Exception fts4Unavailable) {
                    detectedMode = FtsMode.NONE;
                }
            }
        }

        if (targetMode == FtsMode.NONE && existingSql != null) {
            try {
                db.execSQL("DROP TABLE IF EXISTS songs_fts");
            } catch (Exception ignored) {
            }
        }

        ftsMode = detectedMode;

        db.execSQL("DROP TRIGGER IF EXISTS songs_ai");
        db.execSQL("DROP TRIGGER IF EXISTS songs_ad");
        db.execSQL("DROP TRIGGER IF EXISTS songs_au");

        if (detectedMode == FtsMode.NONE) {
            return;
        }

        if (recreated) {
            db.execSQL(
                "INSERT INTO songs_fts(rowid, title, artist, album, file_name, folder_name) " +
                    "SELECT song_id, title, artist, album, file_name, folder_name FROM songs"
            );
        }

        db.execSQL(
            "CREATE TRIGGER songs_ai AFTER INSERT ON songs BEGIN " +
                "DELETE FROM songs_fts WHERE rowid = new.song_id; " +
                "INSERT INTO songs_fts(rowid, title, artist, album, file_name, folder_name) " +
                "VALUES (new.song_id, new.title, new.artist, new.album, new.file_name, new.folder_name); " +
            "END"
        );
        db.execSQL(
            "CREATE TRIGGER songs_ad AFTER DELETE ON songs BEGIN " +
                "DELETE FROM songs_fts WHERE rowid = old.song_id; " +
            "END"
        );
        db.execSQL(
            "CREATE TRIGGER songs_au AFTER UPDATE ON songs BEGIN " +
                "DELETE FROM songs_fts WHERE rowid = old.song_id; " +
                "INSERT INTO songs_fts(rowid, title, artist, album, file_name, folder_name) " +
                "VALUES (new.song_id, new.title, new.artist, new.album, new.file_name, new.folder_name); " +
            "END"
        );
    }

    @NonNull
    private static java.util.Set<String> getModuleList(@NonNull SupportSQLiteDatabase db) {
        java.util.Set<String> modules = new java.util.HashSet<>();
        try (Cursor c = db.query("PRAGMA module_list")) {
            int nameIndex = c.getColumnIndex("name");
            if (nameIndex < 0) {
                nameIndex = 0;
            }
            while (c.moveToNext()) {
                String value = c.getString(nameIndex);
                if (value != null) {
                    modules.add(value.trim().toLowerCase(Locale.ROOT));
                }
            }
        } catch (Exception ignored) {
        }
        return modules;
    }

    private static boolean hasSqliteFunction(@NonNull SupportSQLiteDatabase db, @NonNull String functionName) {
        if (!isSqliteVersionAtLeast(db, 3, 30)) {
            return true;
        }
        try (Cursor c = db.query("PRAGMA function_list")) {
            int nameIndex = c.getColumnIndex("name");
            if (nameIndex < 0) {
                nameIndex = 0;
            }
            while (c.moveToNext()) {
                String name = c.getString(nameIndex);
                if (name != null && name.equalsIgnoreCase(functionName)) {
                    return true;
                }
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isSqliteVersionAtLeast(@NonNull SupportSQLiteDatabase db, int minMajor, int minMinor) {
        try (Cursor c = db.query("SELECT sqlite_version()")) {
            if (c.moveToFirst()) {
                String version = c.getString(0);
                if (version != null) {
                    String[] parts = version.trim().split("\\.");
                    int major = parts.length > 0 ? Integer.parseInt(parts[0]) : 0;
                    int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
                    return major > minMajor || (major == minMajor && minor >= minMinor);
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    @Nullable
    private static String getExistingFtsTableSql(@NonNull SupportSQLiteDatabase db) {
        try (Cursor c = db.query(
            "SELECT sql FROM sqlite_master WHERE type = 'table' AND name = 'songs_fts' LIMIT 1"
        )) {
            if (c.moveToFirst()) {
                return c.getString(0);
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
