package com.example.data.database.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

@Entity(
    tableName = "favorites",
    foreignKeys = @ForeignKey(
        entity = SongEntity.class,
        parentColumns = "song_id",
        childColumns = "song_id",
        onDelete = ForeignKey.CASCADE
    )
)
public class FavoriteEntity {

    @PrimaryKey
    @ColumnInfo(name = "song_id")
    public long songId;

    @ColumnInfo(name = "added_at")
    public long addedAt;

    public FavoriteEntity() {}

    public FavoriteEntity(long songId, long addedAt) {
        this.songId = songId;
        this.addedAt = addedAt;
    }
}
