package com.example.data.database.entity;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

@Entity(
    tableName = "playlist_songs",
    primaryKeys = {"playlist_id", "song_id"},
    foreignKeys = {
        @ForeignKey(
            entity = PlaylistEntity.class,
            parentColumns = "playlist_id",
            childColumns = "playlist_id",
            onDelete = ForeignKey.CASCADE
        ),
        @ForeignKey(
            entity = SongEntity.class,
            parentColumns = "song_id",
            childColumns = "song_id",
            onDelete = ForeignKey.CASCADE
        )
    },
    indices = {
        @Index(value = {"playlist_id", "position"}),
        @Index(value = {"song_id"})
    }
)
public class PlaylistSongCrossRef {

    @ColumnInfo(name = "playlist_id")
    public long playlistId;

    @ColumnInfo(name = "song_id")
    public long songId;

    @ColumnInfo(name = "position")
    public int position;

    public PlaylistSongCrossRef() {}

    public PlaylistSongCrossRef(long playlistId, long songId, int position) {
        this.playlistId = playlistId;
        this.songId = songId;
        this.position = position;
    }
}
