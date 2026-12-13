package com.example.data.backup;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;

import com.example.data.database.AurumDatabase;
import com.example.data.database.dao.PlaylistDao;
import com.example.data.database.entity.FavoriteEntity;
import com.example.data.database.entity.PlaylistEntity;
import com.example.data.database.entity.SongEntity;
import com.example.data.database.entity.UserSettingsEntity;
import com.example.data.repository.MusicRepository;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Strictly offline JSON export/restore for local AnniePlayer playlists, favorites, and settings.
 */
public final class BackupManager {

    private BackupManager() {}

    public static void exportBackup(@NonNull Context context,
                                    @NonNull AurumDatabase db,
                                    @NonNull MusicRepository repo,
                                    @NonNull Uri targetUri) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "AnniePlayer");
        root.put("version", 2);
        root.put("exportedAt", System.currentTimeMillis());

        UserSettingsEntity s = repo.getSettingsOrDefaultSync();
        JSONObject settingsJson = new JSONObject();
        settingsJson.put("themeMode", s.themeMode);
        settingsJson.put("fontFamily", s.fontFamily);
        settingsJson.put("fontScale", s.fontScale);
        settingsJson.put("circularArtwork", s.circularArtwork);
        settingsJson.put("showNotificationArtwork", s.showNotificationArtwork);
        settingsJson.put("crossfadeSec", s.crossfadeSec);
        settingsJson.put("fadeOnPlayPause", s.fadeOnPlayPause);
        settingsJson.put("gaplessPlayback", s.gaplessPlayback);
        settingsJson.put("shakeToSkip", s.shakeToSkip);
        settingsJson.put("pauseOnNoisy", s.pauseOnNoisy);
        settingsJson.put("rememberSpeed", s.rememberSpeed);
        settingsJson.put("defaultPlaybackSpeed", s.defaultPlaybackSpeed);
        settingsJson.put("resumePosition", s.resumePosition);
        settingsJson.put("defaultSleepMinutes", s.defaultSleepMinutes);
        settingsJson.put("sleepStopPlayback", s.sleepStopPlayback);
        settingsJson.put("autoScanOnLaunch", s.autoScanOnLaunch);
        settingsJson.put("minDurationSec", s.minDurationSec);
        settingsJson.put("lyricsAutoScroll", s.lyricsAutoScroll);
        settingsJson.put("keepScreenOnLyrics", s.keepScreenOnLyrics);
        settingsJson.put("lyricsTextSizeSp", s.lyricsTextSizeSp);
        settingsJson.put("equalizerEnabled", s.equalizerEnabled);
        settingsJson.put("equalizerPreset", s.equalizerPreset);
        settingsJson.put("equalizerBandsCsv", s.equalizerBandsCsv);
        settingsJson.put("customPresetBandsCsv", s.customPresetBandsCsv);
        settingsJson.put("loudnessEnabled", s.loudnessEnabled);
        settingsJson.put("bassBoostStrength", s.bassBoostStrength);
        settingsJson.put("virtualizerStrength", s.virtualizerStrength);
        root.put("settings", settingsJson);

        List<SongEntity> favSongs = db.favoriteDao().getFavoriteSongsSync();
        JSONArray favArray = new JSONArray();
        for (SongEntity song : favSongs) {
            JSONObject item = new JSONObject();
            item.put("contentUri", song.contentUri);
            item.put("title", song.title);
            item.put("artist", song.artist);
            favArray.put(item);
        }
        root.put("favorites", favArray);

        List<PlaylistDao.PlaylistWithCount> playlists = db.playlistDao().getPlaylistsSync();
        JSONArray plArray = new JSONArray();
        for (PlaylistDao.PlaylistWithCount pl : playlists) {
            JSONObject plObj = new JSONObject();
            plObj.put("name", pl.name);
            List<SongEntity> songs = db.playlistDao().getPlaylistSongsSync(pl.playlistId);
            JSONArray tracks = new JSONArray();
            for (SongEntity song : songs) {
                JSONObject item = new JSONObject();
                item.put("contentUri", song.contentUri);
                item.put("title", song.title);
                item.put("artist", song.artist);
                tracks.put(item);
            }
            plObj.put("songs", tracks);
            plArray.put(plObj);
        }
        root.put("playlists", plArray);

        try (OutputStream os = context.getContentResolver().openOutputStream(targetUri)) {
            if (os == null) {
                throw new IllegalStateException("Cannot write to selected file.");
            }
            os.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
            os.flush();
        }
    }

    @NonNull
    public static String restoreBackup(@NonNull Context context,
                                       @NonNull AurumDatabase db,
                                       @NonNull MusicRepository repo,
                                       @NonNull Uri sourceUri) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (InputStream is = context.getContentResolver().openInputStream(sourceUri)) {
            if (is == null) {
                throw new IllegalStateException("Cannot read selected backup file.");
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        JSONObject root = new JSONObject(sb.toString());

        List<SongEntity> allSongs = db.songDao().getAllSongsSync();
        Map<String, Long> byUri = new HashMap<>();
        Map<String, Long> byTitleArtist = new HashMap<>();
        for (SongEntity s : allSongs) {
            byUri.put(s.contentUri, s.songId);
            byTitleArtist.put(key(s.title, s.artist), s.songId);
        }

        if (root.has("settings")) {
            JSONObject sj = root.getJSONObject("settings");
            UserSettingsEntity s = repo.getSettingsOrDefaultSync();
            s.themeMode = sj.optInt("themeMode", s.themeMode);
            s.fontFamily = sj.optInt("fontFamily", s.fontFamily);
            s.fontScale = (float) sj.optDouble("fontScale", s.fontScale);
            s.circularArtwork = sj.optBoolean("circularArtwork", s.circularArtwork);
            s.showNotificationArtwork = sj.optBoolean("showNotificationArtwork", s.showNotificationArtwork);
            s.crossfadeSec = sj.optInt("crossfadeSec", s.crossfadeSec);
            s.fadeOnPlayPause = sj.optBoolean("fadeOnPlayPause", s.fadeOnPlayPause);
            s.gaplessPlayback = sj.optBoolean("gaplessPlayback", s.gaplessPlayback);
            s.shakeToSkip = sj.optBoolean("shakeToSkip", s.shakeToSkip);
            s.pauseOnNoisy = sj.optBoolean("pauseOnNoisy", s.pauseOnNoisy);
            s.rememberSpeed = sj.optBoolean("rememberSpeed", s.rememberSpeed);
            s.defaultPlaybackSpeed = (float) sj.optDouble("defaultPlaybackSpeed", s.defaultPlaybackSpeed);
            s.resumePosition = sj.optBoolean("resumePosition", s.resumePosition);
            s.defaultSleepMinutes = sj.optInt("defaultSleepMinutes", s.defaultSleepMinutes);
            s.sleepStopPlayback = sj.optBoolean("sleepStopPlayback", s.sleepStopPlayback);
            s.autoScanOnLaunch = sj.optBoolean("autoScanOnLaunch", s.autoScanOnLaunch);
            s.minDurationSec = sj.optInt("minDurationSec", s.minDurationSec);
            s.lyricsAutoScroll = sj.optBoolean("lyricsAutoScroll", s.lyricsAutoScroll);
            s.keepScreenOnLyrics = sj.optBoolean("keepScreenOnLyrics", s.keepScreenOnLyrics);
            s.lyricsTextSizeSp = sj.optInt("lyricsTextSizeSp", s.lyricsTextSizeSp);
            s.equalizerEnabled = sj.optBoolean("equalizerEnabled", s.equalizerEnabled);
            s.equalizerPreset = sj.optString("equalizerPreset", s.equalizerPreset);
            s.equalizerBandsCsv = sj.optString("equalizerBandsCsv", s.equalizerBandsCsv);
            s.customPresetBandsCsv = sj.optString("customPresetBandsCsv", s.customPresetBandsCsv);
            s.loudnessEnabled = sj.optBoolean("loudnessEnabled", s.loudnessEnabled);
            s.bassBoostStrength = sj.optInt("bassBoostStrength", s.bassBoostStrength);
            s.virtualizerStrength = sj.optInt("virtualizerStrength", s.virtualizerStrength);
            repo.saveSettings(s);
        }

        int restoredFavs = 0;
        JSONArray favArr = root.optJSONArray("favorites");
        if (favArr != null) {
            long now = System.currentTimeMillis();
            for (int i = 0; i < favArr.length(); i++) {
                JSONObject item = favArr.optJSONObject(i);
                Long songId = matchSong(item, byUri, byTitleArtist);
                if (songId != null && db.favoriteDao().countFavoriteSync(songId) == 0) {
                    db.favoriteDao().addFavorite(new FavoriteEntity(songId, now));
                    restoredFavs++;
                }
            }
        }

        int restoredPlaylists = 0;
        JSONArray plArr = root.optJSONArray("playlists");
        if (plArr != null) {
            Map<String, Long> existingNames = new HashMap<>();
            for (PlaylistDao.PlaylistWithCount existing : db.playlistDao().getPlaylistsSync()) {
                existingNames.put(existing.name.toLowerCase(Locale.ROOT), existing.playlistId);
            }
            for (int i = 0; i < plArr.length(); i++) {
                JSONObject plObj = plArr.optJSONObject(i);
                if (plObj == null) continue;
                String name = plObj.optString("name", "").trim();
                if (name.isEmpty()) continue;

                Long existingId = existingNames.get(name.toLowerCase(Locale.ROOT));
                long now = System.currentTimeMillis();
                long plId = existingId != null
                    ? existingId
                    : db.playlistDao().insertPlaylist(new PlaylistEntity(name, now, now));

                JSONArray tracks = plObj.optJSONArray("songs");
                if (tracks != null) {
                    List<Long> ids = new ArrayList<>();
                    for (int t = 0; t < tracks.length(); t++) {
                        Long songId = matchSong(tracks.optJSONObject(t), byUri, byTitleArtist);
                        if (songId != null) {
                            ids.add(songId);
                        }
                    }
                    if (!ids.isEmpty()) {
                        db.playlistDao().addSongsToPlaylist(plId, ids);
                    }
                }
                restoredPlaylists++;
            }
        }

        return "Restored settings, " + restoredPlaylists + " playlists & " + restoredFavs + " favorites";
    }

    private static Long matchSong(JSONObject obj, Map<String, Long> byUri, Map<String, Long> byTitleArtist) {
        if (obj == null) return null;
        String uri = obj.optString("contentUri", "");
        if (!uri.isEmpty() && byUri.containsKey(uri)) {
            return byUri.get(uri);
        }
        String k = key(obj.optString("title", ""), obj.optString("artist", ""));
        return byTitleArtist.get(k);
    }

    @NonNull
    private static String key(@NonNull String title, @NonNull String artist) {
        return (title.trim() + "|" + artist.trim()).toLowerCase(Locale.ROOT);
    }
}
