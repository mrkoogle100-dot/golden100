# Aurum Music — Offline Golden Local Music Player

**Aurum Music** is a strictly offline Android local music player built exclusively in **Java**, **XML**, **Material Components**, **AndroidX Media3 (ExoPlayer + MediaSessionService)**, and **Room + SQLite FTS5**.

It has **zero internet permission**, zero remote APIs, zero streaming, and operates completely offline including in Airplane Mode.

---

## Project Architecture (MVVM)

- `com.example.data.database`: Room `AurumDatabase` with 11 entities (`SongEntity`, `AlbumEntity`, `ArtistEntity`, `PlaylistEntity`, `PlaylistSongCrossRef`, `FavoriteEntity`, `FolderEntity`, `SearchHistoryEntity`, `LyricsEntity`, `PlaybackStateEntity`, `UserSettingsEntity`) and a synchronized SQLite **FTS5** virtual table (`songs_fts`) maintained via SQLite triggers.
- `com.example.data.media`: `ArtworkManager` for background embedded/MediaStore artwork extraction, resizing, LRU memory caching, and disk caching.
- `com.example.data.repository`: `MusicRepository` coordinating Room DAOs, sorting preferences, playlists, and favorites.
- `com.example.library`: `MediaStoreRepository`, `FolderManager`, and `LibraryScanner` for scoped-storage `MediaStore` and Storage Access Framework (`OpenDocumentTree`) discovery with incremental diffing and cancellation.
- `com.example.search`: `FtsQueryBuilder`, `SearchRepository`, and `SearchViewModel` with 200ms debounce, cancellation, obsolete-result protection, exact-title ranking, and safe parameterized queries.
- `com.example.player`: `MusicPlaybackService` (sole owner of `ExoPlayer` and `MediaSession`), `PlaybackController` (UI interface via `MediaController`), `QueueManager`, `PlaybackStateManager`, and `SleepTimerManager`.
- `com.example.lyrics`: `LrcParser` and `LyricsManager` for offline `.lrc`, plain-text, and SAF-imported lyrics with per-song sync offsets.
- `com.example.duplicate`: `HashCalculator` and `DuplicateScanner` for file-size + SHA-256 exact duplicate detection and normalized metadata similarity detection.
- `com.example.equalizer`: `EqualizerManager` binding Android `Equalizer` & `LoudnessEnhancer` to the active ExoPlayer audio session ID.
- `com.example.ui`: Material 3 XML fragments, `ListAdapter` + `DiffUtil` adapters, dialogs, and custom golden themes.

---

## SDK & Java Requirements

- **Language:** Java 11 (`sourceCompatibility` / `targetCompatibility` = `JavaVersion.VERSION_11`)
- **UI Framework:** XML Layouts + Material Components (`com.google.android.material:material`)
- **Min SDK:** 24 (Android 7.0)
- **Target / Compile SDK:** 36

---

## Build Instructions

```bash
./gradlew assembleDebug
```

---

## Permission Behavior & Storage Restrictions

- **Android 13+ (API 33+):** Requests `READ_MEDIA_AUDIO` for MediaStore audio discovery and `POST_NOTIFICATIONS` for MediaStyle playback notification visibility.
- **Android 12 and below (API <= 32):** Requests `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`).
- **No `INTERNET` permission:** Completely omitted from `AndroidManifest.xml`.
- **Scoped Storage & SAF:** Users can add removable SD card or custom folders via `ActivityResultContracts.OpenDocumentTree` (`takePersistableUriPermission`) without broad storage permissions.
- **Safe File Deletion:** Duplicate deletion uses `MediaStore.createDeleteRequest` on Android 11+ (API 30+) and `DocumentsContract.deleteDocument` / explicit confirmation dialogs on older versions, updating Room only after confirmed deletion.

---

## Supported Audio Formats

Playback is powered by AndroidX Media3 `ExoPlayer`, supporting local device formats decoded by Android & ExoPlayer including MP3, AAC/M4A, FLAC, OGG/Vorbis, Opus, WAV, and ALAC (subject to device codec availability).

---

## Media3 Architecture & Notification Limitations

- `MusicPlaybackService` extends `MediaSessionService` and owns the single `ExoPlayer` instance with `USAGE_MEDIA`, audio focus, noisy-audio handling, and `WAKE_MODE_LOCAL`.
- UI components control playback exclusively via `MediaController` connected to `SessionToken`.
- `DefaultMediaNotificationProvider` publishes system MediaStyle notifications, lock-screen controls, and Bluetooth AVRCP controls. Android 13+ system media controls enforce platform button slots and layout styling.
- Swiping the app from Recents preserves ongoing playback (`onTaskRemoved` stops the service only when paused/idle).
- Explicit **Stop Playback (`X`)** saves playback position, stops ExoPlayer, clears the notification, and stops `MusicPlaybackService`.

---

## Equalizer Limitations

- `EqualizerManager` attaches `android.media.audiofx.Equalizer` to ExoPlayer's live `audioSessionId` and reattaches automatically if the session changes.
- Availability and band count/frequency ranges depend on the device's audio HAL. If the device reports no Equalizer support, Aurum Music displays `"Equalizer not supported on this device."` and hides unsupported sliders.

---

## Test Instructions

Run all local JVM & Robolectric unit tests:

```bash
./gradlew :app:testDebugUnitTest
```

Verified test suites cover:
- `FtsQueryBuilderTest`: Special-character sanitization & SQL injection prevention.
- `AurumDatabaseFtsTest`: 10,000-track indexing, FTS5 prefix/exact ranking, special-character search, folder exclusion, and playlist/favorite preservation.
- `LrcParserTest`: LRC timestamp parsing, sync offsets, and plain-text fallback.
- `QueueManagerTest`: Queue reordering, Play Next, Clear Upcoming, and shuffle/previous histories.
- `DuplicateDetectorTest`: SHA-256 exact matching, similar-track detection, and URI deduplication.
- `AurumRobolectricTest`: App identity, strict absence of `INTERNET` permission, and URI-validated session restoration without auto-play.
