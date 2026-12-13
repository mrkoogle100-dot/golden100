package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(tableName = "playlists")
public class PlaylistEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "playlist_id")
    public long playlistId;

    @NonNull
    @ColumnInfo(name = "name")
    public String name = "";

    @ColumnInfo(name = "created_at")
    public long createdAt;

    @ColumnInfo(name = "updated_at")
    public long updatedAt;

    public PlaylistEntity() {}

    public PlaylistEntity(@NonNull String name, long createdAt, long updatedAt) {
        this.name = name;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof PlaylistEntity)) return false;
        PlaylistEntity that = (PlaylistEntity) o;
        return playlistId == that.playlistId
            && createdAt == that.createdAt
            && updatedAt == that.updatedAt
            && Objects.equals(name, that.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(playlistId, name, createdAt, updatedAt);
    }
}
