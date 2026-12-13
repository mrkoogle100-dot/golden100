package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

@Entity(
    tableName = "lyrics",
    foreignKeys = @ForeignKey(
        entity = SongEntity.class,
        parentColumns = "song_id",
        childColumns = "song_id",
        onDelete = ForeignKey.CASCADE
    )
)
public class LyricsEntity {

    public static final String SOURCE_LRC_FILE = "LRC_FILE";
    public static final String SOURCE_EMBEDDED = "EMBEDDED";
    public static final String SOURCE_IMPORTED = "IMPORTED";

    @PrimaryKey
    @ColumnInfo(name = "song_id")
    public long songId;

    @NonNull
    @ColumnInfo(name = "lyrics_content")
    public String lyricsContent = "";

    @NonNull
    @ColumnInfo(name = "source_type")
    public String sourceType = SOURCE_IMPORTED;

    @Nullable
    @ColumnInfo(name = "source_uri")
    public String sourceUri;

    @ColumnInfo(name = "offset_ms")
    public long offsetMs;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;

    public LyricsEntity() {}

    public LyricsEntity(long songId, @NonNull String lyricsContent, @NonNull String sourceType,
                        @Nullable String sourceUri, long offsetMs, long updatedAt) {
        this.songId = songId;
        this.lyricsContent = lyricsContent;
        this.sourceType = sourceType;
        this.sourceUri = sourceUri;
        this.offsetMs = offsetMs;
        this.updatedAt = updatedAt;
    }
}
