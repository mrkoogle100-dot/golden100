package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(
    tableName = "albums",
    indices = {
        @Index(value = {"album_name"}),
        @Index(value = {"artist_name"})
    }
)
public class AlbumEntity {

    @PrimaryKey
    @ColumnInfo(name = "album_id")
    public long albumId;

    @NonNull
    @ColumnInfo(name = "album_name")
    public String albumName = "";

    @NonNull
    @ColumnInfo(name = "artist_name")
    public String artistName = "";

    @ColumnInfo(name = "song_count")
    public int songCount;

    @ColumnInfo(name = "total_duration_ms")
    public long totalDurationMs;

    @Nullable
    @ColumnInfo(name = "artwork_song_uri")
    public String artworkSongUri;

    public AlbumEntity() {}

    public AlbumEntity(long albumId, @NonNull String albumName, @NonNull String artistName,
                       int songCount, long totalDurationMs, @Nullable String artworkSongUri) {
        this.albumId = albumId;
        this.albumName = albumName;
        this.artistName = artistName;
        this.songCount = songCount;
        this.totalDurationMs = totalDurationMs;
        this.artworkSongUri = artworkSongUri;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof AlbumEntity)) return false;
        AlbumEntity that = (AlbumEntity) o;
        return albumId == that.albumId
            && songCount == that.songCount
            && totalDurationMs == that.totalDurationMs
            && Objects.equals(albumName, that.albumName)
            && Objects.equals(artistName, that.artistName)
            && Objects.equals(artworkSongUri, that.artworkSongUri);
    }

    @Override
    public int hashCode() {
        return Objects.hash(albumId, albumName, artistName, songCount, totalDurationMs, artworkSongUri);
    }
}
