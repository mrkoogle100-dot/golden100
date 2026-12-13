package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(
    tableName = "artists",
    indices = {@Index(value = {"artist_name"})}
)
public class ArtistEntity {

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "artist_key")
    public String artistKey = "";

    @NonNull
    @ColumnInfo(name = "artist_name")
    public String artistName = "";

    @ColumnInfo(name = "album_count")
    public int albumCount;

    @ColumnInfo(name = "song_count")
    public int songCount;

    @Nullable
    @ColumnInfo(name = "artwork_song_uri")
    public String artworkSongUri;

    public ArtistEntity() {}

    public ArtistEntity(@NonNull String artistKey, @NonNull String artistName,
                        int albumCount, int songCount, @Nullable String artworkSongUri) {
        this.artistKey = artistKey;
        this.artistName = artistName;
        this.albumCount = albumCount;
        this.songCount = songCount;
        this.artworkSongUri = artworkSongUri;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ArtistEntity)) return false;
        ArtistEntity that = (ArtistEntity) o;
        return albumCount == that.albumCount
            && songCount == that.songCount
            && Objects.equals(artistKey, that.artistKey)
            && Objects.equals(artistName, that.artistName)
            && Objects.equals(artworkSongUri, that.artworkSongUri);
    }

    @Override
    public int hashCode() {
        return Objects.hash(artistKey, artistName, albumCount, songCount, artworkSongUri);
    }
}
