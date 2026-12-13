package com.example.search;

import androidx.annotation.NonNull;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.AurumDatabase;
import com.example.data.database.entity.UserSettingsEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Safely constructs parameterized SQLite FTS5 (with FTS4/LIKE fallback) queries and library sorting queries.
 * Never concatenates raw user input into SQL statements.
 */
public final class FtsQueryBuilder {

    private FtsQueryBuilder() {}

    @NonNull
    public static String buildFtsMatchExpression(@NonNull String rawInput) {
        return buildFtsMatchExpression(rawInput, AurumDatabase.getFtsMode());
    }

    @NonNull
    public static String buildFtsMatchExpression(@NonNull String rawInput, @NonNull AurumDatabase.FtsMode mode) {
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty() || mode == AurumDatabase.FtsMode.NONE) {
            return "";
        }
        // Replace FTS syntax punctuation and quotes with spaces so special characters
        // (apostrophes, quotes, hyphens, colons, asterisks, parens) never break FTS syntax.
        String cleaned = trimmed
            .replace("\"", " ")
            .replace("'", " ")
            .replace("*", " ")
            .replace(":", " ")
            .replace("^", " ")
            .replace("(", " ")
            .replace(")", " ")
            .replace("-", " ")
            .replace("+", " ")
            .replace("/", " ")
            .replace("\\", " ");

        String[] parts = cleaned.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            String upper = part.toUpperCase(Locale.ROOT);
            if ("AND".equals(upper) || "OR".equals(upper) || "NOT".equals(upper) || "NEAR".equals(upper)) {
                tokens.add("\"" + part + "\"");
            } else if (mode == AurumDatabase.FtsMode.FTS5) {
                // FTS5 supports quoted prefix wildcard: "token"*
                tokens.add("\"" + part + "\"*");
            } else {
                // FTS4 prefix syntax uses unquoted alphanumeric token*
                String safeFts4 = part.replaceAll("[^\\p{L}\\p{Nd}_]", "");
                if (!safeFts4.isEmpty()) {
                    tokens.add(safeFts4 + "*");
                }
            }
        }
        if (tokens.isEmpty()) {
            return "";
        }
        return String.join(" ", tokens);
    }

    @NonNull
    public static SupportSQLiteQuery buildSongFtsQuery(@NonNull String rawInput, int limit, int offset) {
        AurumDatabase.FtsMode mode = AurumDatabase.getFtsMode();
        String trimmed = rawInput.trim();
        String ftsExpr = buildFtsMatchExpression(trimmed, mode);
        String likePattern = "%" + escapeLike(trimmed) + "%";
        String prefixPattern = escapeLike(trimmed) + "%";

        if (ftsExpr.isEmpty() || mode == AurumDatabase.FtsMode.NONE) {
            // Special-character-only or no-FTS fallback using safe LIKE bind parameters
            String sql = "SELECT * FROM songs WHERE is_excluded = 0 AND (" +
                "title LIKE ? ESCAPE '\\' OR artist LIKE ? ESCAPE '\\' OR " +
                "album LIKE ? ESCAPE '\\' OR file_name LIKE ? ESCAPE '\\' OR folder_name LIKE ? ESCAPE '\\') " +
                "ORDER BY CASE WHEN LOWER(title) = LOWER(?) THEN 0 " +
                "WHEN LOWER(title) LIKE LOWER(?) ESCAPE '\\' THEN 1 ELSE 2 END, title COLLATE NOCASE ASC " +
                "LIMIT ? OFFSET ?";
            return new SimpleSQLiteQuery(sql, new Object[]{
                likePattern, likePattern, likePattern, likePattern, likePattern,
                trimmed, prefixPattern, limit, offset
            });
        }

        String rankSelect = (mode == AurumDatabase.FtsMode.FTS5)
            ? "bm25(songs_fts, 10.0, 6.0, 5.0, 3.0, 2.0) AS rank_score "
            : "0.0 AS rank_score ";

        // Combined FTS prefix + exact-title ranking + partial substring fallback via UNION
        String sql = "SELECT s.* FROM songs s " +
            "INNER JOIN (" +
            "  SELECT rowid AS rid, " + rankSelect +
            "  FROM songs_fts WHERE songs_fts MATCH ? " +
            "  UNION " +
            "  SELECT song_id AS rid, 100.0 AS rank_score FROM songs " +
            "  WHERE is_excluded = 0 AND (" +
            "    title LIKE ? ESCAPE '\\' OR artist LIKE ? ESCAPE '\\' OR " +
            "    album LIKE ? ESCAPE '\\' OR file_name LIKE ? ESCAPE '\\' OR folder_name LIKE ? ESCAPE '\\'" +
            "  ) AND song_id NOT IN (SELECT rowid FROM songs_fts WHERE songs_fts MATCH ?)" +
            ") m ON s.song_id = m.rid " +
            "WHERE s.is_excluded = 0 " +
            "ORDER BY CASE " +
            "  WHEN LOWER(s.title) = LOWER(?) THEN 0 " +
            "  WHEN LOWER(s.title) LIKE LOWER(?) ESCAPE '\\' THEN 1 " +
            "  ELSE 2 END, m.rank_score ASC, s.title COLLATE NOCASE ASC " +
            "LIMIT ? OFFSET ?";

        return new SimpleSQLiteQuery(sql, new Object[]{
            ftsExpr,
            likePattern, likePattern, likePattern, likePattern, likePattern,
            ftsExpr,
            trimmed, prefixPattern,
            limit, offset
        });
    }

    @NonNull
    public static SupportSQLiteQuery buildAlbumSearchQuery(@NonNull String rawInput, int limit, int offset) {
        String trimmed = rawInput.trim();
        String likePattern = "%" + escapeLike(trimmed) + "%";
        String prefixPattern = escapeLike(trimmed) + "%";
        String sql = "SELECT * FROM albums WHERE album_name LIKE ? ESCAPE '\\' OR artist_name LIKE ? ESCAPE '\\' " +
            "ORDER BY CASE WHEN LOWER(album_name) = LOWER(?) THEN 0 " +
            "WHEN LOWER(album_name) LIKE LOWER(?) ESCAPE '\\' THEN 1 ELSE 2 END, album_name COLLATE NOCASE ASC " +
            "LIMIT ? OFFSET ?";
        return new SimpleSQLiteQuery(sql, new Object[]{
            likePattern, likePattern, trimmed, prefixPattern, limit, offset
        });
    }

    @NonNull
    public static SupportSQLiteQuery buildArtistSearchQuery(@NonNull String rawInput, int limit, int offset) {
        String trimmed = rawInput.trim();
        String likePattern = "%" + escapeLike(trimmed) + "%";
        String prefixPattern = escapeLike(trimmed) + "%";
        String sql = "SELECT * FROM artists WHERE artist_name LIKE ? ESCAPE '\\' " +
            "ORDER BY CASE WHEN LOWER(artist_name) = LOWER(?) THEN 0 " +
            "WHEN LOWER(artist_name) LIKE LOWER(?) ESCAPE '\\' THEN 1 ELSE 2 END, artist_name COLLATE NOCASE ASC " +
            "LIMIT ? OFFSET ?";
        return new SimpleSQLiteQuery(sql, new Object[]{
            likePattern, trimmed, prefixPattern, limit, offset
        });
    }

    @NonNull
    public static SupportSQLiteQuery buildSongsSortedQuery(@NonNull String sortBy, boolean ascending) {
        String dir = ascending ? "ASC" : "DESC";
        String orderClause;
        switch (sortBy) {
            case UserSettingsEntity.SORT_ARTIST:
                orderClause = "artist COLLATE NOCASE " + dir + ", title COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_ALBUM:
                orderClause = "album COLLATE NOCASE " + dir + ", track_number ASC, title COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_DATE_ADDED:
                orderClause = "date_added_sec " + dir + ", title COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_DURATION:
                orderClause = "duration_ms " + dir + ", title COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_FILE_SIZE:
                orderClause = "file_size " + dir + ", title COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_TITLE:
            default:
                orderClause = "title COLLATE NOCASE " + dir;
                break;
        }
        return new SimpleSQLiteQuery("SELECT * FROM songs WHERE is_excluded = 0 ORDER BY " + orderClause);
    }

    @NonNull
    public static SupportSQLiteQuery buildAlbumsSortedQuery(@NonNull String sortBy, boolean ascending) {
        String dir = ascending ? "ASC" : "DESC";
        String orderClause;
        switch (sortBy) {
            case UserSettingsEntity.SORT_ARTIST:
                orderClause = "artist_name COLLATE NOCASE " + dir + ", album_name COLLATE NOCASE ASC";
                break;
            case UserSettingsEntity.SORT_DURATION:
                orderClause = "total_duration_ms " + dir + ", album_name COLLATE NOCASE ASC";
                break;
            default:
                orderClause = "album_name COLLATE NOCASE " + dir;
                break;
        }
        return new SimpleSQLiteQuery("SELECT * FROM albums ORDER BY " + orderClause);
    }

    @NonNull
    public static SupportSQLiteQuery buildArtistsSortedQuery(@NonNull String sortBy, boolean ascending) {
        String dir = ascending ? "ASC" : "DESC";
        String orderClause;
        if (UserSettingsEntity.SORT_DURATION.equals(sortBy) || UserSettingsEntity.SORT_FILE_SIZE.equals(sortBy)) {
            orderClause = "song_count " + dir + ", artist_name COLLATE NOCASE ASC";
        } else {
            orderClause = "artist_name COLLATE NOCASE " + dir;
        }
        return new SimpleSQLiteQuery("SELECT * FROM artists ORDER BY " + orderClause);
    }

    @NonNull
    public static SupportSQLiteQuery buildFoldersSortedQuery(@NonNull String sortBy, boolean ascending) {
        String dir = ascending ? "ASC" : "DESC";
        String orderClause;
        if (UserSettingsEntity.SORT_DATE_ADDED.equals(sortBy)) {
            orderClause = "last_scanned_at " + dir + ", display_name COLLATE NOCASE ASC";
        } else if (UserSettingsEntity.SORT_DURATION.equals(sortBy) || UserSettingsEntity.SORT_FILE_SIZE.equals(sortBy)) {
            orderClause = "track_count " + dir + ", display_name COLLATE NOCASE ASC";
        } else {
            orderClause = "display_name COLLATE NOCASE " + dir;
        }
        return new SimpleSQLiteQuery("SELECT * FROM folders ORDER BY " + orderClause);
    }

    @NonNull
    private static String escapeLike(@NonNull String input) {
        return input
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
    }
}
