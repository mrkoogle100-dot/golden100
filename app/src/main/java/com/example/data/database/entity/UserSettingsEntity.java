package com.example.data.database.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "user_settings")
public class UserSettingsEntity {

    public static final int THEME_SUNNY_GLASS = 0;
    public static final int THEME_GOLDEN_DARK = 1;
    public static final int THEME_AMOLED_GOLD = 2;
    public static final int THEME_FOLLOW_SYSTEM = 3;
    public static final int THEME_LIGHT_GOLD = THEME_SUNNY_GLASS;

    public static final int FONT_SYSTEM = 0;
    public static final int FONT_SANS = 1;
    public static final int FONT_SERIF = 2;

    public static final String SORT_TITLE = "TITLE";
    public static final String SORT_ARTIST = "ARTIST";
    public static final String SORT_ALBUM = "ALBUM";
    public static final String SORT_DATE_ADDED = "DATE_ADDED";
    public static final String SORT_DURATION = "DURATION";
    public static final String SORT_FILE_SIZE = "FILE_SIZE";

    @PrimaryKey
    @ColumnInfo(name = "id")
    public int id = 1;

    @ColumnInfo(name = "theme_mode")
    public int themeMode = THEME_SUNNY_GLASS;

    @ColumnInfo(name = "font_family")
    public int fontFamily = FONT_SYSTEM;

    @ColumnInfo(name = "font_scale")
    public float fontScale = 1.0f;

    @ColumnInfo(name = "circular_artwork")
    public boolean circularArtwork = false;

    @ColumnInfo(name = "show_notification_artwork")
    public boolean showNotificationArtwork = true;

    @ColumnInfo(name = "crossfade_sec")
    public int crossfadeSec = 0;

    @ColumnInfo(name = "fade_on_play_pause")
    public boolean fadeOnPlayPause = true;

    @ColumnInfo(name = "gapless_playback")
    public boolean gaplessPlayback = true;

    @ColumnInfo(name = "shake_to_skip")
    public boolean shakeToSkip = false;

    @ColumnInfo(name = "pause_on_noisy")
    public boolean pauseOnNoisy = true;

    @ColumnInfo(name = "remember_speed")
    public boolean rememberSpeed = true;

    @ColumnInfo(name = "default_playback_speed")
    public float defaultPlaybackSpeed = 1.0f;

    @ColumnInfo(name = "resume_position")
    public boolean resumePosition = true;

    @ColumnInfo(name = "default_sleep_minutes")
    public int defaultSleepMinutes = 30;

    @ColumnInfo(name = "sleep_stop_playback")
    public boolean sleepStopPlayback = true;

    @ColumnInfo(name = "auto_scan_on_launch")
    public boolean autoScanOnLaunch = true;

    @ColumnInfo(name = "min_duration_sec")
    public int minDurationSec = 10;

    @ColumnInfo(name = "lyrics_auto_scroll")
    public boolean lyricsAutoScroll = true;

    @ColumnInfo(name = "keep_screen_on_lyrics")
    public boolean keepScreenOnLyrics = false;

    @ColumnInfo(name = "lyrics_text_size_sp")
    public int lyricsTextSizeSp = 17;

    @ColumnInfo(name = "equalizer_enabled")
    public boolean equalizerEnabled = false;

    @NonNull
    @ColumnInfo(name = "equalizer_preset")
    public String equalizerPreset = "Flat";

    @NonNull
    @ColumnInfo(name = "equalizer_bands_csv")
    public String equalizerBandsCsv = "";

    @NonNull
    @ColumnInfo(name = "custom_preset_bands_csv")
    public String customPresetBandsCsv = "";

    @ColumnInfo(name = "loudness_enabled")
    public boolean loudnessEnabled = false;

    @ColumnInfo(name = "bass_boost_strength")
    public int bassBoostStrength = 0;

    @ColumnInfo(name = "virtualizer_strength")
    public int virtualizerStrength = 0;

    @NonNull
    @ColumnInfo(name = "songs_sort_by")
    public String songsSortBy = SORT_TITLE;

    @ColumnInfo(name = "songs_sort_asc")
    public boolean songsSortAsc = true;

    @NonNull
    @ColumnInfo(name = "albums_sort_by")
    public String albumsSortBy = SORT_TITLE;

    @ColumnInfo(name = "albums_sort_asc")
    public boolean albumsSortAsc = true;

    @NonNull
    @ColumnInfo(name = "artists_sort_by")
    public String artistsSortBy = SORT_TITLE;

    @ColumnInfo(name = "artists_sort_asc")
    public boolean artistsSortAsc = true;

    @NonNull
    @ColumnInfo(name = "folders_sort_by")
    public String foldersSortBy = SORT_TITLE;

    @ColumnInfo(name = "folders_sort_asc")
    public boolean foldersSortAsc = true;

    public UserSettingsEntity() {}
}
