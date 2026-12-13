package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
    tableName = "search_history",
    indices = {@Index(value = {"query"}, unique = true)}
)
public class SearchHistoryEntity {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    public long id;

    @NonNull
    @ColumnInfo(name = "query")
    public String query = "";

    @ColumnInfo(name = "searched_at")
    public long searchedAt;

    public SearchHistoryEntity() {}

    public SearchHistoryEntity(@NonNull String query, long searchedAt) {
        this.query = query;
        this.searchedAt = searchedAt;
    }
}
