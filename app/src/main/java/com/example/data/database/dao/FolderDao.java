package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.RawQuery;
import androidx.sqlite.db.SupportSQLiteQuery;

import com.example.data.database.entity.FolderEntity;

import java.util.List;

@Dao
public interface FolderDao {

    @RawQuery(observedEntities = FolderEntity.class)
    LiveData<List<FolderEntity>> observeFolders(SupportSQLiteQuery query);

    @Query("SELECT * FROM folders ORDER BY display_name COLLATE NOCASE ASC")
    List<FolderEntity> getAllFoldersSync();

    @Query("SELECT * FROM folders WHERE folder_id = :folderId LIMIT 1")
    FolderEntity getFolderByIdSync(String folderId);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertFolders(List<FolderEntity> folders);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertFolder(FolderEntity folder);

    @Query("DELETE FROM folders WHERE folder_id = :folderId")
    void deleteFolder(String folderId);
}
