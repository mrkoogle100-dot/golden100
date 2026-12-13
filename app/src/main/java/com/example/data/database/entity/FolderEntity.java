package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Objects;

@Entity(tableName = "folders")
public class FolderEntity {

    public static final int MODE_DISCOVERED = 0;
    public static final int MODE_INCLUDED = 1;
    public static final int MODE_EXCLUDED = 2;

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "folder_id")
    public String folderId = "";

    @NonNull
    @ColumnInfo(name = "display_name")
    public String displayName = "";

    @NonNull
    @ColumnInfo(name = "uri_or_path")
    public String uriOrPath = "";

    @ColumnInfo(name = "is_saf_tree")
    public boolean isSafTree;

    @ColumnInfo(name = "access_mode")
    public int accessMode = MODE_DISCOVERED;

    @ColumnInfo(name = "track_count")
    public int trackCount;

    @ColumnInfo(name = "last_scanned_at")
    public long lastScannedAt;

    public FolderEntity() {}

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof FolderEntity)) return false;
        FolderEntity that = (FolderEntity) o;
        return isSafTree == that.isSafTree
            && accessMode == that.accessMode
            && trackCount == that.trackCount
            && lastScannedAt == that.lastScannedAt
            && Objects.equals(folderId, that.folderId)
            && Objects.equals(displayName, that.displayName)
            && Objects.equals(uriOrPath, that.uriOrPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(folderId, displayName, uriOrPath, isSafTree, accessMode, trackCount);
    }
}
