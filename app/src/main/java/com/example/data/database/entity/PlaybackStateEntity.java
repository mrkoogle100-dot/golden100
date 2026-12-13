package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "playback_state")
public class PlaybackStateEntity {

    @PrimaryKey
    @ColumnInfo(name = "id")
    public int id = 1;

    @ColumnInfo(name = "current_song_id")
    public long currentSongId = -1L;

    @ColumnInfo(name = "queue_index")
    public int queueIndex = 0;

    @ColumnInfo(name = "position_ms")
    public long positionMs = 0L;

    @ColumnInfo(name = "repeat_mode")
    public int repeatMode = 0; // Player.REPEAT_MODE_OFF

    @ColumnInfo(name = "shuffle_enabled")
    public boolean shuffleEnabled = false;

    @ColumnInfo(name = "playback_speed")
    public float playbackSpeed = 1.0f;

    @NonNull
    @ColumnInfo(name = "queue_ids_csv")
    public String queueIdsCsv = "";

    @NonNull
    @ColumnInfo(name = "shuffle_history_csv")
    public String shuffleHistoryCsv = "";

    @ColumnInfo(name = "updated_at")
    public long updatedAt = 0L;

    public PlaybackStateEntity() {}
}
