package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(
    tableName = "songs",
    indices = {
        @Index(value = {"content_uri"}, unique = true),
        @Index(value = {"album_id"}),
        @Index(value = {"artist"}),
        @Index(value = {"folder_id"}),
        @Index(value = {"date_added_sec"}),
        @Index(value = {"file_size"})
    }
)
public class SongEntity {

    @PrimaryKey
    @ColumnInfo(name = "song_id")
    public long songId;

    @NonNull
    @ColumnInfo(name = "title")
    public String title = "";

    @NonNull
    @ColumnInfo(name = "artist")
    public String artist = "";

    @NonNull
    @ColumnInfo(name = "album")
    public String album = "";

    @Nullable
    @ColumnInfo(name = "album_artist")
    public String albumArtist;

    @ColumnInfo(name = "duration_ms")
    public long durationMs;

    @NonNull
    @ColumnInfo(name = "file_name")
    public String fileName = "";

    @ColumnInfo(name = "file_size")
    public long fileSize;

    @ColumnInfo(name = "date_added_sec")
    public long dateAddedSec;

    @ColumnInfo(name = "date_modified_sec")
    public long dateModifiedSec;

    @NonNull
    @ColumnInfo(name = "mime_type")
    public String mimeType = "audio/*";

    @ColumnInfo(name = "track_number")
    public int trackNumber;

    @ColumnInfo(name = "album_id")
    public long albumId;

    @NonNull
    @ColumnInfo(name = "content_uri")
    public String contentUri = "";

    @NonNull
    @ColumnInfo(name = "folder_id")
    public String folderId = "";

    @NonNull
    @ColumnInfo(name = "folder_name")
    public String folderName = "";

    @NonNull
    @ColumnInfo(name = "folder_path")
    public String folderPath = "";

    @ColumnInfo(name = "is_saf")
    public boolean isSaf;

    @ColumnInfo(name = "is_excluded")
    public boolean isExcluded;

    public SongEntity() {}

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof SongEntity)) return false;
        SongEntity that = (SongEntity) o;
        return songId == that.songId
            && durationMs == that.durationMs
            && fileSize == that.fileSize
            && dateAddedSec == that.dateAddedSec
            && dateModifiedSec == that.dateModifiedSec
            && trackNumber == that.trackNumber
            && albumId == that.albumId
            && isSaf == that.isSaf
            && isExcluded == that.isExcluded
            && Objects.equals(title, that.title)
            && Objects.equals(artist, that.artist)
            && Objects.equals(album, that.album)
            && Objects.equals(albumArtist, that.albumArtist)
            && Objects.equals(fileName, that.fileName)
            && Objects.equals(mimeType, that.mimeType)
            && Objects.equals(contentUri, that.contentUri)
            && Objects.equals(folderId, that.folderId)
            && Objects.equals(folderName, that.folderName)
            && Objects.equals(folderPath, that.folderPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(songId, title, artist, album, durationMs, fileSize, dateModifiedSec, contentUri, isExcluded);
    }
}
