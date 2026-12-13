package com.example.data.database.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.example.data.database.entity.UserSettingsEntity;

@Dao
public interface UserSettingsDao {

    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    LiveData<UserSettingsEntity> observeSettings();

    @Query("SELECT * FROM user_settings WHERE id = 1 LIMIT 1")
    UserSettingsEntity getSettingsSync();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertSettings(UserSettingsEntity settings);
}
